package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.ReplaceOptions;
import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Ingests the grammar book into the MongoDB vector store, idempotently.
 *
 * <p>A record in the {@code rag_ingestions} collection stores the SHA-256 of the ingested PDF. It is
 * written only after every segment is stored, so:
 * <ul>
 *   <li>same PDF already ingested: skipped (only the hash is computed);</li>
 *   <li>PDF changed, an earlier run crashed half-way, or segments exist without a record:
 *       the vector collection is cleared and the book is ingested again, so it never holds duplicates.</li>
 * </ul>
 * Records are kept per vector collection. A collection filled with vectors of another dimension is never
 * touched: switching the embedding model needs its own collection and index.
 * OCR of the scanned book is slow, so the extracted text is cached on disk by hash and reused on retries.
 */
@Component
public class LangChainKnowledgeBase implements KnowledgeBase {
    private static final Logger log = LoggerFactory.getLogger(LangChainKnowledgeBase.class);
    /** Record ID used before records were kept per collection. */
    private static final String LEGACY_RECORD_ID = "docs/Cambridge_Grammar.pdf";
    private static final String INGESTIONS_COLLECTION = "rag_ingestions";
    private static final int EMBEDDING_BATCH_SIZE = 32;

    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> store;
    private final PdfTextExtractor pdfTextExtractor;
    private final MongoClient mongoClient;
    private final String databaseName;
    private final String collectionName;
    private final String referenceSource;
    private final Path ocrCacheDir;
    private final Resource pdf;
    private final String embeddingModelName;
    private final int embeddingDimension;

    public LangChainKnowledgeBase(EmbeddingModel embeddingModel,
                                  EmbeddingStore<TextSegment> store,
                                  PdfTextExtractor pdfTextExtractor,
                                  MongoClient mongoClient,
                                  @Value("${mongodb.database:owlinsight}") String databaseName,
                                  @Value("${mongodb.collection:documents}") String collectionName,
                                  @Value("${rag.reference-source:Cambridge Grammar}") String referenceSource,
                                  @Value("${rag.ocr-cache-dir:.rag-cache}") String ocrCacheDir,
                                  @Value("${rag.reference-location:classpath:docs/Cambridge_Grammar.pdf}") Resource pdf,
                                  @Value("${embedding-model.model-name}") String embeddingModelName,
                                  @Value("${mongodb.embedding-dimension:2560}") int embeddingDimension) {
        this.embeddingModel = embeddingModel;
        this.store = store;
        this.pdfTextExtractor = pdfTextExtractor;
        this.mongoClient = mongoClient;
        this.databaseName = databaseName;
        this.collectionName = collectionName;
        this.referenceSource = referenceSource;
        this.ocrCacheDir = Path.of(ocrCacheDir);
        this.pdf = pdf;
        this.embeddingModelName = embeddingModelName;
        this.embeddingDimension = embeddingDimension;
    }

    @Override
    public IngestionReport ingestGrammarReference() throws IOException {
        String sha256 = sha256(pdf);
        MongoDatabase database = mongoClient.getDatabase(databaseName);
        MongoCollection<org.bson.Document> ingestions = database.getCollection(INGESTIONS_COLLECTION);
        MongoCollection<org.bson.Document> segmentsCollection = database.getCollection(collectionName);

        requireMatchingDimension(segmentsCollection);
        String recordId = collectionName + ":" + pdf.getFilename();
        org.bson.Document record = ingestions.find(new org.bson.Document("_id", recordId)).first();
        if (record == null) {
            record = ingestions.find(new org.bson.Document("_id", LEGACY_RECORD_ID)).first();
        }
        long storedSegments = segmentsCollection.countDocuments();
        if (record != null && sha256.equals(record.getString("sha256"))
                && embeddingModelName.equals(record.get("embeddingModel", embeddingModelName))
                && storedSegments == record.getInteger("segments", -1)) {
            return new IngestionReport(true, sha256, (int) storedSegments);
        }

        if (storedSegments > 0) {
            log.warn("Clearing {} stale or partial segments from {}.{} before re-ingesting",
                    storedSegments, databaseName, collectionName);
            // deleteMany, not drop: dropping the collection would also delete the Atlas vector index
            segmentsCollection.deleteMany(new org.bson.Document());
        }
        ingestions.deleteOne(new org.bson.Document("_id", recordId));

        String text = extractTextCached(pdf, sha256);
        DocumentSplitter splitter = DocumentSplitters.recursive(350, 150);
        List<TextSegment> segments = splitter.split(Document.from(text, Metadata.from("source", referenceSource)));
        log.info("Embedding {} segments of {}", segments.size(), referenceSource);
        for (int from = 0; from < segments.size(); from += EMBEDDING_BATCH_SIZE) {
            List<TextSegment> batch = segments.subList(from, Math.min(from + EMBEDDING_BATCH_SIZE, segments.size()));
            List<Embedding> embeddings = embeddingModel.embedAll(batch).content();
            store.addAll(embeddings, batch);
            int done = from + batch.size();
            if (done % (EMBEDDING_BATCH_SIZE * 10) == 0 || done == segments.size()) {
                log.info("Embedded {}/{} segments", done, segments.size());
            }
        }

        ingestions.replaceOne(new org.bson.Document("_id", recordId),
                new org.bson.Document("_id", recordId)
                        .append("collection", collectionName)
                        .append("embeddingModel", embeddingModelName)
                        .append("sha256", sha256)
                        .append("source", referenceSource)
                        .append("segments", segments.size())
                        .append("ingestedAt", Instant.now()),
                new ReplaceOptions().upsert(true));
        return new IngestionReport(false, sha256, segments.size());
    }

    /** Re-ingesting into a collection of another embedding model would delete vectors that are still in use. */
    private void requireMatchingDimension(MongoCollection<org.bson.Document> segments) {
        org.bson.Document stored = segments.find().projection(new org.bson.Document("embedding", 1)).first();
        if (stored != null && stored.get("embedding") instanceof List<?> vector && vector.size() != embeddingDimension) {
            throw new IllegalStateException("Collection " + collectionName + " holds vectors with " + vector.size()
                    + " dimensions, but " + embeddingModelName + " is configured with " + embeddingDimension
                    + ". Use a separate mongodb.collection and mongodb.vector-index for each embedding model.");
        }
    }

    private String extractTextCached(Resource pdf, String sha256) throws IOException {
        Path cached = ocrCacheDir.resolve(sha256 + ".txt");
        if (Files.isRegularFile(cached)) {
            log.info("Using cached OCR text {}", cached.toAbsolutePath());
            return Files.readString(cached, StandardCharsets.UTF_8);
        }
        log.info("Extracting text from {} (OCR for scanned pages, this can take a long time)", pdf.getFilename());
        String text = pdfTextExtractor.extractText(pdf.getInputStream(), pdf.getFilename());
        try {
            Files.createDirectories(ocrCacheDir);
            Files.writeString(cached, text, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            log.warn("Could not cache OCR text at {}: {}", cached, exception.getMessage());
        }
        return text;
    }

    private static String sha256(Resource resource) throws IOException {
        try (InputStream in = new DigestInputStream(resource.getInputStream(), MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(java.io.OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(((DigestInputStream) in).getMessageDigest().digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}

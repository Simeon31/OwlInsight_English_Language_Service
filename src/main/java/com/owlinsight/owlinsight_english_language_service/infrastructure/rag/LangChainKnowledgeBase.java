package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class LangChainKnowledgeBase implements KnowledgeBase {
    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> store;
    private final PdfTextExtractor pdfTextExtractor;

    public LangChainKnowledgeBase(EmbeddingModel embeddingModel,
                                  EmbeddingStore<TextSegment> store,
                                  PdfTextExtractor pdfTextExtractor) {
        this.embeddingModel = embeddingModel;
        this.store = store;
        this.pdfTextExtractor = pdfTextExtractor;
    }

    @Override
    public void ingestGrammarReference() throws IOException {
        ClassPathResource pdf = new ClassPathResource("docs/Cambridge_Grammar.pdf");
        String extractedText = pdfTextExtractor.extractText(pdf.getInputStream(), pdf.getFilename());
        Document document = Document.from(extractedText);
        DocumentSplitter splitter = DocumentSplitters.recursive(350, 150);
        EmbeddingStoreIngestor.builder()
                .documentSplitter(splitter)
                .embeddingModel(embeddingModel)
                .embeddingStore(store)
                .build()
                .ingest(document);
    }

    @Bean
    public ContentRetriever contentRetriever() {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingModel(embeddingModel)
                .embeddingStore(store)
                .maxResults(4)
                .minScore(0.7)
                .build();
    }
}

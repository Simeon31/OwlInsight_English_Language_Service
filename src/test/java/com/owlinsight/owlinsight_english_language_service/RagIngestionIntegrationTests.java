package com.owlinsight.owlinsight_english_language_service;

import com.mongodb.client.MongoClient;
import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase;
import com.owlinsight.owlinsight_english_language_service.bll.services.RagService;
import com.owlinsight.owlinsight_english_language_service.config.RagConfig;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.LangChainKnowledgeBase;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.PdfTextExtractor;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.ReferenceBook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mongodb.MongoDBAtlasLocalContainer;
import org.testcontainers.ollama.OllamaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        classes = RagIngestionIntegrationTests.TestApplication.class,
        properties = "rag.ingest-on-startup=false")
class RagIngestionIntegrationTests {
    private static final String DATABASE = "owlinsight-test";
    private static final String COLLECTION = "rag-test-documents";
    private static final String EMBEDDING_MODEL = "qwen3-embedding:4b";

    private static final MongoDBAtlasLocalContainer MONGO =
            new MongoDBAtlasLocalContainer("mongodb/mongodb-atlas-local:7.0.9");
    private static final OllamaContainer OLLAMA =
            new OllamaContainer("ollama/ollama:0.12.6");

    static {
        MONGO.start();
        OLLAMA.start();
        try {
            OLLAMA.execInContainer("ollama", "pull", EMBEDDING_MODEL);
        } catch (Exception exception) {
            MONGO.stop();
            OLLAMA.stop();
            throw new ExceptionInInitializerError(exception);
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", MONGO::getConnectionString);
        registry.add("mongodb.uri", MONGO::getConnectionString);
        registry.add("mongodb.database", () -> DATABASE);
        registry.add("mongodb.collection", () -> COLLECTION);
        registry.add("mongodb.create-index", () -> true);
        registry.add("embedding-model.model-name", () -> EMBEDDING_MODEL);
        registry.add("ollama.base-url", OLLAMA::getEndpoint);
    }

    @AfterAll
    static void stopContainers() {
        MONGO.stop();
        OLLAMA.stop();
    }

    @Autowired
    private RagService ragService;

    @Autowired
    private MongoClient mongoClient;

    @BeforeEach
    void cleanEmbeddingCollection() {
        // deleteMany rather than drop, so the vector index created at startup survives
        mongoClient.getDatabase(DATABASE).getCollection(COLLECTION).deleteMany(new org.bson.Document());
        mongoClient.getDatabase(DATABASE).getCollection("rag_ingestions").deleteMany(new org.bson.Document());
    }

    private long segmentCount() {
        return mongoClient.getDatabase(DATABASE).getCollection(COLLECTION).countDocuments();
    }

    @Test
    void ingestsGrammarReferenceOnceAndSkipsRepeatedRuns() throws Exception {
        KnowledgeBase.IngestionReport first = ragService.ingest();
        assertThat(first.skipped()).isFalse();
        assertThat(segmentCount()).isEqualTo(first.segments()).isGreaterThan(0);

        KnowledgeBase.IngestionReport second = ragService.ingest();
        assertThat(second.skipped()).isTrue();
        assertThat(segmentCount()).isEqualTo(first.segments());
    }

    @Test
    void reingestsWithoutDuplicatesAfterAnInterruptedRun() throws Exception {
        int segments = ragService.ingest().segments();
        // simulate a crash before the completion record was written
        mongoClient.getDatabase(DATABASE).getCollection("rag_ingestions").deleteMany(new org.bson.Document());

        KnowledgeBase.IngestionReport rerun = ragService.ingest();
        assertThat(rerun.skipped()).isFalse();
        assertThat(segmentCount()).isEqualTo(segments);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({RagConfig.class, LangChainKnowledgeBase.class, PdfTextExtractor.class,
            ReferenceBook.class, RagService.class})
    static class TestApplication {
    }
}

package com.owlinsight.owlinsight_english_language_service.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.mongodb.IndexMapping;
import dev.langchain4j.store.embedding.mongodb.MongoDbEmbeddingStore;
import java.util.HashSet;
import com.mongodb.client.MongoClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagConfig {
    @Value("${mongodb.database:owlinsight}")
    private String databaseName;

    @Value("${mongodb.collection:documents}")
    private String collectionName;

    @Value("${mongodb.vector-index:vector_index}")
    private String vectorIndexName;

    @Value("${mongodb.create-index:false}")
    private boolean createIndex;

    @Value("${mongodb.embedding-dimension:2560}")
    private int embeddingDimension;

    @Bean
    public EmbeddingStore<TextSegment> embeddingStore(MongoClient mongoClient) {
        return MongoDbEmbeddingStore.builder()
                .fromClient(mongoClient)
                .databaseName(databaseName)
                .collectionName(collectionName)
                .indexName(vectorIndexName)
                .createIndex(createIndex)
                .indexMapping(IndexMapping.builder()
                        .dimension(embeddingDimension)
                        .metadataFieldNames(new HashSet<>())
                        .build())
                .build();
    }
}

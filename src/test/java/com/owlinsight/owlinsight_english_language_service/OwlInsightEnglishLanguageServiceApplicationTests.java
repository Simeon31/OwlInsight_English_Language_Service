package com.owlinsight.owlinsight_english_language_service;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OwlInsightEnglishLanguageServiceApplicationTests {

    @MockitoBean
    private EmbeddingStore<TextSegment> embeddingStore;

    @Test
    void contextLoads() {
    }

}

package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class RagService {
    private final KnowledgeBase knowledgeBase;

    public RagService(KnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    public void ingest() throws IOException {
        knowledgeBase.ingestGrammarReference();
    }

    @Bean
    @ConditionalOnProperty(name = "rag.ingest-on-startup", havingValue = "true", matchIfMissing = true)
    CommandLineRunner ingestOnStartUp(RagService ragService) {
        return args -> ragService.ingest();
    }
}

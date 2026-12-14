package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase;
import com.owlinsight.owlinsight_english_language_service.bll.interfaces.KnowledgeBase.IngestionReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class RagService {
    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final KnowledgeBase knowledgeBase;

    public RagService(KnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    public IngestionReport ingest() throws IOException {
        return knowledgeBase.ingestGrammarReference();
    }

    // Safe to leave enabled: ingestion is skipped when the same grammar reference is already stored.
    @Bean
    @ConditionalOnProperty(name = "rag.ingest-on-startup", havingValue = "true", matchIfMissing = true)
    CommandLineRunner ingestOnStartUp(RagService ragService, ConfigurableApplicationContext context,
                                      @Value("${rag.exit-after-ingestion:false}") boolean exitAfterIngestion) {
        return args -> {
            IngestionReport report = ragService.ingest();
            log.info(report.skipped()
                            ? "Grammar reference already ingested ({} segments, sha256 {}), skipping"
                            : "Grammar reference ingested: {} segments, sha256 {}",
                    report.segments(), report.sha256());
            if (exitAfterIngestion) {
                System.exit(SpringApplication.exit(context));
            }
        };
    }
}

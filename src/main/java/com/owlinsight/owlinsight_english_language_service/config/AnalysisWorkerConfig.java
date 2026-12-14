package com.owlinsight.owlinsight_english_language_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Thread pool for background analyses. Small on purpose: every analysis calls the local model,
 * which handles few requests at a time. When the queue is full, new analyses fail and can be re-run.
 */
@Configuration
@EnableScheduling // lease renewal and recovery of abandoned analyses
public class AnalysisWorkerConfig {
    @Bean
    public ThreadPoolTaskExecutor analysisExecutor(@Value("${analysis.worker.threads:2}") int threads,
                                                   @Value("${analysis.worker.queue-capacity:50}") int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("analysis-");
        return executor;
    }
}

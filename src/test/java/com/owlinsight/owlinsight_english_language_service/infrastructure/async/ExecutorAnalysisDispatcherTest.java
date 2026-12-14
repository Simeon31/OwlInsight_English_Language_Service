package com.owlinsight.owlinsight_english_language_service.infrastructure.async;

import com.owlinsight.owlinsight_english_language_service.bll.services.ActiveAnalyses;
import com.owlinsight.owlinsight_english_language_service.bll.services.AnalysisProcessor;
import com.owlinsight.owlinsight_english_language_service.config.AnalysisWorkerConfig;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class ExecutorAnalysisDispatcherTest {
    private final AnalysisProcessor processor = mock(AnalysisProcessor.class);
    private final ActiveAnalyses activeAnalyses = mock(ActiveAnalyses.class);
    private final CountDownLatch started = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final ThreadPoolTaskExecutor executor = new AnalysisWorkerConfig().analysisExecutor(1, 1);

    @BeforeEach
    void blockTheWorker() {
        executor.initialize();
        doAnswer(invocation -> {
            started.countDown();
            release.await();
            return null;
        }).when(processor).process(any());
    }

    @AfterEach
    void shutDown() {
        release.countDown();
        executor.shutdown();
    }

    @Test
    void returnsWhileTheAnalysisRunsAndRejectsWorkOnceTheQueueIsFull() throws Exception {
        ExecutorAnalysisDispatcher dispatcher = new ExecutorAnalysisDispatcher(executor, processor, activeAnalyses);
        UUID queued = UUID.randomUUID();

        dispatcher.dispatch(UUID.randomUUID()); // occupies the only thread
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        dispatcher.dispatch(queued);            // occupies the only queue slot

        UUID rejected = UUID.randomUUID();
        assertThatThrownBy(() -> dispatcher.dispatch(rejected))
                .isInstanceOf(GrammarReviewUnavailableException.class);
        verify(activeAnalyses).finished(rejected);

        release.countDown();
        verify(processor, timeout(5000)).process(queued);
        verify(activeAnalyses, timeout(5000)).finished(queued);
    }
}

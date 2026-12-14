package com.owlinsight.owlinsight_english_language_service.infrastructure.async;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.AnalysisDispatcher;
import com.owlinsight.owlinsight_english_language_service.bll.services.ActiveAnalyses;
import com.owlinsight.owlinsight_english_language_service.bll.services.AnalysisProcessor;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Runs analyses on the {@code analysisExecutor} thread pool. */
@Component
public class ExecutorAnalysisDispatcher implements AnalysisDispatcher {
    private final TaskExecutor executor;
    private final AnalysisProcessor processor;
    private final ActiveAnalyses activeAnalyses;

    public ExecutorAnalysisDispatcher(@Qualifier("analysisExecutor") TaskExecutor executor, AnalysisProcessor processor,
                                      ActiveAnalyses activeAnalyses) {
        this.executor = executor;
        this.processor = processor;
        this.activeAnalyses = activeAnalyses;
    }

    @Override
    public void dispatch(UUID analysisId) {
        activeAnalyses.started(analysisId);
        try {
            executor.execute(() -> run(analysisId));
        } catch (TaskRejectedException exception) {
            activeAnalyses.finished(analysisId);
            throw new GrammarReviewUnavailableException("Too many analyses are running", exception);
        }
    }

    private void run(UUID analysisId) {
        try {
            processor.process(analysisId);
        } finally {
            activeAnalyses.finished(analysisId);
        }
    }
}

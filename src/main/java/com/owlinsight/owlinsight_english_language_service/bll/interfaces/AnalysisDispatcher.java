package com.owlinsight.owlinsight_english_language_service.bll.interfaces;

import java.util.UUID;

/** Runs a queued analysis in the background. */
public interface AnalysisDispatcher {
    /**
     * @throws com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException if the work queue is full
     */
    void dispatch(UUID analysisId);
}

package com.owlinsight.owlinsight_english_language_service.domain.enums;

/**
 * Lifecycle of an analysis: QUEUED -> PROCESSING -> COMPLETED or FAILED.
 * A FAILED analysis can be queued again (re-run). The Java service uses the same statuses.
 */
public enum AnalysisStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED;

    public boolean isFinished() {
        return this == COMPLETED || this == FAILED;
    }
}

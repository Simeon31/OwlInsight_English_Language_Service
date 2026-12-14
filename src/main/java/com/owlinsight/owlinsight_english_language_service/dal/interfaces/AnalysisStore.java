package com.owlinsight.owlinsight_english_language_service.dal.interfaces;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisStore {
    /** Stores a new analysis and adds the event to the audit log: both are stored or neither. */
    void add(Analysis analysis, AuditEvent event);

    /**
     * Stores the analysis' new status, provided the stored one is still {@code expected}. This makes sure
     * that only one worker picks up an analysis, however often it was dispatched.
     *
     * @return false if the status had changed in the meantime; nothing is stored then
     */
    boolean updateStatus(Analysis analysis, AnalysisStatus expected);

    /**
     * Like {@link #updateStatus(Analysis, AnalysisStatus)}, and stores the suggestions found and adds the event
     * to the audit log: all are stored or none.
     */
    boolean updateStatus(Analysis analysis, AnalysisStatus expected, List<Suggestion> suggestions, AuditEvent event);

    Optional<Analysis> findById(UUID analysisId);

    /** Analyses that are QUEUED or PROCESSING. */
    List<Analysis> findUnfinished();

    /** Returns the analysis only if it belongs to the given user. */
    Optional<Analysis> findByIdForUser(UUID analysisId, String userId);

    /** Returns one zero-based page of the user's analyses, newest first. */
    AnalysisPage findPageForUser(String userId, int page, int size);
}

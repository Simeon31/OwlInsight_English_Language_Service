package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AuditEventType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;

import java.time.Instant;
import java.util.UUID;

import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireNonNull;
import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireText;

/**
 * One entry of the audit log: something that happened to a user's analysis. Events are only ever added,
 * so they keep what is overwritten elsewhere: earlier decisions and the reasons of failed runs. They refer to the text by
 * {@code analysisId} and never contain it. The Java service uses the same fields.
 *
 * @param suggestionId  only for decisions
 * @param oldValue      the status or decision before the event; null for a new analysis
 * @param newValue      the status or decision after the event
 * @param detail        the failure reason of a failed analysis
 * @param model         the model that reviewed the text; only for completed analyses
 * @param promptVersion the version of the prompts given to that model
 */
public record AuditEvent(UUID eventId, AuditEventType eventType, String userId, UUID analysisId, UUID suggestionId,
                         String oldValue, String newValue, String detail, String model, String promptVersion,
                         Instant occurredAt) {
    public AuditEvent {
        requireNonNull(eventId, "eventId");
        requireNonNull(eventType, "eventType");
        requireText(userId, "userId");
        requireNonNull(analysisId, "analysisId");
        requireText(newValue, "newValue");
        requireNonNull(occurredAt, "occurredAt");
    }

    public static AuditEvent submitted(Analysis analysis) {
        return statusChange(AuditEventType.ANALYSIS_SUBMITTED, analysis, null, null, analysis.getCreatedAt());
    }

    public static AuditEvent completed(Analysis analysis, ModelVersion modelVersion) {
        return statusChange(AuditEventType.ANALYSIS_COMPLETED, analysis, AnalysisStatus.PROCESSING, modelVersion,
                analysis.getCompletedAt());
    }

    public static AuditEvent failed(Analysis analysis, AnalysisStatus previous) {
        return statusChange(AuditEventType.ANALYSIS_FAILED, analysis, previous, null, analysis.getCompletedAt());
    }

    public static AuditEvent rerun(Analysis analysis, Instant now) {
        return statusChange(AuditEventType.ANALYSIS_RERUN, analysis, AnalysisStatus.FAILED, null, now);
    }

    public static AuditEvent decided(Analysis analysis, Suggestion suggestion, UserAction previous, Instant now) {
        return new AuditEvent(UUID.randomUUID(), AuditEventType.SUGGESTION_DECIDED, analysis.getUserId(),
                analysis.getAnalysisId(), suggestion.getSuggestionId(), previous.name(),
                suggestion.getUserAction().name(), null, null, null, now);
    }

    private static AuditEvent statusChange(AuditEventType type, Analysis analysis, AnalysisStatus previous,
                                           ModelVersion modelVersion, Instant occurredAt) {
        return new AuditEvent(UUID.randomUUID(), type, analysis.getUserId(), analysis.getAnalysisId(), null,
                previous == null ? null : previous.name(), analysis.getStatus().name(), analysis.getFailureReason(),
                modelVersion == null ? null : modelVersion.model(),
                modelVersion == null ? null : modelVersion.promptVersion(), occurredAt);
    }
}

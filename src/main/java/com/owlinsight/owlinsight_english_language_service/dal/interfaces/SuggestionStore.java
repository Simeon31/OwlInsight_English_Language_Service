package com.owlinsight.owlinsight_english_language_service.dal.interfaces;

import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SuggestionStore {
    /** Saves a decided suggestion and adds the event to the audit log: both are stored or neither. */
    void saveDecision(Suggestion suggestion, AuditEvent event);

    /** Suggestions of an analysis, ordered by their position in the text. */
    List<Suggestion> findByAnalysisId(UUID analysisId);

    Optional<Suggestion> findByIdAndAnalysisId(UUID suggestionId, UUID analysisId);
}

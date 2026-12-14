package com.owlinsight.owlinsight_english_language_service.pl.dtos;

import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /api/analyses/{analysisId}/suggestions/{suggestionId}.
 * ACCEPTED or REJECTED records a decision; PENDING undoes it.
 */
public record SuggestionRequest(
        @NotNull(message = "userAction must be one of PENDING, ACCEPTED, REJECTED")
        UserAction userAction) {
}

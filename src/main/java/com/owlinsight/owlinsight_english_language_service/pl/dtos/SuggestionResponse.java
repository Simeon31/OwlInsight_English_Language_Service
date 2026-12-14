package com.owlinsight.owlinsight_english_language_service.pl.dtos;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A single suggestion. Offsets index into the analysis' originalText (start inclusive, end exclusive),
 * so a client can highlight originalText.substring(startOffset, endOffset).
 */
public record SuggestionResponse(
        UUID suggestionId,
        IssueType issueType,
        Severity severity,
        int startOffset,
        int endOffset,
        String originalText,
        String suggestedText,
        String explanation,
        List<GrammarReference> references,
        UserAction userAction,
        Instant createdAt,
        Instant decidedAt) {

    public static SuggestionResponse from(Suggestion suggestion) {
        return new SuggestionResponse(
                suggestion.getSuggestionId(), suggestion.getIssueType(), suggestion.getSeverity(),
                suggestion.getStartOffset(), suggestion.getEndOffset(),
                suggestion.getOriginalText(), suggestion.getSuggestedText(), suggestion.getExplanation(),
                suggestion.getReferences(), suggestion.getUserAction(),
                suggestion.getCreatedAt(), suggestion.getDecidedAt());
    }
}

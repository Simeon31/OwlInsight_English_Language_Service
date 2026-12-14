package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;

import java.util.List;

/**
 * A correction proposed by the grammar reviewer, before it is located in the text and stored.
 * {@code originalText} is the exact span of the reviewed text the correction replaces.
 */
public record ProposedSuggestion(
        IssueType issueType,
        Severity severity,
        String originalText,
        String suggestedText,
        String explanation,
        List<GrammarReference> references) {

    /** True if the proposal names a span to replace and actually changes it. */
    public boolean changesText() {
        return originalText != null && !originalText.isEmpty()
                && suggestedText != null && !suggestedText.equals(originalText);
    }
}

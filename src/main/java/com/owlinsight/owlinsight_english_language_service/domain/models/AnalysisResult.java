package com.owlinsight.owlinsight_english_language_service.domain.models;

import java.util.List;
import java.util.Objects;

import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.require;

/**
 * An analysis together with its suggestions, ordered by position in the text.
 */
public record AnalysisResult(Analysis analysis, List<Suggestion> suggestions) {

    public AnalysisResult {
        Objects.requireNonNull(analysis, "analysis");
        require(suggestions.stream().allMatch(s -> s.getAnalysisId().equals(analysis.getAnalysisId())),
                "Every suggestion must belong to the analysis");
        suggestions = suggestions.stream().sorted(Suggestion.BY_POSITION).toList();
    }

    /**
     * The original text with every ACCEPTED suggestion applied. Suggestions never overlap,
     * so applying them from the end of the text backwards keeps earlier offsets valid.
     */
    public String correctedText() {
        StringBuilder text = new StringBuilder(analysis.getOriginalText());
        suggestions.stream()
                .filter(Suggestion::isAccepted)
                .sorted(Suggestion.BY_POSITION.reversed())
                .forEach(s -> s.applyTo(text));
        return text.toString();
    }
}

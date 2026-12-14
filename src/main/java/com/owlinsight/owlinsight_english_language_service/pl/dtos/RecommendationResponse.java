package com.owlinsight.owlinsight_english_language_service.pl.dtos;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An analysis with its suggestions. While status is QUEUED or PROCESSING there are no suggestions yet: poll GET
 * again. On FAILED, {@code failureReason} says why and POST .../rerun retries. {@code correctedText} is the original text with every
 * ACCEPTED suggestion applied; it equals {@code originalText} until the user accepts something.
 */
public record RecommendationResponse(
        UUID analysisId,
        AnalysisStatus status,
        String failureReason,
        String originalText,
        String correctedText,
        Instant createdAt,
        Instant completedAt,
        List<SuggestionResponse> suggestions
) {
    public static RecommendationResponse from(AnalysisResult result) {
        return new RecommendationResponse(
                result.analysis().getAnalysisId(),
                result.analysis().getStatus(),
                result.analysis().getFailureReason(),
                result.analysis().getOriginalText(),
                result.correctedText(),
                result.analysis().getCreatedAt(),
                result.analysis().getCompletedAt(),
                result.suggestions().stream().map(SuggestionResponse::from).toList());
    }
}

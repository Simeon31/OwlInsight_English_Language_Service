package com.owlinsight.owlinsight_english_language_service.pl.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/analyses: the English text to review.
 */
public record RecommendationRequest(
        @NotBlank(message = "text must not be blank")
        @Size(max = RecommendationRequest.MAX_TEXT_LENGTH,
                message = "text must be at most " + RecommendationRequest.MAX_TEXT_LENGTH + " characters")
        String text
) {
    public static final int MAX_TEXT_LENGTH = 5000;
}

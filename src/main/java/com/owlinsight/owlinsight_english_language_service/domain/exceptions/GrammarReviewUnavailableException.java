package com.owlinsight.owlinsight_english_language_service.domain.exceptions;

/**
 * Thrown when the language model or knowledge base cannot produce a review, or no worker is free for it.
 * The analysis is then marked FAILED with this message, so the user can re-run it.
 */
public class GrammarReviewUnavailableException extends RuntimeException {
    public GrammarReviewUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.owlinsight.owlinsight_english_language_service.domain.exceptions;

/**
 * Thrown when an operation is not allowed in the analysis' current state,
 * e.g. re-running an analysis that did not fail.
 */
public class InvalidStateTransitionException extends RuntimeException {
    public InvalidStateTransitionException(String message) {
        super(message);
    }
}

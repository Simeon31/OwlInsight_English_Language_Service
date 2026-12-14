package com.owlinsight.owlinsight_english_language_service.domain.enums;

/**
 * The end user's decision on a suggestion. Every suggestion starts as PENDING.
 * Setting it back to PENDING undoes an earlier decision.
 */
public enum UserAction {
    PENDING,
    ACCEPTED,
    REJECTED
}

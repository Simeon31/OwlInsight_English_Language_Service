package com.owlinsight.owlinsight_english_language_service.domain.models;

/**
 * An excerpt from the ingested grammar book that backs a suggestion.
 */
public record GrammarReference(String source, String excerpt) {
}

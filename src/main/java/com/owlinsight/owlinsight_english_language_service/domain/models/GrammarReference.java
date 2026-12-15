package com.owlinsight.owlinsight_english_language_service.domain.models;

/**
 * An excerpt from the ingested grammar book that backs a suggestion, with the credit the book's licence asks for.
 * Suggestions stored before the credit existed only have a source and an excerpt.
 */
public record GrammarReference(String source, String excerpt, String authors, String url,
                               String license, String licenseUrl) {
}

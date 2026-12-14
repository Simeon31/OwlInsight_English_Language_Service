package com.owlinsight.owlinsight_english_language_service.dal.interfaces;

import com.owlinsight.owlinsight_english_language_service.domain.models.ProposedSuggestion;

import java.util.List;

/**
 * Produces grammar suggestions for a text, grounded in the ingested grammar book (RAG).
 * Each proposal carries its explanation, issue type, severity and the book excerpts
 * (references) it is based on. Recording the user's decision is the service's job.
 */
public interface GrammarSuggestion {
    List<ProposedSuggestion> provideGrammarSuggestions(String text);
}

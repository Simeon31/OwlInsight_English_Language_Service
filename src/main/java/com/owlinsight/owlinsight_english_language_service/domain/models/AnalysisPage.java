package com.owlinsight.owlinsight_english_language_service.domain.models;

import java.util.List;

/**
 * One page of a user's analyses, newest first. {@code page} is zero-based and
 * {@code totalItems} counts the analyses on all pages.
 */
public record AnalysisPage(List<Analysis> analyses, int page, int size, long totalItems) {

    public AnalysisPage {
        analyses = List.copyOf(analyses);
    }
}

package com.owlinsight.owlinsight_english_language_service.pl.dtos;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One page of a user's past analyses, newest first. Items leave out the suggestions;
 * GET /api/analyses/{analysisId} returns them.
 */
public record AnalysisListResponse(
        List<Item> items,
        int page,
        int size,
        long totalItems
) {
    public record Item(UUID analysisId, AnalysisStatus status, String originalText, Instant createdAt) {
        static Item from(Analysis analysis) {
            return new Item(analysis.getAnalysisId(), analysis.getStatus(), analysis.getOriginalText(),
                    analysis.getCreatedAt());
        }
    }

    public static AnalysisListResponse from(AnalysisPage page) {
        return new AnalysisListResponse(page.analyses().stream().map(Item::from).toList(),
                page.page(), page.size(), page.totalItems());
    }
}

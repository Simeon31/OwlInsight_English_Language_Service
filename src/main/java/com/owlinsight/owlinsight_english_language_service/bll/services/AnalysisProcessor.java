package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarSuggestion;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.ModelVersion;
import com.owlinsight.owlinsight_english_language_service.domain.models.ProposedSuggestion;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Runs one queued analysis: reviews the text and stores the suggestions, all PENDING. Any failure marks
 * the analysis FAILED with a message the user can act on; nothing is thrown to the caller.
 */
@Service
public class AnalysisProcessor {
    private static final Logger log = LoggerFactory.getLogger(AnalysisProcessor.class);

    private final AnalysisStore analyses;
    private final GrammarSuggestion grammarSuggestion;
    private final ModelVersion modelVersion;
    private final Clock clock;

    public AnalysisProcessor(AnalysisStore analyses, GrammarSuggestion grammarSuggestion,
                             ModelVersion modelVersion, Clock clock) {
        this.analyses = analyses;
        this.grammarSuggestion = grammarSuggestion;
        this.modelVersion = modelVersion;
        this.clock = clock;
    }

    public void process(UUID analysisId) {
        try {
            Analysis analysis = analyses.findById(analysisId).orElse(null);
            if (analysis == null || analysis.getStatus() != AnalysisStatus.QUEUED) {
                log.warn("Analysis {} is not queued (any more) and will not run", analysisId);
                return;
            }
            analysis.start();
            if (!analyses.updateStatus(analysis, AnalysisStatus.QUEUED)) {
                log.warn("Analysis {} was picked up by another worker", analysisId);
                return;
            }
            List<ProposedSuggestion> proposals = grammarSuggestion.provideGrammarSuggestions(analysis.getOriginalText());
            Instant now = clock.instant();
            List<Suggestion> located = analysis.locate(proposals, now);
            analysis.complete(now);
            if (analyses.updateStatus(analysis, AnalysisStatus.PROCESSING, located,
                    AuditEvent.completed(analysis, modelVersion))) {
                log.info("Analysis {} completed with {} suggestions", analysisId, located.size());
            } else {
                log.warn("Analysis {} changed while it was running; its result was discarded", analysisId);
            }
        } catch (GrammarReviewUnavailableException exception) {
            log.error("Analysis {} failed", analysisId, exception);
            markFailed(analysisId, exception.getMessage() + ". Please re-run the analysis.");
        } catch (RuntimeException exception) {
            log.error("Analysis {} failed unexpectedly", analysisId, exception);
            markFailed(analysisId, "The analysis failed unexpectedly. Please re-run the analysis.");
        }
    }

    /**
     * Works on a fresh copy, because the in-memory analysis may already be COMPLETED when only its final save
     * failed. If the store itself is down, {@link UnfinishedAnalysisRecovery}
     * fails the analysis once the store is back.
     */
    private void markFailed(UUID analysisId, String reason) {
        try {
            analyses.findById(analysisId)
                    .filter(stored -> !stored.getStatus().isFinished())
                    .ifPresent(stored -> {
                        AnalysisStatus previous = stored.getStatus();
                        stored.fail(reason, clock.instant());
                        analyses.updateStatus(stored, previous, List.of(), AuditEvent.failed(stored, previous));
                    });
        } catch (RuntimeException exception) {
            log.error("Could not record the failure of analysis {}", analysisId, exception);
        }
    }
}

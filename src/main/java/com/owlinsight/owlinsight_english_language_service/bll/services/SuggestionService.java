package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.AnalysisDispatcher;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.SuggestionStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.InvalidStateTransitionException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The user-facing use cases: submit a text, follow its analysis, decide on suggestions, re-run. This class
 * coordinates; the rules live in {@link Analysis} and {@link Suggestion}. The review itself runs in the
 * background ({@link AnalysisProcessor}), because a local model takes a while.
 */
@Service
public class SuggestionService {
    private final AnalysisStore analyses;
    private final SuggestionStore suggestions;
    private final AnalysisDispatcher dispatcher;
    private final Clock clock;

    public SuggestionService(AnalysisStore analyses, SuggestionStore suggestions,
                             AnalysisDispatcher dispatcher, Clock clock) {
        this.analyses = analyses;
        this.suggestions = suggestions;
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    /** Stores the text as a QUEUED analysis and starts reviewing it in the background. */
    public AnalysisResult submit(String userId, String text) {
        Analysis analysis = Analysis.submit(userId, text, clock.instant());
        analyses.add(analysis, AuditEvent.submitted(analysis));
        return dispatch(analysis);
    }

    /** Queues a failed analysis again. */
    public AnalysisResult rerun(String userId, UUID analysisId) {
        Analysis analysis = requireAnalysis(userId, analysisId);
        analysis.requeue();
        if (!analyses.updateStatus(analysis, AnalysisStatus.FAILED, List.of(),
                AuditEvent.rerun(analysis, clock.instant()))) {
            throw new InvalidStateTransitionException("The analysis is already being re-run");
        }
        return dispatch(analysis);
    }

    /** One zero-based page of the user's past analyses, newest first. */
    public AnalysisPage findAnalyses(String userId, int page, int size) {
        return analyses.findPageForUser(userId, page, size);
    }

    public AnalysisResult findAnalysis(String userId, UUID analysisId) {
        Analysis analysis = requireAnalysis(userId, analysisId);
        return new AnalysisResult(analysis, suggestions.findByAnalysisId(analysisId));
    }

    /**
     * Records the user's decision on one suggestion. Decisions can be changed;
     * PENDING undoes a previous decision.
     */
    public AnalysisResult decide(String userId, UUID analysisId, UUID suggestionId, UserAction action) {
        Analysis analysis = requireAnalysis(userId, analysisId);
        Suggestion suggestion = suggestions.findByIdAndAnalysisId(suggestionId, analysisId)
                .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId));
        Instant now = clock.instant();
        UserAction previous = suggestion.getUserAction();
        suggestion.decide(action, now);
        suggestions.saveDecision(suggestion, AuditEvent.decided(analysis, suggestion, previous, now));
        return new AnalysisResult(analysis, suggestions.findByAnalysisId(analysisId));
    }

    private AnalysisResult dispatch(Analysis analysis) {
        try {
            dispatcher.dispatch(analysis.getAnalysisId());
        } catch (GrammarReviewUnavailableException exception) {
            // Keep the analysis, so the user sees why it failed and can re-run it later
            analysis.fail(exception.getMessage() + ". Please re-run the analysis in a moment.", clock.instant());
            analyses.updateStatus(analysis, AnalysisStatus.QUEUED, List.of(),
                    AuditEvent.failed(analysis, AnalysisStatus.QUEUED));
        }
        return new AnalysisResult(analysis, List.of());
    }

    // Unknown IDs and IDs owned by another user both yield 404, so callers cannot probe for other users' data.
    private Analysis requireAnalysis(String userId, UUID analysisId) {
        return analyses.findByIdForUser(analysisId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Analysis not found: " + analysisId));
    }
}

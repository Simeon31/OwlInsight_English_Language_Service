package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.AnalysisDispatcher;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarSuggestion;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.SuggestionStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AuditEventType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.InvalidStateTransitionException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.ModelVersion;
import com.owlinsight.owlinsight_english_language_service.domain.models.ProposedSuggestion;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class SuggestionServiceTest {
    private static final String USER = "user-1";
    private static final String TEXT = "She go to school. She go home.";
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final ModelVersion MODEL = new ModelVersion("test-model", "prompt-1");

    private final List<AuditEvent> events = new ArrayList<>();
    private final InMemorySuggestionStore suggestions = new InMemorySuggestionStore();
    private final InMemoryAnalysisStore analyses = new InMemoryAnalysisStore();

    private SuggestionService serviceReturning(ProposedSuggestion... proposals) {
        return serviceUsing(text -> List.of(proposals));
    }

    /** Runs each analysis right away, on the calling thread. */
    private SuggestionService serviceUsing(GrammarSuggestion reviewer) {
        return serviceWith(processorUsing(reviewer)::process);
    }

    private SuggestionService serviceWith(AnalysisDispatcher dispatcher) {
        return new SuggestionService(analyses, suggestions, dispatcher, CLOCK);
    }

    private AnalysisProcessor processorUsing(GrammarSuggestion reviewer) {
        return new AnalysisProcessor(analyses, reviewer, MODEL, CLOCK);
    }

    private static AnalysisResult analyze(SuggestionService service) {
        UUID id = service.submit(USER, TEXT).analysis().getAnalysisId();
        return service.findAnalysis(USER, id);
    }

    private static ProposedSuggestion proposal(String original, String suggested) {
        return new ProposedSuggestion(IssueType.GRAMMAR, Severity.ERROR, original, suggested,
                "Third person singular takes -es.", List.of(new GrammarReference("Grammar Book", "excerpt", "An Author", "https://book", "CC BY", "https://licence")));
    }

    @Test
    void locatesRepeatedSpansAtDistinctOffsetsAndStartsPending() {
        AnalysisResult result = analyze(serviceReturning(proposal("go", "goes"), proposal("go", "goes")));

        assertThat(result.suggestions()).hasSize(2);
        assertThat(result.suggestions()).extracting(Suggestion::getStartOffset).containsExactly(4, 22);
        assertThat(result.suggestions()).allSatisfy(s -> {
            assertThat(TEXT.substring(s.getStartOffset(), s.getEndOffset())).isEqualTo("go");
            assertThat(s.getUserAction()).isEqualTo(UserAction.PENDING);
            assertThat(s.getCreatedAt()).isEqualTo(NOW);
            assertThat(s.getAnalysisId()).isEqualTo(result.analysis().getAnalysisId());
        });
        assertThat(result.correctedText()).isEqualTo(TEXT);
    }

    @Test
    void dropsProposalsThatCannotBeAppliedSafely() {
        AnalysisResult result = analyze(serviceReturning(
                proposal("She go to", "She goes to"),
                proposal("go to school", "goes to school"), // overlaps the first, only one occurrence
                proposal("not in the text", "x"),
                proposal("home", "home"),                   // no change
                proposal("", "x"),
                proposal(null, "x")));

        assertThat(result.suggestions()).singleElement()
                .extracting(Suggestion::getOriginalText).isEqualTo("She go to");
    }

    @Test
    void correctedTextAppliesOnlyAcceptedSuggestions() {
        SuggestionService service = serviceReturning(proposal("go", "goes"), proposal("go", "goes"));
        AnalysisResult analysis = analyze(service);
        UUID id = analysis.analysis().getAnalysisId();
        List<Suggestion> found = analysis.suggestions();

        service.decide(USER, id, found.get(0).getSuggestionId(), UserAction.ACCEPTED);
        AnalysisResult afterReject = service.decide(USER, id, found.get(1).getSuggestionId(), UserAction.REJECTED);
        assertThat(afterReject.correctedText()).isEqualTo("She goes to school. She go home.");
        assertThat(afterReject.suggestions().get(1).getDecidedAt()).isEqualTo(NOW);

        AnalysisResult afterAccept = service.decide(USER, id, found.get(1).getSuggestionId(), UserAction.ACCEPTED);
        assertThat(afterAccept.correctedText()).isEqualTo("She goes to school. She goes home.");

        AnalysisResult afterUndo = service.decide(USER, id, found.get(0).getSuggestionId(), UserAction.PENDING);
        assertThat(afterUndo.correctedText()).isEqualTo("She go to school. She goes home.");
        assertThat(afterUndo.suggestions().get(0).getDecidedAt()).isNull();
    }

    @Test
    void anotherUserCannotSeeOrDecide() {
        SuggestionService service = serviceReturning(proposal("go", "goes"));
        AnalysisResult analysis = analyze(service);
        UUID id = analysis.analysis().getAnalysisId();
        UUID suggestionId = analysis.suggestions().getFirst().getSuggestionId();

        assertThatThrownBy(() -> service.findAnalysis("intruder", id))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.decide("intruder", id, suggestionId, UserAction.ACCEPTED))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void unknownSuggestionIsNotFound() {
        SuggestionService service = serviceReturning(proposal("go", "goes"));
        UUID id = analyze(service).analysis().getAnalysisId();

        assertThatThrownBy(() -> service.decide(USER, id, UUID.randomUUID(), UserAction.ACCEPTED))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void submittingReturnsQueuedWithoutWaitingForTheReview() {
        List<UUID> dispatched = new ArrayList<>();

        AnalysisResult submitted = serviceWith(dispatched::add).submit(USER, TEXT);

        assertThat(submitted.analysis().getStatus()).isEqualTo(AnalysisStatus.QUEUED);
        assertThat(submitted.suggestions()).isEmpty();
        assertThat(submitted.correctedText()).isEqualTo(TEXT);
        assertThat(dispatched).containsExactly(submitted.analysis().getAnalysisId());
    }

    @Test
    void failedReviewCanBeRerun() {
        List<ProposedSuggestion> proposals = new ArrayList<>();
        SuggestionService service = serviceUsing(text -> {
            if (proposals.isEmpty()) {
                throw new GrammarReviewUnavailableException("The language model could not review the text", null);
            }
            return proposals;
        });
        Analysis failed = analyze(service).analysis();
        assertThat(failed.getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(failed.getFailureReason())
                .isEqualTo("The language model could not review the text. Please re-run the analysis.");

        proposals.add(proposal("go", "goes"));
        assertThatThrownBy(() -> service.rerun("intruder", failed.getAnalysisId()))
                .isInstanceOf(ResourceNotFoundException.class);
        service.rerun(USER, failed.getAnalysisId());

        AnalysisResult completed = service.findAnalysis(USER, failed.getAnalysisId());
        assertThat(completed.analysis().getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(completed.analysis().getFailureReason()).isNull();
        assertThat(completed.suggestions()).hasSize(1);
        assertThat(events).extracting(AuditEvent::eventType).containsExactly(
                AuditEventType.ANALYSIS_SUBMITTED, AuditEventType.ANALYSIS_FAILED,
                AuditEventType.ANALYSIS_RERUN, AuditEventType.ANALYSIS_COMPLETED);
        assertThatThrownBy(() -> service.rerun(USER, failed.getAnalysisId()))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void unexpectedErrorsDoNotLeakIntoTheFailureReason() {
        AnalysisResult result = analyze(serviceUsing(text -> {
            throw new IllegalStateException("secret internals");
        }));

        assertThat(result.analysis().getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(result.analysis().getFailureReason()).doesNotContain("secret");
    }

    @Test
    void aFullQueueFailsTheAnalysisSoItCanBeRerun() {
        AnalysisResult submitted = serviceWith(id -> {
            throw new GrammarReviewUnavailableException("Too many analyses are running", null);
        }).submit(USER, TEXT);

        assertThat(submitted.analysis().getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(analyses.findUnfinished()).isEmpty();
    }

    @Test
    void anAnalysisDispatchedTwiceRunsOnce() {
        AnalysisProcessor processor = processorUsing(text -> List.of(proposal("go", "goes")));
        SuggestionService service = serviceWith(id -> {
            processor.process(id);
            processor.process(id);
        });

        assertThat(analyze(service).suggestions()).hasSize(1);
    }

    @Test
    void analysesInterruptedByARestartAreFailed() {
        SuggestionService service = serviceWith(id -> { }); // never runs, as if the service stopped
        UUID id = service.submit(USER, TEXT).analysis().getAnalysisId();

        UnfinishedAnalysisRecovery recovery = new UnfinishedAnalysisRecovery(analyses, new InMemoryAnalysisLeases(), CLOCK);
        recovery.failAbandonedAnalyses(); // may just have been submitted
        assertThat(service.findAnalysis(USER, id).analysis().getStatus()).isEqualTo(AnalysisStatus.QUEUED);
        recovery.failAbandonedAnalyses();

        Analysis analysis = service.findAnalysis(USER, id).analysis();
        assertThat(analysis.getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(analysis.getFailureReason()).contains("restart");
    }

    @Test
    void analysesOfAnotherRunningInstanceAreLeftAlone() {
        SuggestionService service = serviceWith(id -> { });
        UUID id = service.submit(USER, TEXT).analysis().getAnalysisId();
        InMemoryAnalysisLeases leases = new InMemoryAnalysisLeases();
        UnfinishedAnalysisRecovery recovery = new UnfinishedAnalysisRecovery(analyses, leases, CLOCK);

        new ActiveAnalyses(leases, CLOCK).started(id); // the other instance
        recovery.failAbandonedAnalyses();
        recovery.failAbandonedAnalyses();
        assertThat(service.findAnalysis(USER, id).analysis().getStatus()).isEqualTo(AnalysisStatus.QUEUED);

        leases.untilById.put(id, NOW); // expired: the other instance crashed
        recovery.failAbandonedAnalyses();
        recovery.failAbandonedAnalyses();
        assertThat(service.findAnalysis(USER, id).analysis().getStatus()).isEqualTo(AnalysisStatus.FAILED);
    }

    @Test
    void auditLogKeepsEveryDecisionAndTheModelUsed() {
        SuggestionService service = serviceReturning(proposal("go", "goes"));
        AnalysisResult analysis = analyze(service);
        UUID id = analysis.analysis().getAnalysisId();
        UUID suggestionId = analysis.suggestions().getFirst().getSuggestionId();
        service.decide(USER, id, suggestionId, UserAction.ACCEPTED);
        service.decide(USER, id, suggestionId, UserAction.REJECTED);
        service.decide(USER, id, suggestionId, UserAction.PENDING);

        assertThat(events)
                .extracting(AuditEvent::eventType, AuditEvent::suggestionId, AuditEvent::oldValue, AuditEvent::newValue)
                .containsExactly(
                        tuple(AuditEventType.ANALYSIS_SUBMITTED, null, null, "QUEUED"),
                        tuple(AuditEventType.ANALYSIS_COMPLETED, null, "PROCESSING", "COMPLETED"),
                        tuple(AuditEventType.SUGGESTION_DECIDED, suggestionId, "PENDING", "ACCEPTED"),
                        tuple(AuditEventType.SUGGESTION_DECIDED, suggestionId, "ACCEPTED", "REJECTED"),
                        tuple(AuditEventType.SUGGESTION_DECIDED, suggestionId, "REJECTED", "PENDING"));
        assertThat(events).allSatisfy(event -> {
            assertThat(event.userId()).isEqualTo(USER);
            assertThat(event.analysisId()).isEqualTo(id);
            assertThat(event.occurredAt()).isEqualTo(NOW);
        });
        assertThat(events.get(1).model()).isEqualTo("test-model");
        assertThat(events.get(1).promptVersion()).isEqualTo("prompt-1");
    }

    class InMemoryAnalysisStore implements AnalysisStore {
        final Map<UUID, Analysis> byId = new LinkedHashMap<>();

        @Override
        public void add(Analysis analysis, AuditEvent event) {
            byId.put(analysis.getAnalysisId(), copy(analysis));
            events.add(event);
        }

        @Override
        public boolean updateStatus(Analysis analysis, AnalysisStatus expected) {
            if (byId.get(analysis.getAnalysisId()).getStatus() != expected) {
                return false;
            }
            byId.put(analysis.getAnalysisId(), copy(analysis));
            return true;
        }

        @Override
        public boolean updateStatus(Analysis analysis, AnalysisStatus expected, List<Suggestion> located,
                                    AuditEvent event) {
            if (!updateStatus(analysis, expected)) {
                return false;
            }
            located.forEach(s -> suggestions.byId.put(s.getSuggestionId(), s));
            events.add(event);
            return true;
        }

        @Override
        public Optional<Analysis> findById(UUID analysisId) {
            return Optional.ofNullable(byId.get(analysisId)).map(this::copy);
        }

        @Override
        public List<Analysis> findUnfinished() {
            return byId.values().stream().filter(a -> !a.getStatus().isFinished()).map(this::copy).toList();
        }

        // Like a database, so changing a loaded analysis does not change the stored one
        private Analysis copy(Analysis a) {
            return Analysis.restore(a.getAnalysisId(), a.getUserId(), a.getOriginalText(), a.getStatus(),
                    a.getFailureReason(), a.getCreatedAt(), a.getCompletedAt());
        }

        @Override
        public Optional<Analysis> findByIdForUser(UUID analysisId, String userId) {
            return findById(analysisId).filter(a -> a.isOwnedBy(userId));
        }

        @Override
        public AnalysisPage findPageForUser(String userId, int page, int size) {
            List<Analysis> owned = byId.values().stream()
                    .filter(a -> a.isOwnedBy(userId))
                    .sorted(Comparator.comparing(Analysis::getCreatedAt).reversed())
                    .toList();
            List<Analysis> content = owned.stream().skip((long) page * size).limit(size).toList();
            return new AnalysisPage(content, page, size, owned.size());
        }
    }

    class InMemorySuggestionStore implements SuggestionStore {
        final Map<UUID, Suggestion> byId = new LinkedHashMap<>();

        @Override
        public void saveDecision(Suggestion suggestion, AuditEvent event) {
            byId.put(suggestion.getSuggestionId(), suggestion);
            events.add(event);
        }

        @Override
        public List<Suggestion> findByAnalysisId(UUID analysisId) {
            return byId.values().stream()
                    .filter(s -> s.getAnalysisId().equals(analysisId))
                    .sorted(Comparator.comparingInt(Suggestion::getStartOffset))
                    .toList();
        }

        @Override
        public Optional<Suggestion> findByIdAndAnalysisId(UUID suggestionId, UUID analysisId) {
            return Optional.ofNullable(byId.get(suggestionId)).filter(s -> s.getAnalysisId().equals(analysisId));
        }
    }
}

package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.AnalysisDispatcher;
import com.owlinsight.owlinsight_english_language_service.bll.services.AnalysisProcessor;
import com.owlinsight.owlinsight_english_language_service.bll.services.SuggestionService;
import com.owlinsight.owlinsight_english_language_service.config.ClockConfig;
import com.owlinsight.owlinsight_english_language_service.config.MongoTransactionConfig;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AnalysisMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AnalysisRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventDocument;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarSuggestion;
import com.owlinsight.owlinsight_english_language_service.dal.repositories.AnalysisMongoStore;
import com.owlinsight.owlinsight_english_language_service.dal.repositories.SuggestionMongoStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AuditEventType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.ModelVersion;
import com.owlinsight.owlinsight_english_language_service.domain.models.ProposedSuggestion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

/**
 * Persists an analysis and decisions in a real MongoDB (Testcontainers, requires Docker).
 * The language model is replaced by a fixed GrammarSuggestion, and analyses run on the calling thread.
 */
@DataMongoTest
@Import({TestcontainersConfiguration.class, ClockConfig.class, MongoTransactionConfig.class,
        AnalysisMongoStore.class, SuggestionMongoStore.class,
        SuggestionService.class, AnalysisProcessor.class, SuggestionIntegrationTests.FixedSuggestions.class})
class SuggestionIntegrationTests {
    @Autowired
    private SuggestionService service;

    @Autowired
    private AnalysisStore store;

    @Autowired
    private AnalysisMongoRepository analyses;

    @Autowired
    private SuggestionMongoRepository suggestions;

    @MockitoSpyBean
    private AuditEventMongoRepository auditEvents;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void cleanDatabase() {
        analyses.deleteAll();
        suggestions.deleteAll();
        mongo.remove(AuditEventDocument.class).all();
    }

    @Test
    void storesAnAuditEventWithTheAnalysisAndWithTheDecision() {
        AnalysisResult created = analyze();
        service.decide("user-1", created.analysis().getAnalysisId(),
                created.suggestions().getFirst().getSuggestionId(), UserAction.ACCEPTED);

        assertThat(mongo.findAll(AuditEventDocument.class))
                .allSatisfy(e -> assertThat(e.getAnalysisId()).isEqualTo(created.analysis().getAnalysisId().toString()))
                .extracting(AuditEventDocument::getEventType)
                .containsExactlyInAnyOrder(AuditEventType.ANALYSIS_SUBMITTED, AuditEventType.ANALYSIS_COMPLETED,
                        AuditEventType.SUGGESTION_DECIDED);
    }

    @Test
    void aFailedCompletionStoresNoSuggestionsAndFailsTheAnalysis() {
        doThrow(new IllegalStateException("Simulated failure")).when(auditEvents).insert(argThat(
                (AuditEventDocument e) -> e != null && e.getEventType() == AuditEventType.ANALYSIS_COMPLETED));

        AnalysisResult result = analyze();

        assertThat(result.analysis().getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(result.analysis().getFailureReason()).isNotBlank();
        assertThat(suggestions.count()).isZero();
        assertThat(store.findUnfinished()).isEmpty();
    }

    @Test
    void onlyOneWorkerCanPickUpAnAnalysis() {
        Analysis analysis = Analysis.submit("user-1", "They was late.", Instant.parse("2026-12-01T10:00:00Z"));
        store.add(analysis, AuditEvent.submitted(analysis));
        assertThat(store.findUnfinished()).hasSize(1);

        analysis.start();
        assertThat(store.updateStatus(analysis, AnalysisStatus.QUEUED)).isTrue();
        assertThat(store.updateStatus(analysis, AnalysisStatus.QUEUED)).isFalse();
        assertThat(store.findById(analysis.getAnalysisId()).orElseThrow().getStatus())
                .isEqualTo(AnalysisStatus.PROCESSING);
    }

    @Test
    void analysesStoredBeforeStatusesExistedAreCompleted() {
        Analysis analysis = Analysis.submit("user-1", "They was late.", Instant.parse("2026-12-01T10:00:00Z"));
        AnalysisRepository legacy = AnalysisRepository.from(analysis);
        legacy.setStatus(null);
        analyses.save(legacy);

        Analysis loaded = service.findAnalysis("user-1", analysis.getAnalysisId()).analysis();
        assertThat(loaded.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(loaded.getCompletedAt()).isEqualTo(loaded.getCreatedAt());
        assertThat(store.findUnfinished()).isEmpty();
    }

    private AnalysisResult analyze() {
        UUID id = service.submit("user-1", "They was late.").analysis().getAnalysisId();
        return service.findAnalysis("user-1", id);
    }

    @Test
    void aFailedAuditEventRollsBackTheSubmission() {
        doThrow(new IllegalStateException("Simulated failure")).when(auditEvents).insert(any(AuditEventDocument.class));

        assertThatThrownBy(() -> service.submit("user-1", "They was late.")).isInstanceOf(IllegalStateException.class);

        assertThat(analyses.count()).isZero();
        assertThat(suggestions.count()).isZero();
    }

    @Test
    void aFailedAuditEventRollsBackTheDecision() {
        AnalysisResult created = analyze();
        doThrow(new IllegalStateException("Simulated failure")).when(auditEvents).insert(any(AuditEventDocument.class));

        assertThatThrownBy(() -> service.decide("user-1", created.analysis().getAnalysisId(),
                created.suggestions().getFirst().getSuggestionId(), UserAction.ACCEPTED))
                .isInstanceOf(IllegalStateException.class);

        assertThat(service.findAnalysis("user-1", created.analysis().getAnalysisId()).suggestions()).singleElement()
                .satisfies(s -> assertThat(s.getUserAction()).isEqualTo(UserAction.PENDING));
    }

    @Test
    void storesAnalysisAndAppliesAcceptedSuggestion() {
        AnalysisResult created = analyze();
        assertThat(created.suggestions()).singleElement()
                .satisfies(s -> assertThat(s.getUserAction()).isEqualTo(UserAction.PENDING));

        service.decide("user-1", created.analysis().getAnalysisId(),
                created.suggestions().getFirst().getSuggestionId(), UserAction.ACCEPTED);

        AnalysisResult reloaded = service.findAnalysis("user-1", created.analysis().getAnalysisId());
        assertThat(reloaded.correctedText()).isEqualTo("They were late.");
        assertThat(reloaded.suggestions()).singleElement().satisfies(s -> {
            assertThat(s.getUserAction()).isEqualTo(UserAction.ACCEPTED);
            assertThat(s.getDecidedAt()).isNotNull();
            assertThat(s.getReferences()).extracting(GrammarReference::source).containsExactly("Grammar Book");
        });
    }

    @Test
    void listsOnlyTheUsersAnalysesNewestFirstInPages() {
        Instant start = Instant.parse("2026-12-01T10:00:00Z");
        storeAnalysis("user-1", "oldest", start);
        storeAnalysis("user-1", "newest", start.plusSeconds(2));
        storeAnalysis("user-1", "middle", start.plusSeconds(1));
        storeAnalysis("user-2", "someone else's", start.plusSeconds(3));

        AnalysisPage first = service.findAnalyses("user-1", 0, 2);
        AnalysisPage second = service.findAnalyses("user-1", 1, 2);

        assertThat(first.analyses()).extracting(Analysis::getOriginalText).containsExactly("newest", "middle");
        assertThat(second.analyses()).extracting(Analysis::getOriginalText).containsExactly("oldest");
        assertThat(first.totalItems()).isEqualTo(3);
        assertThat(service.findAnalyses("user-3", 0, 2).analyses()).isEmpty();
    }

    private void storeAnalysis(String userId, String text, Instant createdAt) {
        analyses.save(AnalysisRepository.from(Analysis.submit(userId, text, createdAt)));
    }

    @TestConfiguration
    static class FixedSuggestions {
        @Bean
        ModelVersion modelVersion() {
            return new ModelVersion("test-model", "prompt-1");
        }

        @Bean
        AnalysisDispatcher dispatcher(AnalysisProcessor processor) {
            return processor::process;
        }

        @Bean
        GrammarSuggestion grammarSuggestion() {
            return text -> List.of(new ProposedSuggestion(IssueType.GRAMMAR, Severity.ERROR, "was", "were",
                    "A plural subject takes 'were'.", List.of(new GrammarReference("Grammar Book", "excerpt", "An Author", "https://book", "CC BY", "https://licence"))));
        }
    }
}

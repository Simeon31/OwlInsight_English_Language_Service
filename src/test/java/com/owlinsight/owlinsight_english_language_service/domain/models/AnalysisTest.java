package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnalysisTest {
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String TEXT = "She go to school. She go home.";

    private static ProposedSuggestion proposal(String original, String suggested) {
        return new ProposedSuggestion(IssueType.GRAMMAR, Severity.ERROR, original, suggested, null, List.of());
    }

    @Test
    void locatesRepeatedSpansAtDistinctOffsets() {
        Analysis analysis = Analysis.submit("user-1", TEXT, NOW);

        List<Suggestion> located = analysis.locate(List.of(proposal("go", "goes"), proposal("go", "goes")), NOW);

        assertThat(located).extracting(Suggestion::getStartOffset).containsExactly(4, 22);
        assertThat(located).allSatisfy(s -> assertThat(s.getAnalysisId()).isEqualTo(analysis.getAnalysisId()));
    }

    @Test
    void dropsUnusableAndOverlappingProposals() {
        Analysis analysis = Analysis.submit("user-1", TEXT, NOW);

        List<Suggestion> located = analysis.locate(List.of(
                proposal("She go to", "She goes to"),
                proposal("go to school", "goes to school"),
                proposal("not in the text", "x"),
                proposal("home", "home"),
                proposal(null, "x")), NOW);

        assertThat(located).singleElement().extracting(Suggestion::getOriginalText).isEqualTo("She go to");
    }

    @Test
    void requiresUserAndText() {
        assertThatThrownBy(() -> Analysis.submit(" ", TEXT, NOW)).isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> Analysis.submit("user-1", "", NOW)).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void aFailedAnalysisCanBeRequeuedAndCompleted() {
        Analysis analysis = Analysis.submit("user-1", TEXT, NOW);
        analysis.start();
        analysis.fail("Model down", NOW);
        assertThat(analysis.getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(analysis.getFailureReason()).isEqualTo("Model down");

        analysis.requeue();
        assertThat(analysis.getStatus()).isEqualTo(AnalysisStatus.QUEUED);
        assertThat(analysis.getFailureReason()).isNull();
        assertThat(analysis.getCompletedAt()).isNull();

        analysis.start();
        analysis.complete(NOW);
        assertThat(analysis.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThatThrownBy(analysis::requeue).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> analysis.fail("late", NOW)).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void isOwnedOnlyByItsUser() {
        Analysis analysis = Analysis.submit("user-1", TEXT, NOW);

        assertThat(analysis.isOwnedBy("user-1")).isTrue();
        assertThat(analysis.isOwnedBy("user-2")).isFalse();
    }

    @Test
    void resultAppliesAcceptedSuggestionsAndRejectsForeignOnes() {
        Analysis analysis = Analysis.submit("user-1", TEXT, NOW);
        List<Suggestion> located = analysis.locate(List.of(proposal("go", "goes"), proposal("go", "goes")), NOW);
        located.get(1).decide(UserAction.ACCEPTED, NOW);

        assertThat(new AnalysisResult(analysis, located).correctedText()).isEqualTo("She go to school. She goes home.");

        Analysis other = Analysis.submit("user-1", TEXT, NOW);
        assertThatThrownBy(() -> new AnalysisResult(other, located)).isInstanceOf(DomainValidationException.class);
    }
}

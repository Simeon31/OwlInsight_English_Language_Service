package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SuggestionTest {
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final UUID ANALYSIS_ID = UUID.randomUUID();

    private static Suggestion pending() {
        return Suggestion.propose(ANALYSIS_ID, new ProposedSuggestion(IssueType.GRAMMAR, Severity.ERROR,
                "go", "goes", "Third person singular takes -es.", null), 4, NOW);
    }

    @Test
    void proposedSuggestionStartsPendingWithSpanOfOriginalText() {
        Suggestion suggestion = pending();

        assertThat(suggestion.getUserAction()).isEqualTo(UserAction.PENDING);
        assertThat(suggestion.getDecidedAt()).isNull();
        assertThat(suggestion.getEndOffset()).isEqualTo(6);
        assertThat(suggestion.getReferences()).isEmpty();
    }

    @Test
    void decidingSetsTimestampAndUndoingClearsIt() {
        Suggestion suggestion = pending();
        Instant later = NOW.plusSeconds(60);

        suggestion.decide(UserAction.ACCEPTED, later);
        assertThat(suggestion.isAccepted()).isTrue();
        assertThat(suggestion.getDecidedAt()).isEqualTo(later);

        suggestion.decide(UserAction.PENDING, later);
        assertThat(suggestion.getUserAction()).isEqualTo(UserAction.PENDING);
        assertThat(suggestion.getDecidedAt()).isNull();
    }

    @Test
    void decisionIsRequired() {
        assertThatThrownBy(() -> pending().decide(null, NOW)).isInstanceOf(DomainValidationException.class);
    }

    @Test
    void rejectsSuggestionThatChangesNothing() {
        assertThatThrownBy(() -> Suggestion.propose(ANALYSIS_ID, new ProposedSuggestion(IssueType.GRAMMAR,
                Severity.ERROR, "go", "go", null, null), 0, NOW))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void restoreRejectsInconsistentState() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> Suggestion.restore(id, ANALYSIS_ID, IssueType.GRAMMAR, Severity.ERROR,
                4, 9, "go", "goes", null, List.of(), UserAction.PENDING, NOW, null))
                .as("endOffset does not match the span").isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> Suggestion.restore(id, ANALYSIS_ID, IssueType.GRAMMAR, Severity.ERROR,
                4, 6, "go", "goes", null, List.of(), UserAction.ACCEPTED, NOW, null))
                .as("decided without a timestamp").isInstanceOf(DomainValidationException.class);
    }

    @Test
    void overlapsOnlySharedCharacters() {
        Suggestion suggestion = pending(); // [4, 6)

        assertThat(suggestion.overlaps(5, 8)).isTrue();
        assertThat(suggestion.overlaps(0, 4)).isFalse();
        assertThat(suggestion.overlaps(6, 9)).isFalse();
    }
}

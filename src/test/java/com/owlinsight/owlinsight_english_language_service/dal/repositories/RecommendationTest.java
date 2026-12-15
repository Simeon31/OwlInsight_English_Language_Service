package com.owlinsight.owlinsight_english_language_service.dal.repositories;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.GrammarReviewUnavailableException;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.ProposedSuggestion;
import com.owlinsight.owlinsight_english_language_service.infrastructure.llm.GrammarAssistant;
import com.owlinsight.owlinsight_english_language_service.infrastructure.llm.GrammarReviewResult;
import com.owlinsight.owlinsight_english_language_service.infrastructure.llm.GrammarReviewResult.Finding;
import com.owlinsight.owlinsight_english_language_service.infrastructure.llm.GrammarTopics;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.GrammarBookRetriever;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.GrammarBookRetriever.Excerpt;
import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.ReferenceBook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecommendationTest {
    private static final String TEXT = "Yesterday she go to the libary. The books was good.";
    private static final String PAST_SIMPLE = "go went gone ... irregular verbs table";
    private static final String AGREEMENT = "we/you/they were ... plural subjects take were";

    private static final ReferenceBook BOOK =
            new ReferenceBook("Grammar Book", "An Author", "https://book", "CC BY", "https://licence");

    private final GrammarAssistant assistant = mock(GrammarAssistant.class);
    private final GrammarBookRetriever retriever = mock(GrammarBookRetriever.class);
    private final Recommendation recommendation =
            new Recommendation(assistant, retriever, BOOK, 2, 10, 2);

    private static Finding finding(String original, String suggested, IssueType type, String topic) {
        return new Finding(type, Severity.ERROR, original, suggested, "because", topic);
    }

    @Test
    void feedsBookExcerptsForTopicsIntoTheReviewPrompt() {
        when(assistant.identifyTopics(TEXT)).thenReturn(new GrammarTopics(
                List.of("past simple irregular verbs", "subject-verb agreement", "past simple irregular verbs")));
        when(retriever.search(List.of("past simple irregular verbs", "subject-verb agreement"), 2))
                .thenReturn(List.of(List.of(new Excerpt(PAST_SIMPLE, 0.86)), List.of(new Excerpt(AGREEMENT, 0.82))));
        when(assistant.review(anyString(), eq(TEXT))).thenReturn(new GrammarReviewResult(List.of()));

        recommendation.provideGrammarSuggestions(TEXT);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(assistant).review(prompt.capture(), eq(TEXT));
        assertThat(prompt.getValue()).contains("[1] " + PAST_SIMPLE).contains("[2] " + AGREEMENT);
    }

    @Test
    void referencesComeFromEachFindingsTopicAndUncoveredTopicsStayEmpty() {
        when(assistant.identifyTopics(TEXT)).thenReturn(new GrammarTopics(List.of()));
        when(retriever.search(List.of(), 2)).thenReturn(List.of());
        when(assistant.review(anyString(), eq(TEXT))).thenReturn(new GrammarReviewResult(List.of(
                finding("go", "went", IssueType.GRAMMAR, "past simple of irregular verbs"),
                finding("libary", "library", IssueType.SPELLING, "spelling"),
                finding("was", "were", IssueType.GRAMMAR, "subject-verb agreement"))));
        when(retriever.search(List.of("past simple of irregular verbs", "spelling", "subject-verb agreement"), 2))
                .thenReturn(List.of(List.of(new Excerpt(PAST_SIMPLE, 0.86)), List.of(),
                        List.of(new Excerpt(AGREEMENT, 0.82))));

        List<ProposedSuggestion> result = recommendation.provideGrammarSuggestions(TEXT);

        assertThat(result.get(0).references()).extracting(GrammarReference::excerpt).containsExactly(PAST_SIMPLE);
        assertThat(result.get(1).references()).isEmpty();
        assertThat(result.get(2).references()).extracting(GrammarReference::excerpt).containsExactly(AGREEMENT);
        assertThat(result.get(0).references()).containsExactly(new GrammarReference(
                "Grammar Book", PAST_SIMPLE, "An Author", "https://book", "CC BY", "https://licence"));
    }

    @Test
    void mergesDuplicateExcerptsKeepingTheBestScore() {
        List<String> merged = Recommendation.bestDistinct(List.of(
                List.of(new Excerpt("a", 0.82), new Excerpt("b", 0.85)),
                List.of(new Excerpt("a", 0.90))), 10);

        assertThat(merged).containsExactly("a", "b");
    }

    @Test
    void modelFailureIsReportedAsUnavailable() {
        when(assistant.identifyTopics(TEXT)).thenThrow(new RuntimeException("connection refused"));

        assertThatThrownBy(() -> recommendation.provideGrammarSuggestions(TEXT))
                .isInstanceOf(GrammarReviewUnavailableException.class);
    }
}

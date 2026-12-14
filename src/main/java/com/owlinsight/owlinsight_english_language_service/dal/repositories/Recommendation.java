package com.owlinsight.owlinsight_english_language_service.dal.repositories;

import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarSuggestion;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * RAG-backed {@link GrammarSuggestion}. Per request:
 * <ol>
 *   <li>the model names the grammar topics the text needs checking against;</li>
 *   <li>the grammar book is searched for each topic (rule names match the book far better than the raw text);</li>
 *   <li>the model reviews the text with those book excerpts in its prompt, naming each finding's rule;</li>
 *   <li>each finding's rule is looked up in the book and the best passages become its references.
 *       Rules the book does not cover (e.g. spelling) stay without references rather than getting
 *       unrelated ones, because only passages above the relevance threshold are used.</li>
 * </ol>
 */
@Component
public class Recommendation implements GrammarSuggestion {
    private static final Logger log = LoggerFactory.getLogger(Recommendation.class);
    private static final int MAX_TOPICS = 6;

    private final GrammarAssistant assistant;
    private final GrammarBookRetriever retriever;
    private final String referenceSource;
    private final int excerptsPerTopic;
    private final int maxPromptExcerpts;
    private final int referencesPerSuggestion;

    public Recommendation(GrammarAssistant assistant,
                          GrammarBookRetriever retriever,
                          @Value("${rag.reference-source:Cambridge Grammar}") String referenceSource,
                          @Value("${rag.retrieval.excerpts-per-topic:2}") int excerptsPerTopic,
                          @Value("${rag.retrieval.max-prompt-excerpts:10}") int maxPromptExcerpts,
                          @Value("${rag.retrieval.references-per-suggestion:2}") int referencesPerSuggestion) {
        this.assistant = assistant;
        this.retriever = retriever;
        this.referenceSource = referenceSource;
        this.excerptsPerTopic = excerptsPerTopic;
        this.maxPromptExcerpts = maxPromptExcerpts;
        this.referencesPerSuggestion = referencesPerSuggestion;
    }

    @Override
    public List<ProposedSuggestion> provideGrammarSuggestions(String text) {
        GrammarTopics topics = callModel(() -> assistant.identifyTopics(text));
        List<String> queries = topics == null || topics.topics() == null ? List.of()
                : topics.topics().stream().filter(Objects::nonNull).map(String::strip)
                .filter(topic -> !topic.isEmpty()).distinct().limit(MAX_TOPICS).toList();
        List<String> excerpts = bestDistinct(searchBook(queries, excerptsPerTopic), maxPromptExcerpts);
        log.info("Grammar topics {} -> {} book excerpts", queries, excerpts.size());

        GrammarReviewResult result = callModel(() -> assistant.review(formatExcerpts(excerpts), text));
        if (result == null || result.findings() == null) {
            return List.of();
        }
        List<Finding> findings = result.findings().stream().filter(Objects::nonNull).toList();

        // References come from searching the book for each finding's own grammar topic. Excerpt numbers
        // cited by the model were tried first, but the local model often cited the wrong excerpt.
        List<List<String>> references = new ArrayList<>(findings.stream().map(f -> List.<String>of()).toList());
        List<Integer> withTopic = IntStream.range(0, findings.size())
                .filter(i -> hasText(findings.get(i).grammarTopic()))
                .boxed().toList();
        List<List<Excerpt>> matches = searchBook(
                withTopic.stream().map(i -> findings.get(i).grammarTopic().strip()).toList(), referencesPerSuggestion);
        for (int k = 0; k < withTopic.size(); k++) {
            references.set(withTopic.get(k), matches.get(k).stream().map(Excerpt::text).toList());
        }

        return IntStream.range(0, findings.size())
                .mapToObj(i -> toProposal(findings.get(i), references.get(i)))
                .toList();
    }

    private List<List<Excerpt>> searchBook(List<String> queries, int maxResults) {
        try {
            return retriever.search(queries, maxResults);
        } catch (RuntimeException exception) {
            throw new GrammarReviewUnavailableException("The grammar knowledge base could not be queried", exception);
        }
    }

    private static <T> T callModel(Supplier<T> call) {
        try {
            return call.get();
        } catch (RuntimeException exception) {
            throw new GrammarReviewUnavailableException("The language model could not review the text", exception);
        }
    }

    /** Merges the per-topic results, keeping each excerpt once with its best score, best first. */
    static List<String> bestDistinct(List<List<Excerpt>> perQuery, int limit) {
        Map<String, Double> best = new LinkedHashMap<>();
        perQuery.stream().flatMap(List::stream)
                .forEach(excerpt -> best.merge(excerpt.text(), excerpt.score(), Math::max));
        return best.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    private static String formatExcerpts(List<String> excerpts) {
        if (excerpts.isEmpty()) {
            return "(no relevant excerpts were found in the grammar book; rely on standard English grammar)";
        }
        return String.join("\n\n", IntStream.range(0, excerpts.size())
                .mapToObj(i -> "[" + (i + 1) + "] " + excerpts.get(i))
                .toList());
    }

    private ProposedSuggestion toProposal(Finding finding, List<String> excerpts) {
        return new ProposedSuggestion(
                finding.issueType() == null ? IssueType.GRAMMAR : finding.issueType(),
                finding.severity() == null ? Severity.RECOMMENDATION : finding.severity(),
                finding.originalText(),
                finding.suggestedText(),
                finding.explanation(),
                excerpts.stream().map(excerpt -> new GrammarReference(referenceSource, excerpt)).toList());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

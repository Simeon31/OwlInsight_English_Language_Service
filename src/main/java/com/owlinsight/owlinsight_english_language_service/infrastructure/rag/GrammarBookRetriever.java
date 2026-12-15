package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Searches the ingested grammar book. All queries of one call are embedded in a single batch request.
 *
 * <p>A book contains many very short segments ("For example:", table cells) that score highly
 * against almost any query, so segments shorter than {@code rag.retrieval.min-excerpt-length} are skipped.
 * The default {@code min-score} of 0.79 is calibrated on College ESL Writers; see application.yml.
 */
@Component
public class GrammarBookRetriever {
    private static final int CANDIDATES_PER_RESULT = 5; // fetch extra so short segments can be filtered out

    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> store;
    private final String source;
    private final double minScore;
    private final int minExcerptLength;

    public GrammarBookRetriever(EmbeddingModel embeddingModel,
                                EmbeddingStore<TextSegment> store,
                                ReferenceBook book,
                                @Value("${rag.retrieval.min-score:0.79}") double minScore,
                                @Value("${rag.retrieval.min-excerpt-length:120}") int minExcerptLength) {
        this.embeddingModel = embeddingModel;
        this.store = store;
        this.source = book.source();
        this.minScore = minScore;
        this.minExcerptLength = minExcerptLength;
    }

    /** For each query, up to {@code maxResults} relevant book excerpts, best first. */
    public List<List<Excerpt>> search(List<String> queries, int maxResults) {
        if (queries.isEmpty()) {
            return List.of();
        }
        List<Embedding> embeddings = embeddingModel.embedAll(queries.stream().map(TextSegment::from).toList()).content();
        return embeddings.stream()
                .map(embedding -> store.search(EmbeddingSearchRequest.builder()
                                .queryEmbedding(embedding)
                                .maxResults(maxResults * CANDIDATES_PER_RESULT)
                                .minScore(minScore)
                                .build())
                        .matches().stream()
                        // After a change of book the store holds the old one until it is ingested again;
                        // its text must not be shown under the new book's name.
                        .filter(match -> source.equals(match.embedded().metadata().getString("source")))
                        .map(match -> new Excerpt(match.embedded().text().strip(), match.score()))
                        .filter(excerpt -> excerpt.text().length() >= minExcerptLength)
                        .limit(maxResults)
                        .toList())
                .toList();
    }

    public record Excerpt(String text, double score) {
    }
}

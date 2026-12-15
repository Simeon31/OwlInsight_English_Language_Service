package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GrammarBookRetrieverTest {

    @Test
    void neverReturnsTextOfAnotherBook() {
        Embedding embedding = Embedding.from(new float[]{1, 0});
        InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
        store.add(embedding, TextSegment.from("old text", Metadata.from("source", "Old Book")));
        store.add(embedding, TextSegment.from("new text", Metadata.from("source", "New Book")));
        EmbeddingModel model = mock(EmbeddingModel.class);
        when(model.embedAll(anyList())).thenReturn(Response.from(List.of(embedding)));

        var result = new GrammarBookRetriever(model, store, new ReferenceBook("New Book", "", "", "", ""), 0.5, 1)
                .search(List.of("articles"), 2);

        assertThat(result.getFirst()).extracting(GrammarBookRetriever.Excerpt::text).containsExactly("new text");
    }
}

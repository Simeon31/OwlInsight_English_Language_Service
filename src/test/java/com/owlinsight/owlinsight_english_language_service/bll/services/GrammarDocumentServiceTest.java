package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarDocumentStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.DocumentType;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarDocument;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrammarDocumentServiceTest {
    private final GrammarDocumentService service = new GrammarDocumentService(new InMemoryStore());

    @Test
    void findsSavedDocument() {
        GrammarDocument saved = service.save(
                GrammarDocument.create("Author", "Title", "Content", "British English", DocumentType.BOOK));

        assertThat(service.findById(saved.getId().toString())).isSameAs(saved);
    }

    @Test
    void unknownDocumentIsNotFound() {
        assertThatThrownBy(() -> service.findById("missing"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("missing");
    }

    static class InMemoryStore implements GrammarDocumentStore {
        private final Map<String, GrammarDocument> byId = new LinkedHashMap<>();

        @Override
        public GrammarDocument save(GrammarDocument document) {
            byId.put(document.getId().toString(), document);
            return document;
        }

        @Override
        public Optional<GrammarDocument> findById(String id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<GrammarDocument> findAll() {
            return List.copyOf(byId.values());
        }
    }
}

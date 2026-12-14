package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.bll.services.GrammarDocumentService;
import com.owlinsight.owlinsight_english_language_service.dal.documents.GrammarDocumentMongoRepository;
import com.owlinsight.owlinsight_english_language_service.domain.enums.DocumentType;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataMongoTest
@Import({TestcontainersConfiguration.class,
        com.owlinsight.owlinsight_english_language_service.dal.repositories.GrammarDocumentMongoStore.class,
        com.owlinsight.owlinsight_english_language_service.bll.services.GrammarDocumentService.class})
class GrammarDocumentIntegrationTests {
    @Autowired
    private GrammarDocumentService service;

    @Autowired
    private GrammarDocumentMongoRepository documents;

    @BeforeEach
    void cleanDatabase() {
        documents.deleteAll();
    }

    @Test
    void retrievesStoredDocument() {
        GrammarDocument saved = service.save(GrammarDocument.create(
                "Jane Austen", "Grammar example", "This is a document.",
                "British English", DocumentType.ARTICLE));

        GrammarDocument retrieved = service.findById(saved.getId().toString());

        assertThat(retrieved.getId()).isEqualTo(saved.getId());
        assertThat(retrieved.getTitle()).isEqualTo("Grammar example");
        assertThat(retrieved.getContent()).isEqualTo("This is a document.");
    }

    @Test
    void retrievesAllStoredDocuments() {
        service.save(GrammarDocument.create(
                "Author", "Grammar example", "Content",
                "American English", DocumentType.BOOK));

        assertThat(service.findAll())
                .singleElement()
                .extracting(GrammarDocument::getTitle)
                .isEqualTo("Grammar example");
    }

    @Test
    void unknownDocumentIsNotFound() {
        assertThatThrownBy(() -> service.findById("00000000-0000-0000-0000-000000000000"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

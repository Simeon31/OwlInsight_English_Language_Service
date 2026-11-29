package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.bll.services.GrammarDocumentService;
import com.owlinsight.owlinsight_english_language_service.dal.documents.GrammarDocumentMongoRepository;
import com.owlinsight.owlinsight_english_language_service.domain.enums.DocumentType;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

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
        GrammarDocument saved = service.save(new GrammarDocument(
                null, "Jane Austen", "Grammar example", "This is a document.",
                "British English", DocumentType.ARTICLE, null));

        GrammarDocument retrieved = service.findById(saved.getId().toString());

        assertThat(retrieved.getId()).isEqualTo(saved.getId());
        assertThat(retrieved.getTitle()).isEqualTo("Grammar example");
        assertThat(retrieved.getContent()).isEqualTo("This is a document.");
    }

    @Test
    void retrievesAllStoredDocuments() {
        service.save(new GrammarDocument(
                UUID.randomUUID(), "Author", "Grammar example", "Content",
                "American English", DocumentType.BOOK, null));

        assertThat(service.findAll())
                .singleElement()
                .extracting(GrammarDocument::getTitle)
                .isEqualTo("Grammar example");
    }
}

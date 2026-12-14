package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.DocumentType;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrammarDocumentTest {

    @Test
    void createAssignsAnId() {
        GrammarDocument document = GrammarDocument.create("Author", "Title", "Content", "British English", DocumentType.BOOK);

        assertThat(document.getId()).isNotNull();
    }

    @Test
    void createRequiresTitleAndContent() {
        assertThatThrownBy(() -> GrammarDocument.create("Author", " ", "Content", null, DocumentType.BOOK))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> GrammarDocument.create("Author", "Title", null, null, DocumentType.BOOK))
                .isInstanceOf(DomainValidationException.class);
    }
}

package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.DocumentType;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireNonNull;
import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireText;

/**
 * A grammar reference document. It always has an id; new documents must have a title and content.
 */
@Getter
public class GrammarDocument {
    private final UUID id;
    private final String authors;
    private final String title;
    private final String content;
    private final String standardForm; // E.g. British, American English
    private final DocumentType documentType;
    private final Instant analyzedAt;

    private GrammarDocument(UUID id, String authors, String title, String content,
                            String standardForm, DocumentType documentType, Instant analyzedAt) {
        this.id = requireNonNull(id, "id");
        this.authors = authors;
        this.title = title;
        this.content = content;
        this.standardForm = standardForm;
        this.documentType = documentType;
        this.analyzedAt = analyzedAt;
    }

    /** A new document with a generated id. */
    public static GrammarDocument create(String authors, String title, String content,
                                         String standardForm, DocumentType documentType) {
        return new GrammarDocument(UUID.randomUUID(), authors, requireText(title, "title"),
                requireText(content, "content"), standardForm, documentType, null);
    }

    /**
     * Rebuilds a stored document. Title and content are not checked here, so documents
     * stored before those rules existed can still be loaded.
     */
    public static GrammarDocument restore(UUID id, String authors, String title, String content,
                                          String standardForm, DocumentType documentType, Instant analyzedAt) {
        return new GrammarDocument(id, authors, title, content, standardForm, documentType, analyzedAt);
    }
}

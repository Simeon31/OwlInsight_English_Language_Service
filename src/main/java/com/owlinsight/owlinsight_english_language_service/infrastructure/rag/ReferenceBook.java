package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The grammar book in use: its name and the credit shown with every excerpt. */
@Component
public record ReferenceBook(@Value("${rag.reference-source}") String source,
                            @Value("${rag.reference-authors:}") String authors,
                            @Value("${rag.reference-url:}") String url,
                            @Value("${rag.reference-license:}") String license,
                            @Value("${rag.reference-license-url:}") String licenseUrl) {

    public GrammarReference reference(String excerpt) {
        return new GrammarReference(source, excerpt, authors, url, license, licenseUrl);
    }
}

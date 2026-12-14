package com.owlinsight.owlinsight_english_language_service.bll.interfaces;

import java.io.IOException;

public interface KnowledgeBase {
    /**
     * Ingests the grammar reference into the vector store. Idempotent: if the same version of the
     * reference was already fully ingested, nothing is done.
     */
    IngestionReport ingestGrammarReference() throws IOException;

    record IngestionReport(boolean skipped, String sha256, int segments) {
    }
}

package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.dal.interfaces.GrammarDocumentStore;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarDocument;
import org.springframework.stereotype.Service;

import java.util.List;
@Service
public class GrammarDocumentService {
    private final GrammarDocumentStore documents;

    public GrammarDocumentService(GrammarDocumentStore documents) {
        this.documents = documents;
    }

    public GrammarDocument save(GrammarDocument document) {
        return documents.save(document);
    }

    public GrammarDocument findById(String id) {
        return documents.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grammar document not found: " + id));
    }

    public List<GrammarDocument> findAll() {
        return documents.findAll();
    }
}

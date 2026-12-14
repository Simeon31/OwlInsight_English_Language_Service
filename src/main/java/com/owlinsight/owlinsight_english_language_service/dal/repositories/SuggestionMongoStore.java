package com.owlinsight.owlinsight_english_language_service.dal.repositories;

import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventDocument;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionRepository;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.SuggestionStore;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SuggestionMongoStore implements SuggestionStore {
    private final SuggestionMongoRepository repository;
    private final AuditEventMongoRepository auditEvents;

    public SuggestionMongoStore(SuggestionMongoRepository repository, AuditEventMongoRepository auditEvents) {
        this.repository = repository;
        this.auditEvents = auditEvents;
    }

    @Override
    @Transactional
    public void saveDecision(Suggestion suggestion, AuditEvent event) {
        repository.save(SuggestionRepository.from(suggestion));
        auditEvents.insert(AuditEventDocument.from(event));
    }

    @Override
    public List<Suggestion> findByAnalysisId(UUID analysisId) {
        return repository.findByAnalysisIdOrderByStartOffsetAsc(analysisId.toString()).stream()
                .map(SuggestionRepository::toModel)
                .toList();
    }

    @Override
    public Optional<Suggestion> findByIdAndAnalysisId(UUID suggestionId, UUID analysisId) {
        return repository.findBySuggestionIdAndAnalysisId(suggestionId.toString(), analysisId.toString())
                .map(SuggestionRepository::toModel);
    }
}

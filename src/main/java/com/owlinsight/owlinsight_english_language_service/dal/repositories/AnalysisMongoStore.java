package com.owlinsight.owlinsight_english_language_service.dal.repositories;

import com.owlinsight.owlinsight_english_language_service.dal.documents.AnalysisMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AnalysisRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventDocument;
import com.owlinsight.owlinsight_english_language_service.dal.documents.AuditEventMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionRepository;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Repository
public class AnalysisMongoStore implements AnalysisStore {
    // The ID breaks ties between equal timestamps, so no analysis is repeated or skipped across pages.
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "analysisId");

    private final AnalysisMongoRepository repository;
    private final SuggestionMongoRepository suggestionRepository;
    private final AuditEventMongoRepository auditEvents;
    private final MongoTemplate mongo;

    public AnalysisMongoStore(AnalysisMongoRepository repository, SuggestionMongoRepository suggestionRepository,
                              AuditEventMongoRepository auditEvents, MongoTemplate mongo) {
        this.repository = repository;
        this.suggestionRepository = suggestionRepository;
        this.auditEvents = auditEvents;
        this.mongo = mongo;
    }

    @Override
    @Transactional
    public void add(Analysis analysis, AuditEvent event) {
        repository.insert(AnalysisRepository.from(analysis));
        auditEvents.insert(AuditEventDocument.from(event));
    }

    @Override
    public boolean updateStatus(Analysis analysis, AnalysisStatus expected) {
        return mongo.updateFirst(
                query(where("analysisId").is(analysis.getAnalysisId().toString()).and("status").is(expected)),
                new Update().set("status", analysis.getStatus())
                        .set("failureReason", analysis.getFailureReason())
                        .set("completedAt", analysis.getCompletedAt()),
                AnalysisRepository.class).getMatchedCount() == 1;
    }

    @Override
    @Transactional
    public boolean updateStatus(Analysis analysis, AnalysisStatus expected, List<Suggestion> suggestions,
                                AuditEvent event) {
        if (!updateStatus(analysis, expected)) {
            return false;
        }
        suggestionRepository.saveAll(suggestions.stream().map(SuggestionRepository::from).toList());
        auditEvents.insert(AuditEventDocument.from(event));
        return true;
    }

    @Override
    public Optional<Analysis> findById(UUID analysisId) {
        return repository.findById(analysisId.toString()).map(AnalysisRepository::toModel);
    }

    @Override
    public List<Analysis> findUnfinished() {
        return repository.findByStatusIn(List.of(AnalysisStatus.QUEUED, AnalysisStatus.PROCESSING)).stream()
                .map(AnalysisRepository::toModel)
                .toList();
    }

    @Override
    public Optional<Analysis> findByIdForUser(UUID analysisId, String userId) {
        return repository.findByAnalysisIdAndUserId(analysisId.toString(), userId)
                .map(AnalysisRepository::toModel);
    }

    @Override
    public AnalysisPage findPageForUser(String userId, int page, int size) {
        Page<Analysis> found = repository.findByUserId(userId, PageRequest.of(page, size, NEWEST_FIRST))
                .map(AnalysisRepository::toModel);
        return new AnalysisPage(found.getContent(), page, size, found.getTotalElements());
    }
}

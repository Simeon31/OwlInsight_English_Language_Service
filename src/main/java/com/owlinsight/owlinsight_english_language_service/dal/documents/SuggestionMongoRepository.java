package com.owlinsight.owlinsight_english_language_service.dal.documents;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SuggestionMongoRepository
        extends MongoRepository<SuggestionRepository, String> {
    List<SuggestionRepository> findByAnalysisIdOrderByStartOffsetAsc(String analysisId);

    Optional<SuggestionRepository> findBySuggestionIdAndAnalysisId(String suggestionId, String analysisId);
}

package com.owlinsight.owlinsight_english_language_service.dal.repositories;

import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionMongoRepository;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionRepository;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.SuggestionStore;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class SuggestionMongoStore implements SuggestionStore {
    private final SuggestionMongoRepository repository;

    public SuggestionMongoStore(SuggestionMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public Suggestion save(Suggestion suggestion) {
        return repository.save(SuggestionRepository.from(suggestion)).toModel();
    }

    @Override
    public Optional<Suggestion> findById(String id) {
        return repository.findById(id).map(SuggestionRepository::toModel);
    }

    @Override
    public List<Suggestion> findAll() {
        return repository.findAll().stream()
                .map(SuggestionRepository::toModel)
                .toList();
    }
}

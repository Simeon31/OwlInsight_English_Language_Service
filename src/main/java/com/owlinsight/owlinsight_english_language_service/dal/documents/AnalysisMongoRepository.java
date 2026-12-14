package com.owlinsight.owlinsight_english_language_service.dal.documents;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AnalysisMongoRepository extends MongoRepository<AnalysisRepository, String> {
    Optional<AnalysisRepository> findByAnalysisIdAndUserId(String analysisId, String userId);

    Page<AnalysisRepository> findByUserId(String userId, Pageable pageable);

    List<AnalysisRepository> findByStatusIn(Collection<AnalysisStatus> statuses);
}

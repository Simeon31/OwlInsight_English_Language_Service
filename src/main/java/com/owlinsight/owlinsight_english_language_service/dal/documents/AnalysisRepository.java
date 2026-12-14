package com.owlinsight.owlinsight_english_language_service.dal.documents;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.MongoId;

import java.time.Instant;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document("analysis")
@CompoundIndex(name = "user_analyses", def = "{'userId': 1, 'createdAt': -1, '_id': -1}")
public class AnalysisRepository {
    @MongoId
    private String analysisId;
    @Field
    private String userId;
    @Field
    private String originalText;
    @Field
    private Instant createdAt;
    @Field
    @Indexed
    private AnalysisStatus status; // missing on analyses stored before they ran in the background
    @Field
    private String failureReason;
    @Field
    private Instant completedAt;

    public static AnalysisRepository from(Analysis model) {
        return new AnalysisRepository(model.getAnalysisId().toString(), model.getUserId(),
                model.getOriginalText(), model.getCreatedAt(), model.getStatus(),
                model.getFailureReason(), model.getCompletedAt());
    }

    public Analysis toModel() {
        // Analyses without a status were only ever stored once their review was done
        boolean legacy = status == null;
        return Analysis.restore(UUID.fromString(analysisId), userId, originalText,
                legacy ? AnalysisStatus.COMPLETED : status, failureReason, createdAt,
                legacy ? createdAt : completedAt);
    }
}

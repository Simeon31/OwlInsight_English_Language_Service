package com.owlinsight.owlinsight_english_language_service.dal.documents;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.MongoId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document("suggestion")
public class SuggestionRepository {
    @MongoId
    private String suggestionId;
    @Field
    @Indexed
    private String analysisId;
    @Field
    private IssueType issueType;
    @Field
    private Severity severity;
    @Field
    private int startOffset;
    @Field
    private int endOffset;
    @Field
    private String originalText;
    @Field
    private String suggestedText;
    @Field
    private String explanation;
    @Field
    private List<GrammarReference> references;
    @Field
    private UserAction userAction; // PENDING until the user accepts or rejects the suggestion
    @Field
    private Instant createdAt;
    @Field
    private Instant decidedAt;

    public static SuggestionRepository from(Suggestion model) {
        return new SuggestionRepository(
                model.getSuggestionId().toString(), model.getAnalysisId().toString(),
                model.getIssueType(), model.getSeverity(), model.getStartOffset(), model.getEndOffset(),
                model.getOriginalText(), model.getSuggestedText(), model.getExplanation(),
                model.getReferences(), model.getUserAction(), model.getCreatedAt(), model.getDecidedAt());
    }

    public Suggestion toModel() {
        return Suggestion.restore(
                UUID.fromString(suggestionId), UUID.fromString(analysisId),
                issueType, severity, startOffset, endOffset,
                originalText, suggestedText, explanation,
                references, userAction, createdAt, decidedAt);
    }
}

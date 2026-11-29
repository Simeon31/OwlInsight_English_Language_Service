package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.bll.services.SuggestionService;
import com.owlinsight.owlinsight_english_language_service.dal.documents.SuggestionMongoRepository;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataMongoTest
@Import({TestcontainersConfiguration.class,
        com.owlinsight.owlinsight_english_language_service.dal.repositories.SuggestionMongoStore.class,
        com.owlinsight.owlinsight_english_language_service.bll.services.SuggestionService.class})
class SuggestionIntegrationTests {
    @Autowired
    private SuggestionService service;

    @Autowired
    private SuggestionMongoRepository suggestions;

    @BeforeEach
    void cleanDatabase() {
        suggestions.deleteAll();
    }

    @Test
    void receivesAndRetrievesSuggestion() {
        Suggestion saved = service.save(new Suggestion(
                null, IssueType.GRAMMAR, Severity.ERROR, 3, 7, "are",
                "The subject requires a plural verb.", "Accept", null));

        assertThat(service.findAll())
                .singleElement()
                .satisfies(retrieved -> {
                    assertThat(retrieved.getSuggestionId()).isEqualTo(saved.getSuggestionId());
                    assertThat(retrieved.getIssueType()).isEqualTo(IssueType.GRAMMAR);
                    assertThat(retrieved.getSuggestedText()).isEqualTo("are");
                    assertThat(retrieved.getCreatedAt()).isNotNull();
                });
    }
}

package com.owlinsight.owlinsight_english_language_service.pl.controllers;

import com.owlinsight.owlinsight_english_language_service.bll.services.SuggestionService;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.InvalidStateTransitionException;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.ResourceNotFoundException;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisPage;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;
import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import com.owlinsight.owlinsight_english_language_service.domain.models.Suggestion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SuggestionController.class)
class SuggestionControllerTest {
    private static final UUID ANALYSIS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SUGGESTION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String TEXT = "She go to school.";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuggestionService service;

    private static AnalysisResult result(UserAction action) {
        Instant now = Instant.parse("2026-11-29T10:00:00Z");
        Suggestion suggestion = Suggestion.restore(SUGGESTION_ID, ANALYSIS_ID, IssueType.GRAMMAR, Severity.ERROR,
                4, 6, "go", "goes", "Third person singular takes -es.",
                List.of(new GrammarReference("Grammar Book", "excerpt", "An Author", "https://book", "CC BY", "https://licence")), action, now,
                action == UserAction.PENDING ? null : now);
        return new AnalysisResult(analysis(AnalysisStatus.COMPLETED, null), List.of(suggestion));
    }

    private static Analysis analysis(AnalysisStatus status, String failureReason) {
        Instant now = Instant.parse("2026-11-29T10:00:00Z");
        return Analysis.restore(ANALYSIS_ID, "user-1", TEXT, status, failureReason, now,
                status.isFinished() ? now : null);
    }

    @Test
    void submitReturnsAcceptedAndWhereToPoll() throws Exception {
        when(service.submit("user-1", TEXT))
                .thenReturn(new AnalysisResult(analysis(AnalysisStatus.QUEUED, null), List.of()));

        mvc.perform(post("/api/analyses").header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + TEXT + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/api/analyses/" + ANALYSIS_ID))
                .andExpect(jsonPath("$.analysisId").value(ANALYSIS_ID.toString()))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.suggestions").isEmpty());
    }

    @Test
    void completedAnalysisHasSuggestions() throws Exception {
        when(service.findAnalysis("user-1", ANALYSIS_ID)).thenReturn(result(UserAction.PENDING));

        mvc.perform(get("/api/analyses/{a}", ANALYSIS_ID).header("X-User-Id", "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").value("2026-11-29T10:00:00Z"))
                .andExpect(jsonPath("$.correctedText").value(TEXT))
                .andExpect(jsonPath("$.suggestions[0].suggestionId").value(SUGGESTION_ID.toString()))
                .andExpect(jsonPath("$.suggestions[0].userAction").value("PENDING"))
                .andExpect(jsonPath("$.suggestions[0].references[0].source").value("Grammar Book"));
    }

    @Test
    void listsPastAnalysesWithDefaultPaging() throws Exception {
        when(service.findAnalyses("user-1", 0, 20))
                .thenReturn(new AnalysisPage(List.of(result(UserAction.PENDING).analysis()), 0, 20, 1));

        mvc.perform(get("/api/analyses").header("X-User-Id", "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].analysisId").value(ANALYSIS_ID.toString()))
                .andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[0].originalText").value(TEXT))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-11-29T10:00:00Z"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void invalidPagingIsBadRequest() throws Exception {
        mvc.perform(get("/api/analyses").header("X-User-Id", "user-1").param("page", "-1").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.page").exists())
                .andExpect(jsonPath("$.errors.size").exists());
        verifyNoInteractions(service);
    }

    @Test
    void listingWithoutUserHeaderIsBadRequest() throws Exception {
        mvc.perform(get("/api/analyses")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void acceptingReturnsCorrectedText() throws Exception {
        when(service.decide("user-1", ANALYSIS_ID, SUGGESTION_ID, UserAction.ACCEPTED))
                .thenReturn(result(UserAction.ACCEPTED));

        mvc.perform(patch("/api/analyses/{a}/suggestions/{s}", ANALYSIS_ID, SUGGESTION_ID)
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userAction\":\"ACCEPTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctedText").value("She goes to school."))
                .andExpect(jsonPath("$.suggestions[0].userAction").value("ACCEPTED"));
    }

    @Test
    void missingUserHeaderIsBadRequest() throws Exception {
        mvc.perform(post("/api/analyses").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Hi\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void blankTextIsBadRequest() throws Exception {
        mvc.perform(post("/api/analyses").header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").value("text must not be blank"));
        verifyNoInteractions(service);
    }

    @Test
    void blankUserHeaderIsBadRequest() throws Exception {
        mvc.perform(get("/api/analyses/{a}", ANALYSIS_ID).header("X-User-Id", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['X-User-Id']").exists());
        verifyNoInteractions(service);
    }

    @Test
    void unknownUserActionIsBadRequest() throws Exception {
        mvc.perform(patch("/api/analyses/{a}/suggestions/{s}", ANALYSIS_ID, SUGGESTION_ID)
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userAction\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonExplainsWhy() throws Exception {
        mvc.perform(post("/api/analyses").header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"First line.\nSecond line.\"}")) // raw newline inside a JSON string
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request body"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("escaped")));
        verifyNoInteractions(service);
    }

    @Test
    void invalidAnalysisIdIsBadRequest() throws Exception {
        mvc.perform(get("/api/analyses/not-a-uuid").header("X-User-Id", "user-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void notFoundIsProblemDetail() throws Exception {
        when(service.findAnalysis(anyString(), eq(ANALYSIS_ID)))
                .thenThrow(new ResourceNotFoundException("Analysis not found: " + ANALYSIS_ID));

        mvc.perform(get("/api/analyses/{a}", ANALYSIS_ID).header("X-User-Id", "user-1"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void failedAnalysisSaysWhy() throws Exception {
        when(service.findAnalysis("user-1", ANALYSIS_ID))
                .thenReturn(new AnalysisResult(analysis(AnalysisStatus.FAILED, "Model down"), List.of()));

        mvc.perform(get("/api/analyses/{a}", ANALYSIS_ID).header("X-User-Id", "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Model down"));
    }

    @Test
    void rerunReturnsAcceptedAndWhereToPoll() throws Exception {
        when(service.rerun("user-1", ANALYSIS_ID))
                .thenReturn(new AnalysisResult(analysis(AnalysisStatus.QUEUED, null), List.of()));

        mvc.perform(post("/api/analyses/{a}/rerun", ANALYSIS_ID).header("X-User-Id", "user-1"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/api/analyses/" + ANALYSIS_ID))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void rerunningAnAnalysisThatDidNotFailIsConflict() throws Exception {
        when(service.rerun("user-1", ANALYSIS_ID)).thenThrow(new InvalidStateTransitionException("Cannot re-run"));

        mvc.perform(post("/api/analyses/{a}/rerun", ANALYSIS_ID).header("X-User-Id", "user-1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cannot re-run"));
    }
}

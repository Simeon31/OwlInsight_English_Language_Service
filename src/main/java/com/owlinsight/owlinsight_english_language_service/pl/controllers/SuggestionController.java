package com.owlinsight.owlinsight_english_language_service.pl.controllers;

import com.owlinsight.owlinsight_english_language_service.bll.services.SuggestionService;
import com.owlinsight.owlinsight_english_language_service.domain.models.AnalysisResult;
import com.owlinsight.owlinsight_english_language_service.pl.dtos.AnalysisListResponse;
import com.owlinsight.owlinsight_english_language_service.pl.dtos.RecommendationRequest;
import com.owlinsight.owlinsight_english_language_service.pl.dtos.RecommendationResponse;
import com.owlinsight.owlinsight_english_language_service.pl.dtos.SuggestionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

/**
 * Grammar recommendations for English text. The caller (API gateway) authenticates the end user
 * and forwards their identity in the X-User-Id header; analyses are only visible to that user.
 *
 * <p>Flow: POST the text (202, status QUEUED) -> poll GET until COMPLETED or FAILED -> PATCH each suggestion
 * to ACCEPTED or REJECTED (correctedText follows) -> on FAILED, POST .../rerun.
 */
@RestController
@RequestMapping("/api/analyses")
@Tag(name = "Recommendations", description = "Analyse English text and accept or reject the suggestions")
public class SuggestionController {
    public static final String USER_ID_HEADER = "X-User-Id";
    private static final int MAX_PAGE_SIZE = 100;

    private final SuggestionService service;

    public SuggestionController(SuggestionService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Submit a text for analysis",
            description = "Stores the text and reviews it against the grammar book in the background. Returns 202 with "
                    + "status QUEUED; poll the Location URL until the status is COMPLETED or FAILED.")
    public ResponseEntity<RecommendationResponse> submit(
            @Parameter(description = "End user ID forwarded by the gateway")
            @RequestHeader(USER_ID_HEADER) @NotBlank @Size(max = 128) String userId,
            @Valid @RequestBody RecommendationRequest request) {
        return accepted(service.submit(userId, request.text()));
    }

    @PostMapping("/{analysisId}/rerun")
    @Operation(summary = "Re-run a failed analysis",
            description = "Only for FAILED analyses. Returns 202 with status QUEUED.")
    public ResponseEntity<RecommendationResponse> rerun(
            @RequestHeader(USER_ID_HEADER) @NotBlank @Size(max = 128) String userId,
            @PathVariable UUID analysisId) {
        return accepted(service.rerun(userId, analysisId));
    }

    @GetMapping
    @Operation(summary = "List the user's past analyses",
            description = "Newest first and without suggestions; get a single analysis to see those.")
    public AnalysisListResponse findAnalyses(
            @RequestHeader(USER_ID_HEADER) @NotBlank @Size(max = 128) String userId,
            @Parameter(description = "Zero-based page number")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return AnalysisListResponse.from(service.findAnalyses(userId, page, size));
    }

    @GetMapping("/{analysisId}")
    @Operation(summary = "Get an analysis with its suggestions and the corrected text")
    public RecommendationResponse findAnalysis(
            @RequestHeader(USER_ID_HEADER) @NotBlank @Size(max = 128) String userId,
            @PathVariable UUID analysisId) {
        return RecommendationResponse.from(service.findAnalysis(userId, analysisId));
    }

    @PatchMapping("/{analysisId}/suggestions/{suggestionId}")
    @Operation(summary = "Accept or reject a suggestion",
            description = "Returns the whole analysis so the client gets the updated correctedText.")
    public RecommendationResponse decide(
            @RequestHeader(USER_ID_HEADER) @NotBlank @Size(max = 128) String userId,
            @PathVariable UUID analysisId,
            @PathVariable UUID suggestionId,
            @Valid @RequestBody SuggestionRequest request) {
        return RecommendationResponse.from(
                service.decide(userId, analysisId, suggestionId, request.userAction()));
    }

    private static ResponseEntity<RecommendationResponse> accepted(AnalysisResult result) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/analyses/{analysisId}").buildAndExpand(result.analysis().getAnalysisId()).toUri();
        return ResponseEntity.accepted().location(location).body(RecommendationResponse.from(result));
    }
}

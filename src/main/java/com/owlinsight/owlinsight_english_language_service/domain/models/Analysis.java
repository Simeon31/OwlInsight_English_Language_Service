package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.exceptions.InvalidStateTransitionException;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.require;
import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireNonNull;
import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireText;

/**
 * A text submitted by a user for review. Its suggestions reference it by {@code analysisId}.
 * The text never changes; only the status of its review does:
 * <pre>
 *   submit -> QUEUED --start--> PROCESSING --complete--> COMPLETED
 *                ^                  |
 *                +----requeue---- FAILED <--fail-- (also from QUEUED)
 * </pre>
 */
@Getter
public class Analysis {
    private static final Logger log = LoggerFactory.getLogger(Analysis.class);

    private final UUID analysisId;
    private final String userId;
    private final String originalText;
    private final Instant createdAt;
    private AnalysisStatus status;
    private String failureReason; // only when FAILED
    private Instant completedAt;  // when it was COMPLETED or FAILED

    private Analysis(UUID analysisId, String userId, String originalText, AnalysisStatus status,
                     String failureReason, Instant createdAt, Instant completedAt) {
        this.analysisId = requireNonNull(analysisId, "analysisId");
        this.userId = requireText(userId, "userId");
        this.originalText = requireText(originalText, "originalText");
        this.createdAt = requireNonNull(createdAt, "createdAt");
        this.status = requireNonNull(status, "status");
        this.failureReason = failureReason;
        this.completedAt = completedAt;
    }

    /** A new, QUEUED analysis of {@code text} for the given user. */
    public static Analysis submit(String userId, String text, Instant now) {
        return new Analysis(UUID.randomUUID(), userId, text, AnalysisStatus.QUEUED, null, now, null);
    }

    /** Rebuilds a stored analysis. */
    public static Analysis restore(UUID analysisId, String userId, String originalText, AnalysisStatus status,
                                   String failureReason, Instant createdAt, Instant completedAt) {
        return new Analysis(analysisId, userId, originalText, status, failureReason, createdAt, completedAt);
    }

    /** Picks the analysis up for processing. */
    public void start() {
        requireStatus(AnalysisStatus.QUEUED, "start");
        status = AnalysisStatus.PROCESSING;
    }

    public void complete(Instant now) {
        requireStatus(AnalysisStatus.PROCESSING, "complete");
        status = AnalysisStatus.COMPLETED;
        completedAt = requireNonNull(now, "now");
    }

    /** Marks the analysis as failed, with a reason the user can read. The user can re-run it. */
    public void fail(String reason, Instant now) {
        require(!status.isFinished(), "Only a queued or running analysis can fail");
        failureReason = requireText(reason, "reason");
        status = AnalysisStatus.FAILED;
        completedAt = requireNonNull(now, "now");
    }

    /** Queues a failed analysis again (re-run). */
    public void requeue() {
        requireStatus(AnalysisStatus.FAILED, "re-run");
        status = AnalysisStatus.QUEUED;
        failureReason = null;
        completedAt = null;
    }

    private void requireStatus(AnalysisStatus expected, String operation) {
        if (status != expected) {
            throw new InvalidStateTransitionException(
                    "Cannot " + operation + " an analysis that is " + status + " (it must be " + expected + ")");
        }
    }

    public boolean isOwnedBy(String user) {
        return userId.equals(user);
    }

    /**
     * Turns proposals into PENDING suggestions with offsets into this analysis' text, ordered by position.
     * The model only returns the span to replace, because LLMs count characters unreliably. Proposals whose
     * span is not in the text, that change nothing, or that overlap an earlier suggestion are dropped,
     * so accepted fixes can always be applied together.
     */
    public List<Suggestion> locate(List<ProposedSuggestion> proposals, Instant now) {
        List<Suggestion> located = new ArrayList<>();
        for (ProposedSuggestion proposal : proposals) {
            if (!proposal.changesText()) {
                log.debug("Dropping proposal without a usable change: {}", proposal);
                continue;
            }
            int start = findFreeOccurrence(proposal.originalText(), located);
            if (start < 0) {
                log.debug("Dropping proposal whose span is not in the text or overlaps another: {}", proposal);
                continue;
            }
            located.add(Suggestion.propose(analysisId, proposal, start, now));
        }
        located.sort(Suggestion.BY_POSITION);
        return List.copyOf(located);
    }

    private int findFreeOccurrence(String span, List<Suggestion> taken) {
        int index = originalText.indexOf(span);
        while (index >= 0) {
            int start = index;
            int end = index + span.length();
            if (taken.stream().noneMatch(s -> s.overlaps(start, end))) {
                return index;
            }
            index = originalText.indexOf(span, index + 1);
        }
        return -1;
    }
}

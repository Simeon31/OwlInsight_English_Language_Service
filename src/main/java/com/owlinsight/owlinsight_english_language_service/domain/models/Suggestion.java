package com.owlinsight.owlinsight_english_language_service.domain.models;

import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import com.owlinsight.owlinsight_english_language_service.domain.enums.UserAction;
import lombok.Getter;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.require;
import static com.owlinsight.owlinsight_english_language_service.domain.exceptions.DomainValidationException.requireNonNull;

/**
 * A correction for one span of an {@link Analysis}' text that the user can accept or reject.
 * <p>
 * Invariants: the span {@code [startOffset, endOffset)} has the length of {@code originalText},
 * the suggestion changes that text, and {@code decidedAt} is set exactly when the user has decided.
 * Only the decision can change after creation.
 */
@Getter
public class Suggestion {
    /** Orders suggestions by their position in the text. */
    public static final Comparator<Suggestion> BY_POSITION = Comparator.comparingInt(Suggestion::getStartOffset);

    private final UUID suggestionId;
    private final UUID analysisId;
    private final IssueType issueType;
    private final Severity severity;
    private final int startOffset; // inclusive, index into Analysis.originalText
    private final int endOffset;   // exclusive
    private final String originalText;
    private final String suggestedText;
    private final String explanation;
    private final List<GrammarReference> references;
    private final Instant createdAt;
    private UserAction userAction;
    private Instant decidedAt;

    private Suggestion(UUID suggestionId, UUID analysisId, IssueType issueType, Severity severity,
                       int startOffset, String originalText, String suggestedText, String explanation,
                       List<GrammarReference> references, UserAction userAction,
                       Instant createdAt, Instant decidedAt) {
        this.suggestionId = requireNonNull(suggestionId, "suggestionId");
        this.analysisId = requireNonNull(analysisId, "analysisId");
        this.issueType = requireNonNull(issueType, "issueType");
        this.severity = requireNonNull(severity, "severity");
        this.originalText = requireNonNull(originalText, "originalText");
        this.suggestedText = requireNonNull(suggestedText, "suggestedText");
        require(!originalText.isEmpty(), "originalText must not be empty");
        require(!suggestedText.equals(originalText), "A suggestion must change the text");
        require(startOffset >= 0, "startOffset must not be negative");
        this.startOffset = startOffset;
        this.endOffset = startOffset + originalText.length();
        this.explanation = explanation;
        this.references = references == null ? List.of() : List.copyOf(references);
        this.createdAt = requireNonNull(createdAt, "createdAt");
        this.userAction = requireNonNull(userAction, "userAction");
        require((userAction == UserAction.PENDING) == (decidedAt == null),
                "decidedAt must be set exactly when the suggestion is decided");
        this.decidedAt = decidedAt;
    }

    /** A new, PENDING suggestion for the proposal's span, found at {@code startOffset} in the analysed text. */
    public static Suggestion propose(UUID analysisId, ProposedSuggestion proposal, int startOffset, Instant now) {
        return new Suggestion(UUID.randomUUID(), analysisId, proposal.issueType(), proposal.severity(),
                startOffset, proposal.originalText(), proposal.suggestedText(), proposal.explanation(),
                proposal.references(), UserAction.PENDING, now, null);
    }

    /** Rebuilds a stored suggestion. {@code endOffset} must match the stored span. */
    public static Suggestion restore(UUID suggestionId, UUID analysisId, IssueType issueType, Severity severity,
                                     int startOffset, int endOffset, String originalText, String suggestedText,
                                     String explanation, List<GrammarReference> references, UserAction userAction,
                                     Instant createdAt, Instant decidedAt) {
        Suggestion suggestion = new Suggestion(suggestionId, analysisId, issueType, severity, startOffset,
                originalText, suggestedText, explanation, references, userAction, createdAt, decidedAt);
        require(suggestion.endOffset == endOffset, "endOffset does not match originalText");
        return suggestion;
    }

    /**
     * Records the user's decision. Decisions can be changed; PENDING undoes a previous decision.
     */
    public void decide(UserAction action, Instant now) {
        requireNonNull(action, "userAction");
        this.userAction = action;
        this.decidedAt = action == UserAction.PENDING ? null : requireNonNull(now, "now");
    }

    public boolean isAccepted() {
        return userAction == UserAction.ACCEPTED;
    }

    /** True if this suggestion's span shares a character with {@code [start, end)}. */
    public boolean overlaps(int start, int end) {
        return start < endOffset && startOffset < end;
    }

    /** Replaces this suggestion's span in {@code text} with the suggested text. */
    void applyTo(StringBuilder text) {
        text.replace(startOffset, endOffset, suggestedText);
    }
}

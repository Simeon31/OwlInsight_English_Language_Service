package com.owlinsight.owlinsight_english_language_service.infrastructure.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.owlinsight.owlinsight_english_language_service.domain.enums.IssueType;
import com.owlinsight.owlinsight_english_language_service.domain.enums.Severity;
import dev.langchain4j.model.output.structured.Description;

import java.util.List;

/**
 * Structured output of the language model. LangChain4j turns this record into a JSON schema
 * that Ollama enforces, so the model's answer can always be parsed.
 */
// @JsonProperty(required = true) is what LangChain4j reads to list a field under "required" in the schema;
// without it the model may legally omit fields (it did: explanation, severity and issueType came back missing).
public record GrammarReviewResult(
        @JsonProperty(required = true)
        @Description("Every issue found in the text, in order of appearance. Empty if the text is correct.")
        List<Finding> findings) {

    public record Finding(
            @JsonProperty(required = true)
            @Description("SPELLING, PUNCTUATION, GRAMMAR (word form, tense, agreement, plurals), "
                    + "SEMANTICS (wrong word choice) or SYNTAX (word order, sentence structure)")
            IssueType issueType,
            @JsonProperty(required = true)
            @Description("ERROR for a definite mistake, RECOMMENDATION for an optional improvement")
            Severity severity,
            @JsonProperty(required = true)
            @Description("The exact, shortest span copied character-for-character from the text that must be replaced")
            String originalText,
            @JsonProperty(required = true)
            @Description("The replacement for originalText")
            String suggestedText,
            @JsonProperty(required = true)
            @Description("One or two sentences, addressed to the writer, explaining why")
            String explanation,
            @JsonProperty(required = true)
            @Description("The grammar rule in textbook terms, e.g. 'past simple of irregular verbs', "
                    + "'subject-verb agreement', 'plural nouns after numbers'")
            String grammarTopic) {
    }
}

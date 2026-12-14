package com.owlinsight.owlinsight_english_language_service.infrastructure.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.langchain4j.model.output.structured.Description;

import java.util.List;

/**
 * Grammar topics a text should be checked against, used as search queries into the grammar book.
 */
public record GrammarTopics(
        @JsonProperty(required = true)
        @Description("At most 6 grammar topics in textbook terms, e.g. 'present perfect with since and for'")
        List<String> topics) {
}

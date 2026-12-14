package com.owlinsight.owlinsight_english_language_service.infrastructure.llm;

import dev.langchain4j.service.SystemMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PromptFingerprintTest {
    interface Original {
        @SystemMessage("Review the text.")
        String ask(String text);
    }

    interface Edited {
        @SystemMessage("Review the text briefly.")
        String ask(String text);
    }

    @Test
    void changesOnlyWhenAPromptChanges() {
        assertThat(PromptFingerprint.of(Original.class)).hasSize(12).isEqualTo(PromptFingerprint.of(Original.class))
                .isNotEqualTo(PromptFingerprint.of(Edited.class));
    }
}

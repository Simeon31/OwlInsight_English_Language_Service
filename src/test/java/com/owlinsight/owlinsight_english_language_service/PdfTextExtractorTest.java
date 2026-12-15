package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PdfTextExtractorTest {

    @Test
    void readsTheGrammarBookWithoutOcrAndMarksItsHeadings() throws Exception {
        String text = new PdfTextExtractor("tesseract-must-not-be-needed").extractText(
                Path.of("src/main/resources/docs/College_ESL_Writers.pdf"));

        assertThat(text.lines())
                .contains("# Definite and Indefinite Articles", "# Starting a Sentence with a Prepositional Phrase")
                .anyMatch(line -> line.startsWith("The word the is a definite article."));
    }
}

package com.owlinsight.owlinsight_english_language_service;

import com.owlinsight.owlinsight_english_language_service.infrastructure.rag.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PdfTextExtractorTest {

    @Test
    void extractsTextFromScannedGrammarPdf() throws Exception {
        String text = new PdfTextExtractor("tesseract").extractText(
                Path.of("src/main/resources/docs/Cambridge_Grammar.pdf"));

        assertThat(text).isNotBlank();
    }
}

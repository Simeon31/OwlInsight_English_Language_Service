package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class PdfTextExtractor {
    private final String tesseractCommand;

    public PdfTextExtractor(@Value("${ocr.tesseract-command:tesseract}") String tesseractCommand) {
        this.tesseractCommand = tesseractCommand;
    }

    public String extractText(Path pdfPath) throws IOException {
        try (InputStream input = Files.newInputStream(pdfPath)) {
            return extractText(input, pdfPath.toString());
        }
    }

    public String extractText(InputStream input, String sourceName) throws IOException {
        try (input; PDDocument pdf = PDDocument.load(input)) {
            return extractPages(pdf, sourceName);
        }
    }

    private String extractPages(PDDocument pdf, String sourceName) throws IOException {
        PDFTextStripper textStripper = new HeadingAwareTextStripper();
        PDFRenderer renderer = new PDFRenderer(pdf);
        StringBuilder text = new StringBuilder();
        for (int page = 0; page < pdf.getNumberOfPages(); page++) {
            textStripper.setStartPage(page + 1);
            textStripper.setEndPage(page + 1);
            String pageText = textStripper.getText(pdf).trim();
            if (pageText.isEmpty()) {
                BufferedImage image = renderer.renderImageWithDPI(page, 300);
                pageText = recognizeText(image, page + 1, sourceName);
            }
            text.append(pageText).append(System.lineSeparator());
        }

        String extractedText = text.toString().trim();
        if (extractedText.isEmpty()) {
            throw new IOException("No text could be extracted from PDF: " + sourceName);
        }
        return extractedText;
    }

    private String recognizeText(BufferedImage image, int pageNumber, String sourceName) throws IOException {
        Path imagePath = Files.createTempFile("owlinsight-page-", ".png");
        Path errorPath = Files.createTempFile("owlinsight-tesseract-", ".log");
        try {
            if (!ImageIO.write(image, "png", imagePath.toFile())) {
                throw new IOException("Could not encode page " + pageNumber + " of " + sourceName + " as PNG");
            }

            Process process;
            try {
                process = new ProcessBuilder(tesseractCommand, imagePath.toString(), "stdout", "-l", "eng")
                        .redirectError(errorPath.toFile())
                        .start();
            } catch (IOException exception) {
                throw new IOException(
                        "Could not start Tesseract OCR. Install Tesseract and add it to PATH, "
                                + "or set TESSERACT_COMMAND to its executable path.",
                        exception);
            }
            byte[] output = process.getInputStream().readAllBytes();
            int exitCode;
            try {
                exitCode = process.waitFor();
            } catch (InterruptedException exception) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
                throw new IOException("OCR interrupted for page " + pageNumber + " of " + sourceName, exception);
            }
            if (exitCode != 0) {
                String error = Files.readString(errorPath, StandardCharsets.UTF_8).trim();
                throw new IOException("OCR failed for page " + pageNumber + " of " + sourceName + ": " + error);
            }
            return new String(output, StandardCharsets.UTF_8).trim();
        } finally {
            Files.deleteIfExists(imagePath);
            Files.deleteIfExists(errorPath);
        }
    }
}

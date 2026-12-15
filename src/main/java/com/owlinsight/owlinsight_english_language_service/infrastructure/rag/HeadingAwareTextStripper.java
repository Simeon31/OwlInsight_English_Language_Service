package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Extracts a page's text layer and starts every heading line with {@value #HEADING_MARK}, so that later steps can
 * tell a heading from a sentence. A heading is a line set entirely in bold type of at least body size that does not
 * end like a sentence.
 */
class HeadingAwareTextStripper extends PDFTextStripper {
    static final String HEADING_MARK = "# ";
    private static final float MIN_HEADING_SIZE = 12f;

    private final StringBuilder line = new StringBuilder();
    private boolean heading = true;

    HeadingAwareTextStripper() throws IOException {
        super();
    }

    @Override
    protected void writeString(String text, List<TextPosition> positions) {
        line.append(text);
        heading &= positions.stream()
                .filter(position -> position.getUnicode() != null && !position.getUnicode().isBlank())
                .allMatch(HeadingAwareTextStripper::isHeadingType);
    }

    @Override
    protected void writeWordSeparator() {
        line.append(getWordSeparator());
    }

    @Override
    protected void writeLineSeparator() throws IOException {
        flushLine();
        output.write(getLineSeparator());
    }

    @Override
    protected void writePageEnd() throws IOException {
        flushLine(); // the last line of a page has no separator
        super.writePageEnd();
    }

    private void flushLine() throws IOException {
        String text = line.toString().strip();
        boolean sentence = text.matches(".*[.?!,;]");
        if (!text.isEmpty()) {
            output.write((heading && !sentence ? HEADING_MARK : "") + text);
        }
        line.setLength(0);
        heading = true;
    }

    private static boolean isHeadingType(TextPosition position) {
        String font = position.getFont().getName();
        return Math.round(position.getFontSizeInPt()) >= MIN_HEADING_SIZE
                && font != null && font.toLowerCase(Locale.ROOT).contains("bold");
    }
}

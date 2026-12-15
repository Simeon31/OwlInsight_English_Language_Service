package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Keeps the explanations of the grammar book and drops what must not be found by a search:
 * <ul>
 *   <li>exercises, because they contain deliberately wrong sentences;</li>
 *   <li>the table of contents and the lists of learning objectives, which name every topic but explain none;</li>
 *   <li>the last part (sample essays, writing topics, grading rubrics) and page footers.</li>
 * </ul>
 * Written for "College ESL Writers". It relies on the headings marked by {@link HeadingAwareTextStripper}; the text
 * of a book without such headings, for example a scanned one, is hardly changed.
 */
final class GrammarBookCleaner {
    private static final Pattern CONTENTS_LINE = Pattern.compile(".*\\.{4,}\\s*\\d+\\s*");
    private static final Pattern FOOTER = Pattern.compile("Return to Table of Contents|\\d{1,3}");
    private static final Pattern BLANK_TO_FILL_IN = Pattern.compile(".*_{4,}.*");
    private static final Pattern EXERCISE = Pattern.compile(
            "(Exercises?( \\d+)?|.* Exercises|Writ(ing|ers) at Work|Writing Application|Advertisement|Collaboration)",
            Pattern.CASE_INSENSITIVE);
    /** The book does not set these in bold, so they carry no heading mark. */
    private static final Pattern CHAPTER = Pattern.compile("(CHAPTER \\d+|PART [IVX]+) ?:.*");
    private static final Pattern SECTION = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\s.*");
    private static final Pattern EXERCISE_SECTION =
            Pattern.compile(".*End-of-Chapter.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern SAMPLES_PART = Pattern.compile("PART III ?:.*");
    private static final Pattern OBJECTIVE = Pattern.compile("\\d+\\. .*");

    private enum Skipping { NOTHING, UNTIL_HEADING, UNTIL_SECTION, OBJECTIVES }

    private GrammarBookCleaner() {
    }

    static String clean(String bookText) {
        List<String> lines = afterContents(bookText.lines().map(String::strip).toList());
        List<String> kept = new ArrayList<>();
        Skipping skipping = Skipping.NOTHING;
        for (String line : lines) {
            boolean marked = line.startsWith(HeadingAwareTextStripper.HEADING_MARK);
            String text = marked ? line.substring(HeadingAwareTextStripper.HEADING_MARK.length()).strip() : line;
            boolean heading = marked || CHAPTER.matcher(text).matches();
            if (FOOTER.matcher(text).matches() || BLANK_TO_FILL_IN.matcher(text).matches()) {
                continue;
            }
            if (heading) {
                if (SAMPLES_PART.matcher(text).matches()) {
                    break;
                }
                skipping = afterHeading(text, skipping);
            } else if (skipping == Skipping.OBJECTIVES && !continuesObjectives(text)) {
                skipping = Skipping.NOTHING;
            }
            if (skipping == Skipping.NOTHING) {
                kept.add(text);
            }
        }
        return String.join("\n", kept).strip();
    }

    private static Skipping afterHeading(String heading, Skipping current) {
        if (CHAPTER.matcher(heading).matches()) {
            return Skipping.NOTHING;
        }
        if (SECTION.matcher(heading).matches()) {
            return EXERCISE_SECTION.matcher(heading).matches() ? Skipping.UNTIL_SECTION : Skipping.NOTHING;
        }
        if (current == Skipping.UNTIL_SECTION) {
            return current;
        }
        if (EXERCISE.matcher(heading).matches()) {
            return Skipping.UNTIL_HEADING;
        }
        return heading.startsWith("Learning Objective") ? Skipping.OBJECTIVES : Skipping.NOTHING;
    }

    /** Objectives are numbered; one that is too long for a line continues in lower case. */
    private static boolean continuesObjectives(String text) {
        return text.isEmpty() || OBJECTIVE.matcher(text).matches() || Character.isLowerCase(text.charAt(0));
    }

    private static List<String> afterContents(List<String> lines) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (CONTENTS_LINE.matcher(lines.get(i)).matches()) {
                return lines.subList(i + 1, lines.size());
            }
        }
        return lines;
    }
}

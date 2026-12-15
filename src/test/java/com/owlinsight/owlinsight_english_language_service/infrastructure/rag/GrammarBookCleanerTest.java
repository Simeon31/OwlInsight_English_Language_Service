package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrammarBookCleanerTest {

    @Test
    void keepsExplanationsAndDropsExercisesAndContents() {
        String cleaned = GrammarBookCleaner.clean("""
                7.4 Nouns and Articles ........ 189
                CHAPTER 7:
                # 7.4 Nouns and Articles
                # Learning Objectives
                1. Define and use count nouns.
                2. Recognize definite articles and
                use them.
                Nouns are words that name things.
                # Exercise 1
                I have two furnitures.
                Return to Table of Contents
                191
                # Definite Articles
                The word the is a definite article.
                # 7.5 Nouns: End-of-Chapter Exercises
                # Part one
                She have a informations.
                CHAPTER 8:
                # 8.1 Commas
                A comma separates items.
                PART III:
                A sample essay.""");

        assertThat(cleaned).isEqualTo("""
                CHAPTER 7:
                7.4 Nouns and Articles
                Nouns are words that name things.
                Definite Articles
                The word the is a definite article.
                CHAPTER 8:
                8.1 Commas
                A comma separates items.""");
    }
}

package com.owlinsight.owlinsight_english_language_service.infrastructure.rag;

import com.owlinsight.owlinsight_english_language_service.domain.models.GrammarReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceBookTest {

    @Test
    void theDefaultBookIsCreditedAsItsLicenceRequires() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withBean(ReferenceBook.class)
                .run(context -> assertThat(context.getBean(ReferenceBook.class).reference("An excerpt"))
                        .isEqualTo(new GrammarReference(
                                "College ESL Writers: Applied Grammar and Composing Strategies for Success",
                                "An excerpt", "Barbara Hall and Elizabeth Wallace",
                                "https://oer.galileo.usg.edu/english-textbooks/14",
                                "CC BY-NC-SA 4.0", "https://creativecommons.org/licenses/by-nc-sa/4.0/")));
    }
}

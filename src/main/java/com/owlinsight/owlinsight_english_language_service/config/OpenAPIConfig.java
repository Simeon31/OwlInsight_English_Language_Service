package com.owlinsight.owlinsight_english_language_service.config;

import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenAPIConfig {
    @Bean
    public OpenAPI englishServiceAPI() {
        return new OpenAPI().info(new Info().title("English Language Service API").
                description("OwlInsight English Language Service API documentation").
                version("1.0").license(new License().name("Apache 2.0"))).
                externalDocs(new ExternalDocumentation().description("For extensive overview of the service, " +
                        "please refer to: "). url("https://github.com/Simeon31/OwlInsight_English_Language_Service/tree/main"));
    }
}

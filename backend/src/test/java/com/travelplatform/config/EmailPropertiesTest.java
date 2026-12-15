package com.travelplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class EmailPropertiesTest {

    @Test
    void bindsSenderAndFrontendUrlFromApplicationYaml() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues(
                        "APP_MAIL_FROM=notifications@example.org",
                        "APP_FRONTEND_BASE_URL=https://travel.example.org")
                .run(context -> {
                    EmailProperties properties = context.getBean(EmailProperties.class);
                    assertThat(properties.getMail().getFrom()).isEqualTo("notifications@example.org");
                    assertThat(properties.getFrontendBaseUrl()).isEqualTo("https://travel.example.org");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(EmailProperties.class)
    static class TestConfig {
    }
}

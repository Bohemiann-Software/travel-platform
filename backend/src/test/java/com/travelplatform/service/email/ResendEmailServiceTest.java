package com.travelplatform.service.email;

import com.travelplatform.config.EmailConfig;
import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.repository.EmailNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class ResendEmailServiceTest {

    private static final String BASE = "https://api.resend.com";
    private static final EmailAddress RECIPIENT = new EmailAddress("ada@example.com");

    @Mock
    private EmailNotificationRepository notificationRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private JavaMailSender mailSender;

    private EmailProperties properties;
    private MockRestServiceServer server;
    private ResendEmailService service;

    @BeforeEach
    void setUp() {
        properties = new EmailProperties();
        properties.getMail().setFrom("onboarding@resend.dev");
        properties.getMail().setResendApiKey("re_test_123");
        properties.getMail().setResendBaseUrl(BASE);
        properties.setFrontendBaseUrl("https://travel.example/");

        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        service = new ResendEmailService(builder.build(), notificationRepository, transactionManager, properties);
    }

    @Test
    @DisplayName("sends password reset via Resend POST /emails and records SENT")
    void sendPasswordReset_succeedsAndRecordsSent() {
        server.expect(requestTo(BASE + "/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_123"))
                .andExpect(header(HttpHeaders.USER_AGENT, "travel-platform-backend/1.0"))
                .andExpect(jsonPath("$.from").value("onboarding@resend.dev"))
                .andExpect(jsonPath("$.to[0]").value("ada@example.com"))
                .andExpect(jsonPath("$.subject").value("Reset your Bohemian Software password"))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString(
                        "https://travel.example/reset-password?token=raw-Tok3n")))
                .andRespond(withSuccess("{\"id\":\"email_123\"}", MediaType.APPLICATION_JSON));

        service.sendPasswordReset(
                new PasswordResetEmailData(7L, RECIPIENT, "Ada", Instant.parse("2026-12-16T20:00:00Z")),
                "raw-Tok3n");

        server.verify();
        ArgumentCaptor<EmailNotification> captor = ArgumentCaptor.forClass(EmailNotification.class);
        verify(notificationRepository).save(captor.capture());
        EmailNotification saved = captor.getValue();
        assertThat(saved.getType()).isEqualTo(EmailType.PASSWORD_RESET);
        assertThat(saved.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(saved.getSentAt()).isNotNull();
        assertThat(saved.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("records FAILED and redacts raw reset token when Resend rejects request")
    void sendPasswordReset_failureRedactsTokenAndDoesNotThrow() {
        String rawToken = "secret-Reset+Token/1";
        server.expect(requestTo(BASE + "/emails"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"rejected token " + rawToken + "\"}"));

        assertThatCode(() -> service.sendPasswordReset(
                new PasswordResetEmailData(7L, RECIPIENT, "Ada", Instant.parse("2026-12-16T20:00:00Z")),
                rawToken))
                .doesNotThrowAnyException();

        server.verify();
        ArgumentCaptor<EmailNotification> captor = ArgumentCaptor.forClass(EmailNotification.class);
        verify(notificationRepository).save(captor.capture());
        EmailNotification saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(saved.getSentAt()).isNull();
        assertThat(saved.getErrorMessage()).doesNotContain(rawToken);
    }

    @Test
    @DisplayName("EmailConfig selects Resend when RESEND_API_KEY is present and SMTP when blank")
    void emailConfigSelectsTransport() {
        EmailConfig config = new EmailConfig();
        EmailProperties emptyKeyProps = new EmailProperties();
        emptyKeyProps.getMail().setFrom("no-reply@travelplatform.local");
        emptyKeyProps.getMail().setResendApiKey("   ");
        emptyKeyProps.setFrontendBaseUrl("http://localhost:5173");

        EmailService smtp = config.emailService(
                mailSender, notificationRepository, transactionManager, emptyKeyProps, RestClient.builder());
        assertThat(smtp).isInstanceOf(SmtpEmailService.class);

        EmailService resend = config.emailService(
                mailSender, notificationRepository, transactionManager, properties, RestClient.builder());
        assertThat(resend).isInstanceOf(ResendEmailService.class);
    }
}


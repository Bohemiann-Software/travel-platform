package com.travelplatform.service.email;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.EmailProperties;
import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.repository.EmailNotificationRepository;
import com.travelplatform.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Sends real emails to a Mailpit container and logs them in a real PostgreSQL database (FR-51 to FR-54:
 * "emails arrive in Mailpit in tests"). Needs Docker.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class EmailServiceIntegrationTest extends PostgresTestBase {

    private static final GenericContainer<?> MAILPIT =
            new GenericContainer<>("axllent/mailpit:v1.33").withExposedPorts(1025, 8025);

    static {
        MAILPIT.start();
    }

    @DynamicPropertySource
    static void mailProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
    }

    @Autowired
    private EmailService emailService;

    @Autowired
    private EmailNotificationRepository notificationRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EmailProperties properties;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private long userId;
    private EmailAddress email;

    @BeforeEach
    void setUp() throws Exception {
        http.send(HttpRequest.newBuilder(mailpit("/api/v1/messages")).DELETE().build(),
                HttpResponse.BodyHandlers.discarding());
        email = new EmailAddress("it-" + UUID.randomUUID() + "@example.com");
        userId = jdbc.queryForObject("INSERT INTO users (email, password_hash, first_name, last_name) "
                + "VALUES (?, 'x', 'Ada', 'Test') RETURNING id", Long.class, email.value());
    }

    private URI mailpit(String path) {
        return URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
    }

    private JsonNode mailpitMessages() throws Exception {
        String body = http.send(HttpRequest.newBuilder(mailpit("/api/v1/messages")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
        return json.readTree(body).path("messages");
    }

    @Test
    @DisplayName("a registration email arrives in Mailpit and is logged as SENT")
    void registrationArrives() throws Exception {
        emailService.sendRegistration(new RegistrationEmailData(userId, email, "Ada"));

        JsonNode messages = mailpitMessages();
        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).path("Subject").asText()).isEqualTo("Welcome to Bohemian Software");
        assertThat(messages.get(0).path("To").get(0).path("Address").asText()).isEqualTo(email.value());
        assertThat(messages.get(0).path("From").path("Address").asText()).isEqualTo(properties.getMail().getFrom());

        List<EmailNotification> rows = notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getType()).isEqualTo(EmailType.REGISTRATION);
        assertThat(rows.get(0).getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(rows.get(0).getSentAt()).isNotNull();
    }

    @Test
    @DisplayName("inside a transaction the email waits for the commit; after a rollback nothing is sent")
    void waitsForCommit() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            emailService.sendRegistration(new RegistrationEmailData(userId, email, "Ada"));
            try {
                assertThat(mailpitMessages()).as("nothing is sent before the commit").isEmpty();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(mailpitMessages()).hasSize(1);

        transaction.executeWithoutResult(status -> {
            emailService.sendRegistration(new RegistrationEmailData(userId, email, "Ada"));
            status.setRollbackOnly();
        });
        assertThat(mailpitMessages()).as("the rolled-back email is not sent").hasSize(1);
        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId)).hasSize(1);
    }

    @Test
    @DisplayName("when the mail server cannot be reached the caller gets no exception and the row is FAILED")
    void unreachableServer() throws IOException {
        JavaMailSenderImpl unreachable = new JavaMailSenderImpl();
        unreachable.setHost("localhost");
        try (ServerSocket socket = new ServerSocket(0)) {
            unreachable.setPort(socket.getLocalPort()); // closed again before the test sends
        }
        unreachable.getJavaMailProperties().put("mail.smtp.connectiontimeout", "2000");
        EmailService service = new SmtpEmailService(unreachable, notificationRepository, transactionManager, properties);

        assertThatCode(() -> service.sendRegistration(new RegistrationEmailData(userId, email, "Ada")))
                .doesNotThrowAnyException();

        List<EmailNotification> rows = notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(rows.get(0).getSentAt()).isNull();
        assertThat(rows.get(0).getErrorMessage()).startsWith("MailSendException");
    }
}

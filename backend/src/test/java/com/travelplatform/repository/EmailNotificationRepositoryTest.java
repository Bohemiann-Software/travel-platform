package com.travelplatform.repository;

import com.travelplatform.entity.EmailAddress;
import com.travelplatform.entity.EmailNotification;
import com.travelplatform.entity.EmailStatus;
import com.travelplatform.entity.EmailType;
import com.travelplatform.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class EmailNotificationRepositoryTest extends PostgresTestBase {

    @Autowired
    private EmailNotificationRepository emailNotificationRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;
    private long bookingId;

    @BeforeEach
    void createUserAndBooking() {
        userId = jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, first_name, last_name) "
                        + "VALUES ('repo-test@example.com', 'x', 'Ada', 'Test') RETURNING id",
                Long.class);
        bookingId = jdbc.queryForObject("""
                INSERT INTO bookings (booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at)
                VALUES ('BK-TEST-0001', ?, 'FLIGHT', 'CONFIRMED', 1,
                    DATE '2026-12-20', DATE '2026-12-22', 100.00, 'TRY', now())
                RETURNING id
                """, Long.class, userId);
    }

    @Test
    @DisplayName("email notifications are saved with their type and status as text and listed newest first")
    void savesEmailNotifications() {
        EmailAddress recipient = new EmailAddress("Ada+travel@example.com");
        Instant sentAt = Instant.parse("2026-11-20T10:00:00Z");
        emailNotificationRepository.saveAndFlush(EmailNotification.builder()
                .userId(userId).type(EmailType.REGISTRATION).recipientEmail(recipient)
                .status(EmailStatus.SENT).sentAt(sentAt).build());
        emailNotificationRepository.saveAndFlush(EmailNotification.builder()
                .userId(userId).bookingId(bookingId).type(EmailType.BOOKING_CONFIRMATION).recipientEmail(recipient)
                .status(EmailStatus.FAILED).errorMessage("Connection refused").build());
        entityManager.clear();

        List<EmailNotification> list = emailNotificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        assertThat(list).extracting(EmailNotification::getType)
                .containsExactly(EmailType.BOOKING_CONFIRMATION, EmailType.REGISTRATION);
        assertThat(list).extracting(EmailNotification::getRecipientEmail).containsExactly(recipient, recipient);
        assertThat(jdbc.queryForList("SELECT recipient FROM email_notifications WHERE user_id = ?", String.class, userId))
                .containsExactly(recipient.value(), recipient.value());
        assertThat(list.get(0).getBookingId()).isEqualTo(bookingId);
        assertThat(list.get(0).getErrorMessage()).isEqualTo("Connection refused");
        assertThat(list.get(1).getSentAt()).isEqualTo(sentAt);
        assertThat(list.get(1).getCreatedAt()).isNotNull();
        assertThat(jdbc.queryForList("SELECT status FROM email_notifications WHERE user_id = ? ORDER BY id",
                String.class, userId)).containsExactly("SENT", "FAILED");
    }
}

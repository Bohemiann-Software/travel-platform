package com.travelplatform.repository;

import com.travelplatform.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class EmailNotificationSchemaTest extends PostgresTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;
    private long bookingId;

    @BeforeEach
    void createUserAndBooking() {
        userId = jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, first_name, last_name) "
                        + "VALUES ('schema-test@example.com', 'x', 'Ada', 'Test') RETURNING id",
                Long.class);
        bookingId = jdbc.queryForObject("""
                INSERT INTO bookings (booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at)
                VALUES ('BK-SCHEMA-01', ?, 'FLIGHT', 'CONFIRMED', 1,
                    DATE '2026-12-20', DATE '2026-12-22', 100.00, 'TRY', now())
                RETURNING id
                """, Long.class, userId);
    }

    @Test
    void migrationsCreateEmailNotifications() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE script = ? AND success", Integer.class,
                "V202612101315__email_create_email_notifications.sql");
        assertThat(applied).isOne();

        Map<String, Object> id = jdbc.queryForMap("""
                SELECT data_type, is_identity, identity_generation FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'email_notifications' AND column_name = 'id'
                """);
        assertThat(id).containsEntry("data_type", "bigint")
                .containsEntry("is_identity", "YES")
                .containsEntry("identity_generation", "ALWAYS");
    }

    @Test
    void notificationInstantsUseTimeZones() {
        List<String> columns = jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'email_notifications'
                  AND data_type = 'timestamp with time zone'
                """, String.class);
        assertThat(columns).contains("created_at", "sent_at");
    }

    @Test
    void userIdAndBookingIdAreIndexed() {
        assertThat(isColumnIndexed("user_id")).isTrue();
        assertThat(isColumnIndexed("booking_id")).isTrue();
    }

    private boolean isColumnIndexed(String columnName) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_index i JOIN pg_attribute a
                      ON a.attrelid = i.indrelid AND a.attnum = i.indkey[0]
                    WHERE i.indrelid = 'email_notifications'::regclass AND a.attname = ?
                      AND i.indisvalid AND i.indpred IS NULL
                )
                """, Boolean.class, columnName));
    }

    @ParameterizedTest
    @ValueSource(strings = {"REGISTRATION", "PASSWORD_RESET", "BOOKING_CONFIRMATION",
            "PAYMENT_RECEIPT", "CANCELLATION", "REFUND"})
    @DisplayName("the six email types are accepted")
    void emailTypeAccepted(String type) {
        jdbc.update("INSERT INTO email_notifications (user_id, type, recipient, status, sent_at) "
                + "VALUES (?, ?, 'a@example.com', 'SENT', now())", userId, type);
    }

    @Test
    @DisplayName("an unknown email type is rejected")
    void emailTypeRejected() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO email_notifications (user_id, type, recipient, status) "
                + "VALUES (?, 'NEWSLETTER', 'a@example.com', 'SENT')", userId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"QUEUED", "SENT", "FAILED"})
    @DisplayName("the three email statuses are accepted")
    void emailStatusAccepted(String status) {
        jdbc.update("INSERT INTO email_notifications (user_id, type, recipient, status) "
                + "VALUES (?, 'REGISTRATION', 'a@example.com', ?)", userId, status);
    }

    @Test
    @DisplayName("an unknown email status is rejected")
    void emailStatusRejected() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO email_notifications (user_id, type, recipient, status) "
                + "VALUES (?, 'REGISTRATION', 'a@example.com', 'DELIVERED')", userId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("an email notification must belong to an existing user")
    void emailNeedsUser() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO email_notifications (user_id, type, recipient, status) "
                + "VALUES (-1, 'REGISTRATION', 'a@example.com', 'SENT')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("booking_id must reference an existing booking when present")
    void emailBookingMustExistIfSet() {
        jdbc.update("INSERT INTO email_notifications (user_id, booking_id, type, recipient, status, sent_at) "
                + "VALUES (?, ?, 'BOOKING_CONFIRMATION', 'a@example.com', 'SENT', now())", userId, bookingId);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO email_notifications (user_id, booking_id, type, recipient, status) "
                + "VALUES (?, -1, 'BOOKING_CONFIRMATION', 'a@example.com', 'SENT')", userId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}

package com.travelplatform.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the email notification Flyway migrations against H2 in PostgreSQL mode so the SQL syntax,
 * booking foreign key, and index creation are verified even when Docker is unavailable.
 */
class EmailNotificationMigrationTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigrations() throws IOException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO users (id) VALUES (1)");
        jdbc.execute("CREATE TABLE bookings (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO bookings (id) VALUES (10)");

        String createTableSql = new ClassPathResource("db/migration/V202612101315__email_create_email_notifications.sql")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("TIMESTAMPTZ", "TIMESTAMP WITH TIME ZONE");
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ByteArrayResource(createTableSql.getBytes(StandardCharsets.UTF_8)));
        populator.execute(dataSource);
    }

    @Test
    @DisplayName("accepts null or existing booking_id and rejects nonexistent booking_id")
    void bookingForeignKeyIsEnforced() {
        assertThatCode(() -> jdbc.update(
                "INSERT INTO email_notifications (user_id, booking_id, type, recipient, status) "
                        + "VALUES (1, NULL, 'REGISTRATION', 'a@example.com', 'SENT')"))
                .doesNotThrowAnyException();

        assertThatCode(() -> jdbc.update(
                "INSERT INTO email_notifications (user_id, booking_id, type, recipient, status) "
                        + "VALUES (1, 10, 'BOOKING_CONFIRMATION', 'a@example.com', 'SENT')"))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO email_notifications (user_id, booking_id, type, recipient, status) "
                        + "VALUES (1, 999, 'BOOKING_CONFIRMATION', 'a@example.com', 'SENT')"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("FK_EMAIL_NOTIFICATIONS_BOOKING");
    }

    @Test
    @DisplayName("creates index on booking_id")
    void bookingIdIndexExists() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES
                WHERE TABLE_NAME = 'EMAIL_NOTIFICATIONS'
                  AND INDEX_NAME = 'IDX_EMAIL_NOTIFICATIONS_BOOKING_ID'
                """, Integer.class);
        assertThat(count).isOne();
    }
}

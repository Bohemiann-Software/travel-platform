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
 * Runs the real payments migration file and tries to insert bad rows, like BookingMigrationTest.
 * The bookings table is created by running the real booking migration first (the payments table
 * has a foreign key to it). H2 stands in for PostgreSQL; the only difference needed is JSONB.
 */
class PaymentMigrationTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigrations() throws IOException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO users (id) VALUES (1)");

        run(dataSource, "db/migration/V202612020000__booking_create_bookings.sql");
        run(dataSource, "db/migration/V202612161000__payment_create_payments.sql");

        jdbc.update("""
                INSERT INTO bookings (id, booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at)
                VALUES (10, 'PRN-AAAAAA', 1, 'FLIGHT', 'PENDING_PAYMENT', 1,
                    CAST('2027-01-10' AS DATE), CAST('2027-01-12' AS DATE), 100.00, 'TRY', CURRENT_TIMESTAMP)
                """);
    }

    private void run(DriverManagerDataSource dataSource, String path) throws IOException {
        String sql = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8)
                .replace("JSONB", "JSON");
        new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
    }

    private void insert(long bookingId, String token, String gatewayPaymentId, String status, String amount) {
        jdbc.update("""
                        INSERT INTO payments (booking_id, gateway, gateway_payment_id, token, amount, currency, status)
                        VALUES (?, 'IYZICO', ?, ?, CAST(? AS NUMERIC(12, 2)), 'TRY', ?)
                        """,
                bookingId, gatewayPaymentId, token, amount, status);
    }

    private void assertRejected(String constraint, Runnable insert) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining(constraint.toUpperCase());
    }

    @Test
    @DisplayName("a PENDING row with only token, amount and currency is accepted")
    void pendingRow_isAccepted() {
        assertThatCode(() -> insert(10, "tok-1", null, "PENDING", "100.00")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("two payments can share a booking (a new attempt is a new row)")
    void severalPaymentsPerBooking_areAccepted() {
        insert(10, "tok-1", null, "FAILED", "100.00");

        assertThatCode(() -> insert(10, "tok-2", null, "PENDING", "100.00")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a duplicate token is rejected")
    void duplicateToken_isRejected() {
        insert(10, "tok-1", null, "PENDING", "100.00");

        assertRejected("uq_payments_token", () -> insert(10, "tok-1", null, "PENDING", "100.00"));
    }

    @Test
    @DisplayName("a duplicate gateway payment id is rejected")
    void duplicateGatewayPaymentId_isRejected() {
        insert(10, "tok-1", "pay-1", "SUCCEEDED", "100.00");

        assertRejected("uq_payments_gateway_payment_id", () -> insert(10, "tok-2", "pay-1", "SUCCEEDED", "100.00"));
    }

    @Test
    @DisplayName("a status outside the six values is rejected")
    void unknownStatus_isRejected() {
        assertRejected("ck_payments_status", () -> insert(10, "tok-1", null, "PAID", "100.00"));
    }

    @Test
    @DisplayName("an amount of zero or less is rejected")
    void nonPositiveAmount_isRejected() {
        assertRejected("ck_payments_amount", () -> insert(10, "tok-1", null, "PENDING", "0.00"));
        assertRejected("ck_payments_amount", () -> insert(10, "tok-2", null, "PENDING", "-5.00"));
    }

    @Test
    @DisplayName("a payment for an unknown booking is rejected")
    void unknownBooking_isRejected() {
        assertRejected("fk_payments_booking", () -> insert(999, "tok-1", null, "PENDING", "100.00"));
    }

    @Test
    @DisplayName("a booking that has payments cannot be deleted (ON DELETE RESTRICT)")
    void bookingWithPayments_cannotBeDeleted() {
        insert(10, "tok-1", null, "PENDING", "100.00");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM bookings WHERE id = 10"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("booking_id is indexed")
    void bookingId_isIndexed() {
        Integer found = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.indexes WHERE UPPER(index_name) = 'IDX_PAYMENTS_BOOKING_ID'",
                Integer.class);

        assertThat(found).isEqualTo(1);
    }
}

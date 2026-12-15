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
 * Runs the real reviews migration and tries to insert bad rows, because the other tests build their
 * tables from the entities (Flyway is off) and would never meet these constraints.
 * H2 stands in for PostgreSQL; the only difference needed is JSONB, which H2 calls JSON.
 */
class ReviewMigrationTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigrations() throws IOException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO users (id) VALUES (1)");
        jdbc.execute("INSERT INTO users (id) VALUES (2)");

        // the hotels migration has PostgreSQL-only syntax (ON CONFLICT), so only the key is needed here
        jdbc.execute("CREATE TABLE hotels (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO hotels (id) VALUES (10)");

        for (String file : new String[]{
                "V202612020000__booking_create_bookings.sql",
                "V202612101000__reviews_create_reviews.sql"}) {
            String sql = new ClassPathResource("db/migration/" + file)
                    .getContentAsString(StandardCharsets.UTF_8)
                    .replace("JSONB", "JSON");
            new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                    .execute(dataSource);
        }
        for (long id = 1; id <= 4; id++) {
            insertBooking(id);
        }
    }

    private void insertBooking(long id) {
        jdbc.update("""
                INSERT INTO bookings (id, booking_number, user_id, item_type, hotel_id, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at)
                VALUES (?, ?, 1, 'HOTEL', 10, 'COMPLETED', 1, CAST('2026-11-01' AS DATE),
                    CAST('2026-11-03' AS DATE), 100.00, 'EUR', CURRENT_TIMESTAMP)
                """, id, "BN-" + id);
    }

    private void insert(long userId, long bookingId, Long hotelId, Long packageId, int rating, String comment,
                        String status, Long deletedBy, boolean deletedAt) {
        jdbc.update("""
                        INSERT INTO reviews (user_id, booking_id, hotel_id, package_id, rating, comment, status,
                            deleted_by, deleted_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                userId, bookingId, hotelId, packageId, rating, comment, status, deletedBy,
                deletedAt ? new java.sql.Timestamp(System.currentTimeMillis()) : null);
    }

    private void insertPublished(long userId, long bookingId, Long hotelId, Long packageId, int rating) {
        insert(userId, bookingId, hotelId, packageId, rating, "Fine", "PUBLISHED", null, false);
    }

    private void assertRejected(String constraint, Runnable insert) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining(constraint.toUpperCase(java.util.Locale.ROOT));
    }

    @Test
    @DisplayName("a published hotel review and a published package review are accepted")
    void validRows_areAccepted() {
        assertThatCode(() -> {
            insertPublished(1, 1, 10L, null, 5);
            insertPublished(1, 2, null, 99L, 1);
        }).doesNotThrowAnyException();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reviews", Integer.class)).isEqualTo(2);
    }

    @Test
    @DisplayName("the rating must be between 1 and 5")
    void rating_outOfRange_isRejected() {
        assertRejected("ck_reviews_rating", () -> insertPublished(1, 1, 10L, null, 0));
        assertRejected("ck_reviews_rating", () -> insertPublished(1, 1, 10L, null, 6));
    }

    @Test
    @DisplayName("exactly one of hotel_id and package_id is set")
    void target_mustBeExactlyOne() {
        assertRejected("ck_reviews_target", () -> insertPublished(1, 1, null, null, 4));
        assertRejected("ck_reviews_target", () -> insertPublished(1, 1, 10L, 99L, 4));
    }

    @Test
    @DisplayName("status is PUBLISHED or DELETED, and a deleted review records who and when")
    void status_andDeletionFields() {
        // an unknown status is refused (ck_reviews_status; the deletion check rejects it as well)
        assertThatThrownBy(() -> insert(1, 1, 10L, null, 4, "Fine", "HIDDEN", null, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertRejected("ck_reviews_deleted",
                () -> insert(1, 1, 10L, null, 4, "Fine", "DELETED", null, false));
        assertRejected("ck_reviews_deleted",
                () -> insert(1, 1, 10L, null, 4, "Fine", "PUBLISHED", 2L, true));
        assertThatCode(() -> insert(1, 1, 10L, null, 4, "Fine", "DELETED", 2L, true)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the comment is not empty and at most 2000 characters")
    void comment_length() {
        assertRejected("ck_reviews_comment_length",
                () -> insert(1, 1, 10L, null, 4, "", "PUBLISHED", null, false));
        assertRejected("ck_reviews_comment_length",
                () -> insert(1, 1, 10L, null, 4, "x".repeat(2001), "PUBLISHED", null, false));
        assertThatCode(() -> insert(1, 1, 10L, null, 4, "x".repeat(2000), "PUBLISHED", null, false))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("one review per booking, one per user and hotel, one per user and package; a deleted one still blocks")
    void uniqueness() {
        insertPublished(1, 1, 10L, null, 4);

        assertRejected("uq_reviews_booking", () -> insertPublished(2, 1, 10L, null, 4));
        assertRejected("uq_reviews_user_hotel", () -> insertPublished(1, 2, 10L, null, 4));
        // another user may review the same hotel
        assertThatCode(() -> insertPublished(2, 3, 10L, null, 4)).doesNotThrowAnyException();

        insertPublished(1, 4, null, 99L, 4);
        insertBooking(5);
        assertRejected("uq_reviews_user_package", () -> insertPublished(1, 5, null, 99L, 4));
    }

    @Test
    @DisplayName("foreign keys protect the author, the booking and the hotel")
    void foreignKeys() {
        assertRejected("fk_reviews_user", () -> insertPublished(9, 1, 10L, null, 4));
        assertRejected("fk_reviews_booking", () -> insertPublished(1, 99, 10L, null, 4));
        assertRejected("fk_reviews_hotel", () -> insertPublished(1, 1, 55L, null, 4));
    }
}

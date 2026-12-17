package com.travelplatform.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
 * Runs the real booking migration file and tries to insert bad rows. The other tests build their
 * tables from the entities (Flyway is off), so without this the constraints would never be checked.
 * H2 stands in for PostgreSQL; the only difference needed is JSONB, which H2 calls JSON.
 */
class BookingMigrationTest {

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigration() throws IOException {
        dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO users (id) VALUES (1)");

        run("V202612020000__booking_create_bookings.sql");
    }

    private void run(String migration) throws IOException {
        String sql = new ClassPathResource("db/migration/" + migration)
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("JSONB", "JSON");
        new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
    }

    @Test
    @DisplayName("after the widening migration a 1000 character offer id fits in the column")
    void longOfferId_fitsAfterWideningMigration() throws IOException {
        run("V202612161001__booking_widen_external_offer_id.sql");
        insert("PENDING_PAYMENT", "FLIGHT", null, null, 1, "2027-01-10", "2027-01-12");

        assertThatCode(() -> jdbc.update("UPDATE bookings SET external_offer_id = ?", "G".repeat(1000)))
                .doesNotThrowAnyException();
    }

    private void insert(String status, String itemType, Long hotelId, Long packageId,
                        int travelerCount, String start, String end) {
        jdbc.update("""
                        INSERT INTO bookings (booking_number, user_id, item_type, hotel_id, package_id, status,
                            traveler_count, service_start_date, service_end_date, total_amount, currency, expires_at)
                        VALUES (?, 1, ?, ?, ?, ?, ?, CAST(? AS DATE), CAST(? AS DATE), 100.00, 'TRY', CURRENT_TIMESTAMP)
                        """,
                UUID.randomUUID().toString().substring(0, 8), itemType, hotelId, packageId, status,
                travelerCount, start, end);
    }

    private void assertRejected(String constraint, Runnable insert) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining(constraint.toUpperCase());
    }

    @ParameterizedTest(name = "{0} with hotel_id={1}, package_id={2}")
    @CsvSource(nullValues = "-", value = {
            "FLIGHT,  -, -",
            "HOTEL,   7, -",
            "HOTEL,   -, -", // allowed for now: the booking does not store the hotel yet
            "PACKAGE, -, 3"
    })
    @DisplayName("a row that the service can produce is accepted")
    void validRow_isAccepted(String itemType, Long hotelId, Long packageId) {
        assertThatCode(() -> insert("PENDING_PAYMENT", itemType, hotelId, packageId, 1, "2027-01-10", "2027-01-10"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0} with hotel_id={1}, package_id={2}")
    @CsvSource(nullValues = "-", value = {
            "FLIGHT,  7, -",
            "FLIGHT,  -, 3",
            "HOTEL,   7, 3",
            "PACKAGE, -, -",
            "PACKAGE, 7, 3"
    })
    @DisplayName("an item type with the wrong target columns is rejected")
    void wrongItemTarget_isRejected(String itemType, Long hotelId, Long packageId) {
        assertRejected("ck_bookings_item_target",
                () -> insert("PENDING_PAYMENT", itemType, hotelId, packageId, 1, "2027-01-10", "2027-01-12"));
    }

    @Test
    @DisplayName("an unknown status is rejected")
    void unknownStatus_isRejected() {
        assertRejected("ck_bookings_status",
                () -> insert("PAID", "FLIGHT", null, null, 1, "2027-01-10", "2027-01-12"));
    }

    @Test
    @DisplayName("an unknown item type is rejected")
    void unknownItemType_isRejected() {
        assertRejected("ck_bookings_item_type",
                () -> insert("PENDING_PAYMENT", "CRUISE", null, null, 1, "2027-01-10", "2027-01-12"));
    }

    @Test
    @DisplayName("zero travelers are rejected")
    void zeroTravelers_isRejected() {
        assertRejected("ck_bookings_traveler_count",
                () -> insert("PENDING_PAYMENT", "FLIGHT", null, null, 0, "2027-01-10", "2027-01-12"));
    }

    @Test
    @DisplayName("an end date before the start date is rejected")
    void endBeforeStart_isRejected() {
        assertRejected("ck_bookings_service_dates",
                () -> insert("PENDING_PAYMENT", "FLIGHT", null, null, 1, "2027-01-12", "2027-01-10"));
    }

    @ParameterizedTest
    @CsvSource({"idx_bookings_hotel_id", "idx_bookings_package_id"})
    @DisplayName("the foreign key columns are indexed")
    void foreignKeyColumns_areIndexed(String index) {
        Integer found = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.indexes WHERE UPPER(index_name) = ?",
                Integer.class, index.toUpperCase());

        assertThat(found).isEqualTo(1);
    }
}

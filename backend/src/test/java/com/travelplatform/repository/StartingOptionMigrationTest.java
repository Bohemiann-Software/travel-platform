package com.travelplatform.repository;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

class StartingOptionMigrationTest {

    @Test
    void migrationAddsOptionsWithoutChangingExistingBookings() throws Exception {
        try (var connection = DriverManager.getConnection(
                "jdbc:h2:mem:starting_options_migration;MODE=PostgreSQL", "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE packages (id BIGINT PRIMARY KEY)");
            statement.execute("CREATE TABLE bookings (id BIGINT PRIMARY KEY, package_id BIGINT, service_start_date DATE)");
            statement.execute("INSERT INTO packages VALUES (1)");
            statement.execute("INSERT INTO bookings VALUES (10, 1, DATE '2030-01-15')");
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V202612200700__package_starting_options.sql"));
            try (var rows = statement.executeQuery("SELECT starting_option_key FROM bookings WHERE id = 10")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isNull();
            }
            statement.execute("""
                    INSERT INTO package_starting_options
                    (package_id, option_key, departure_date, capacity, price_per_person, offer_source, offer_id,
                     origin, destination, departure_at)
                    VALUES (1, 'key', DATE '2030-01-15', 2, 900, 'duffel', 'offer', 'JFK', 'IST', '2030-01-15T08:00:00')
                    """);
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V202612231700__package_starting_return_flights.sql"));
            try (var rows = statement.executeQuery(
                    "SELECT offer_id, return_offer_id FROM package_starting_options WHERE option_key = 'key'")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("offer");
                assertThat(rows.getString(2)).isNull();
            }
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V202612231800__package_double_prices.sql"));
            try (var rows = statement.executeQuery(
                    "SELECT price_per_person, double_price_total FROM package_starting_options WHERE option_key = 'key'")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getBigDecimal(1)).isEqualByComparingTo("900");
                assertThat(rows.getBigDecimal(2)).isNull();
            }
        }
    }
}

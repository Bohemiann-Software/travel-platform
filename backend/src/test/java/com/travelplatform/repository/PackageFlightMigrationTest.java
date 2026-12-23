package com.travelplatform.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PackageFlightMigrationTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigration() throws IOException {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE packages (
                    id BIGINT PRIMARY KEY,
                    flight_origin VARCHAR(120),
                    flight_destination VARCHAR(120),
                    airline VARCHAR(120)
                )
                """);
        jdbc.execute("""
                CREATE TABLE package_hotels (
                    package_id BIGINT NOT NULL,
                    hotel_id BIGINT NOT NULL,
                    nights SMALLINT NOT NULL,
                    PRIMARY KEY (package_id, hotel_id)
                )
                """);
        jdbc.execute("""
                CREATE TABLE package_activities (
                    package_id BIGINT NOT NULL,
                    activity_id BIGINT NOT NULL,
                    day_number SMALLINT NOT NULL,
                    PRIMARY KEY (package_id, activity_id)
                )
                """);
        jdbc.update("INSERT INTO packages VALUES (1, ' IST ', ' FCO ', ' ITA Airways')");
        jdbc.update("INSERT INTO packages VALUES (2, '  ', NULL, '')");
        jdbc.update("INSERT INTO package_hotels VALUES (1, 9, 2)");
        jdbc.update("INSERT INTO package_hotels VALUES (1, 7, 1)");
        jdbc.update("INSERT INTO package_activities VALUES (1, 12, 2)");
        jdbc.update("INSERT INTO package_activities VALUES (1, 4, 1)");

        String sql = new ClassPathResource("db/migration/V202612171500__packages_add_flights.sql")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("TIMESTAMPTZ", "TIMESTAMP WITH TIME ZONE");
        new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
        String itinerarySql = new ClassPathResource(
                "db/migration/V202612171530__packages_add_itinerary_order.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        new ResourceDatabasePopulator(
                new ByteArrayResource(itinerarySql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
        String selectionSql = new ClassPathResource(
                "db/migration/V202612171700__package_flight_selection_snapshot.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        new ResourceDatabasePopulator(
                new ByteArrayResource(selectionSql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612231900__package_component_costs.sql")).execute(dataSource);
    }

    @Test
    @DisplayName("legacy single-flight details are migrated as the first ordered flight")
    void legacyFlight_isBackfilled() {
        assertThat(jdbc.queryForObject(
                "SELECT flight_order FROM package_flights WHERE package_id = 1", Integer.class))
                .isZero();
        assertThat(jdbc.queryForObject(
                "SELECT origin FROM package_flights WHERE package_id = 1", String.class))
                .isEqualTo("IST");
        assertThat(jdbc.queryForObject(
                "SELECT destination FROM package_flights WHERE package_id = 1", String.class))
                .isEqualTo("FCO");
        assertThat(jdbc.queryForObject(
                "SELECT airline FROM package_flights WHERE package_id = 1", String.class))
                .isEqualTo("ITA Airways");
        assertThat(jdbc.queryForObject(
                "SELECT flight_id FROM package_flights WHERE package_id = 1", Long.class))
                .isNull();
    }

    @Test
    @DisplayName("packages with blank legacy flight details do not get empty flight rows")
    void blankLegacyFlight_isNotBackfilled() {
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM package_flights WHERE package_id = 2", Integer.class))
                .isZero();
    }

    @Test
    void componentCosts_areNullableForExistingPackages() {
        assertThat(jdbc.queryForObject("SELECT component_costs FROM packages WHERE id = 1", String.class))
                .isNull();
    }

    @Test
    @DisplayName("existing package items receive a deterministic display order")
    void legacyItems_areBackfilledInTheirPreviousCategoryOrder() {
        assertThat(jdbc.queryForObject(
                "SELECT display_order FROM package_flights WHERE package_id = 1", Integer.class))
                .isZero();
        assertThat(jdbc.queryForObject(
                "SELECT display_order FROM package_hotels WHERE package_id = 1 AND hotel_id = 7",
                Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT display_order FROM package_hotels WHERE package_id = 1 AND hotel_id = 9",
                Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT display_order FROM package_activities WHERE package_id = 1 AND activity_id = 4",
                Integer.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject(
                "SELECT display_order FROM package_activities WHERE package_id = 1 AND activity_id = 12",
                Integer.class))
                .isEqualTo(4);
    }
}

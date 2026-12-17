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
        jdbc.update("INSERT INTO packages VALUES (1, ' IST ', ' FCO ', ' ITA Airways')");
        jdbc.update("INSERT INTO packages VALUES (2, '  ', NULL, '')");

        String sql = new ClassPathResource("db/migration/V202612171500__packages_add_flights.sql")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("TIMESTAMPTZ", "TIMESTAMP WITH TIME ZONE");
        new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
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
}

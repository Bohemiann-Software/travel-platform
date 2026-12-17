package com.travelplatform.repository;

import com.travelplatform.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class UserPreferenceSchemaTest extends PostgresTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;
    private long amenityId;

    @BeforeEach
    void createUser() {
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, first_name, last_name)
                VALUES ('preferences@example.org', 'x', 'Ada', 'Test') RETURNING id
                """, Long.class);
        amenityId = jdbc.queryForObject("SELECT id FROM amenities WHERE code = 'WIFI'", Long.class);
    }

    @Test
    void aUserCanSaveOnlyCitiesAndAmenities() {
        savePreferences();
        jdbc.update("INSERT INTO preferred_cities (user_id, city) VALUES (?, 'Rome'), (?, 'Izmir')", userId, userId);
        jdbc.update("INSERT INTO preferred_amenities (user_id, amenity_id) VALUES (?, ?)", userId, amenityId);

        assertThat(jdbc.queryForObject("""
                SELECT budget_level IS NULL AND travel_style IS NULL
                    AND created_at IS NOT NULL AND updated_at IS NOT NULL
                FROM user_preferences WHERE user_id = ?
                """, Boolean.class, userId)).isTrue();
        assertThat(jdbc.queryForList("SELECT city FROM preferred_cities WHERE user_id = ?", String.class, userId))
                .containsExactlyInAnyOrder("Rome", "Izmir");
    }

    @ParameterizedTest
    @CsvSource({"1, RELAX", "2, CULTURE", "3, ADVENTURE", "4, BUSINESS", "5, FAMILY"})
    void acceptsGlossaryValues(int budget, String style) {
        jdbc.update("INSERT INTO user_preferences (user_id, budget_level, travel_style) VALUES (?, ?, ?)",
                userId, budget, style);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6})
    void rejectsOutOfRangeBudgets(int budget) {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO user_preferences (user_id, budget_level) VALUES (?, ?)",
                userId, budget)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsUnknownStyles() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO user_preferences (user_id, travel_style) VALUES (?, 'OTHER')", userId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsOneProfilePerUser() {
        savePreferences();
        assertThatThrownBy(this::savePreferences).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void rejectsDuplicateCitiesForOneUser() {
        savePreferences();
        String insert = "INSERT INTO preferred_cities (user_id, city) VALUES (?, 'Rome')";
        jdbc.update(insert, userId);
        assertThatThrownBy(() -> jdbc.update(insert, userId)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void rejectsDuplicateAmenitiesForOneUser() {
        savePreferences();
        String insert = "INSERT INTO preferred_amenities (user_id, amenity_id) VALUES (?, ?)";
        jdbc.update(insert, userId, amenityId);
        assertThatThrownBy(() -> jdbc.update(insert, userId, amenityId)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void requiresAnExistingUser() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO user_preferences (user_id) VALUES (-1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void requiresAnExistingAmenity() {
        savePreferences();
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO preferred_amenities (user_id, amenity_id) VALUES (?, -1)", userId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void protectsReferencedAmenities() {
        savePreferences();
        jdbc.update("INSERT INTO preferred_amenities (user_id, amenity_id) VALUES (?, ?)", userId, amenityId);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM amenities WHERE id = ?", amenityId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingOneProfilePreservesAnotherUsersIdenticalChoices() {
        savePreferences();
        long otherId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, first_name, last_name)
                VALUES ('another@example.org', 'x', 'Ece', 'Test') RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO user_preferences (user_id) VALUES (?)", otherId);
        for (long id : new long[]{userId, otherId}) {
            jdbc.update("INSERT INTO preferred_cities (user_id, city) VALUES (?, 'Rome')", id);
            jdbc.update("INSERT INTO preferred_amenities (user_id, amenity_id) VALUES (?, ?)", id, amenityId);
        }

        jdbc.update("DELETE FROM user_preferences WHERE user_id = ?", userId);
        assertThat(jdbc.queryForList("SELECT user_id FROM preferred_cities WHERE user_id IN (?, ?)",
                Long.class, userId, otherId)).containsExactly(otherId);
        assertThat(jdbc.queryForList("SELECT user_id FROM preferred_amenities WHERE user_id IN (?, ?)",
                Long.class, userId, otherId)).containsExactly(otherId);
    }

    @ParameterizedTest
    @CsvSource({"user_preferences, user_id", "preferred_cities, user_id",
            "preferred_amenities, user_id", "preferred_amenities, amenity_id"})
    void everyForeignKeyLeadsAnIndex(String table, String column) {
        assertThat(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_index i JOIN pg_attribute a
                      ON a.attrelid = i.indrelid AND a.attnum = i.indkey[0]
                    WHERE i.indrelid = CAST(? AS regclass) AND a.attname = ?
                      AND i.indisvalid AND i.indpred IS NULL
                )
                """, Boolean.class, table, column)).isTrue();
    }

    private void savePreferences() {
        jdbc.update("INSERT INTO user_preferences (user_id) VALUES (?)", userId);
    }
}

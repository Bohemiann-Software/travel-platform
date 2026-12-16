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
 * Runs {@code V202612162150__auth_create_password_reset_tokens.sql} against H2 in PostgreSQL mode
 * so SQL syntax, foreign key, unique hash, and index constraints are verified locally without Docker.
 */
class PasswordResetMigrationTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void runMigration() throws IOException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.execute("INSERT INTO users (id) VALUES (1)");

        String sql = new ClassPathResource("db/migration/V202612162150__auth_create_password_reset_tokens.sql")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("TIMESTAMPTZ", "TIMESTAMP WITH TIME ZONE");
        new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)))
                .execute(dataSource);
    }

    @Test
    @DisplayName("enforces user FK and unique token_hash")
    void enforcesForeignKeyAndUniqueTokenHash() {
        String hash = "a".repeat(64);
        assertThatCode(() -> jdbc.update(
                "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (1, ?, now())",
                hash)).doesNotThrowAnyException();

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (1, ?, now())",
                hash))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (999, ?, now())",
                "b".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("creates index on user_id")
    void createsUserIdIndex() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES
                WHERE TABLE_NAME = 'PASSWORD_RESET_TOKENS'
                  AND INDEX_NAME = 'IDX_PASSWORD_RESET_TOKENS_USER_ID'
                """, Integer.class);
        assertThat(count).isOne();
    }
}

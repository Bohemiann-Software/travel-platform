package com.travelplatform.repository;

import com.travelplatform.support.PostgresTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class PasswordResetSchemaTest extends PostgresTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void createUser() {
        userId = jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, first_name, last_name) "
                        + "VALUES ('reset-schema@example.com', 'x', 'Ada', 'Test') RETURNING id",
                Long.class);
    }

    @Test
    @DisplayName("migration applied and timestamptz + user_id index exist")
    void migrationAppliedWithExpectedColumnsAndIndex() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE script = ? AND success",
                Integer.class,
                "V202612162150__auth_create_password_reset_tokens.sql");
        assertThat(applied).isOne();

        List<String> tzColumns = jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'password_reset_tokens'
                  AND data_type = 'timestamp with time zone'
                """, String.class);
        assertThat(tzColumns).containsExactlyInAnyOrder("expires_at", "used_at", "created_at");

        Boolean indexed = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_index i JOIN pg_attribute a
                      ON a.attrelid = i.indrelid AND a.attnum = i.indkey[0]
                    WHERE i.indrelid = 'password_reset_tokens'::regclass AND a.attname = 'user_id'
                      AND i.indisvalid AND i.indpred IS NULL
                )
                """, Boolean.class);
        assertThat(indexed).isTrue();
    }

    @Test
    @DisplayName("rejects duplicate token_hash")
    void rejectsDuplicateTokenHash() {
        String hash = "c".repeat(64);
        jdbc.update("INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now())",
                userId, hash);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now())",
                userId, hash))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("rejects unknown user_id")
    void rejectsUnknownUserId() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES (-1, ?, now())",
                "d".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}

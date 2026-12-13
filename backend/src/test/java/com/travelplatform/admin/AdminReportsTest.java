package com.travelplatform.admin;

import com.travelplatform.dto.response.AdminReports;
import com.travelplatform.repository.AdminReportRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import static org.assertj.core.api.Assertions.assertThat;

class AdminReportsTest {
    private EmbeddedDatabase database;
    private JdbcTemplate db;
    private AdminReportRepository reports;

    @BeforeEach
    void setup() {
        database = new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
        db = new JdbcTemplate(database);
        reports = new AdminReportRepository(JdbcClient.create(db),
                Clock.fixed(Instant.parse("2026-12-12T13:00:00Z"), ZoneOffset.UTC));
        db.execute("CREATE TABLE users(created_at timestamp)");
        db.execute("CREATE TABLE bookings(created_at timestamp, status varchar)");
        db.execute("""
                CREATE TABLE payments(id bigint, booking_id bigint, amount numeric(12,2),
                                      currency varchar(3), status varchar)
                """);
        db.execute("CREATE TABLE reviews(id bigint, user_id bigint, rating int, comment varchar, status varchar)");
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void reportUsesActualCountsAndRetainedPaymentsByCurrency() {
        db.update("INSERT INTO users VALUES ('2026-10-01'), ('2026-12-12')");
        db.update("INSERT INTO bookings VALUES ('2026-11-29','CANCELLED'), ('2026-12-12','CONFIRMED')");
        db.update("""
                INSERT INTO payments VALUES (1,1,100,'TRY','SUCCEEDED'), (2,1,15,'TRY','REFUND_FAILED'),
                (3,1,20,'TRY','REFUND_PENDING'), (4,1,1,'EUR','SUCCEEDED'), (5,2,99,'EUR','REFUNDED'),
                (6,2,200,'TRY','FAILED'), (7,2,200,'TRY','PENDING')
                """);
        var stats = reports.statistics();
        assertThat(stats.users()).isEqualTo(2);
        assertThat(stats.bookings()).isEqualTo(2);
        assertThat(stats.cancellations()).isEqualTo(1);
        assertThat(stats.days()).hasSize(14);
        assertThat(stats.days().get(0).bookings()).isEqualTo(1);
        assertThat(stats.days().get(1).bookings()).isZero();
        assertThat(stats.days().get(13).users()).isEqualTo(1);
        assertThat(stats.paymentsAvailable()).isTrue();
        assertThat(stats.revenue()).containsExactly(new AdminReports.Revenue("EUR", new BigDecimal("1.00")),
                new AdminReports.Revenue("TRY", new BigDecimal("135.00")));
        var refunds = reports.refunds(0, false);
        assertThat(refunds.retryAvailable()).isFalse();
        assertThat(refunds.page().items()).extracting(AdminReports.RefundRow::id).containsExactly(2L);
    }

    @Test
    void deletedReviewsAreExcludedAndEmptyPaymentDataIsAvailable() {
        db.update("INSERT INTO reviews VALUES (1,2,4,'Good','PUBLISHED'), (2,3,1,'Removed','DELETED')");
        assertThat(reports.reviews(0).page().items()).containsExactly(new AdminReports.ReviewRow(1,2,4,"Good"));
        var stats = reports.statistics();
        assertThat(stats.paymentsAvailable()).isTrue();
        assertThat(stats.revenue()).isEmpty();
    }

    @Test
    void missingModulesAreDistinctFromInstalledModulesWithNoRows() {
        db.execute("DROP TABLE payments");
        db.execute("DROP TABLE reviews");
        assertThat(reports.statistics().paymentsAvailable()).isFalse();
        assertThat(reports.reviews(0).available()).isFalse();
        assertThat(reports.refunds(0, false).available()).isFalse();
    }
}

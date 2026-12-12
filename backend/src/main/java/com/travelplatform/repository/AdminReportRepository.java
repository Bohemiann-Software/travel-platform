package com.travelplatform.repository;

import com.travelplatform.dto.response.AdminPage;
import com.travelplatform.dto.response.AdminReports.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminReportRepository {
    private final JdbcClient db;
    private final Clock clock;

    private record DailyCount(LocalDate reportDate, long total) {}

    public Statistics statistics() {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = today.minusDays(13);
        var newUsers = dailyCounts("""
                SELECT CAST(created_at AS date) AS report_date, count(*) AS total FROM users
                WHERE created_at >= ? AND created_at < ? GROUP BY CAST(created_at AS date)
                """, start, today);
        var newBookings = dailyCounts("""
                SELECT CAST(created_at AS date) AS report_date, count(*) AS total FROM bookings
                WHERE created_at >= ? AND created_at < ? GROUP BY CAST(created_at AS date)
                """, start, today);
        var days = start.datesUntil(today.plusDays(1))
                .map(day -> new Day(day, newUsers.getOrDefault(day, 0L), newBookings.getOrDefault(day, 0L)))
                .toList();
        boolean hasPayments = hasTable("payments");
        // Cash retained until a refund succeeds. Never add amounts in different currencies.
        List<Revenue> revenue = hasPayments ? db.sql("""
                SELECT currency, SUM(amount) AS amount FROM payments
                WHERE status IN ('SUCCEEDED', 'REFUND_PENDING', 'REFUND_FAILED')
                GROUP BY currency ORDER BY currency
                """).query(Revenue.class).list() : List.of();
        return new Statistics(count("SELECT count(*) FROM users"), count("SELECT count(*) FROM bookings"),
                count("SELECT count(*) FROM bookings WHERE status = 'CANCELLED'"), days, hasPayments, revenue);
    }

    public Reviews reviews(int page) {
        var request = AdminPage.request(page);
        if (!hasTable("reviews")) return new Reviews(false, new AdminPage<>(List.of(), 0));
        var items = db.sql("""
                SELECT id, user_id, rating, comment FROM reviews WHERE status = 'PUBLISHED'
                ORDER BY id DESC LIMIT ? OFFSET ?
                """).params(request.getPageSize(), request.getOffset()).query(ReviewRow.class).list();
        long total = count("SELECT count(*) FROM reviews WHERE status = 'PUBLISHED'");
        return new Reviews(true, new AdminPage<>(items, pages(total, request.getPageSize())));
    }

    public Refunds refunds(int page, boolean retryAvailable) {
        var request = AdminPage.request(page);
        if (!hasTable("payments")) return new Refunds(false, false, new AdminPage<>(List.of(), 0));
        var items = db.sql("""
                SELECT id, booking_id, amount, currency FROM payments WHERE status = 'REFUND_FAILED'
                ORDER BY id DESC LIMIT ? OFFSET ?
                """).params(request.getPageSize(), request.getOffset()).query(RefundRow.class).list();
        long total = count("SELECT count(*) FROM payments WHERE status = 'REFUND_FAILED'");
        return new Refunds(true, retryAvailable, new AdminPage<>(items, pages(total, request.getPageSize())));
    }

    private boolean hasTable(String table) {
        return db.sql("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema AND lower(table_name) = ?
                """).param(table).query(Long.class).single() > 0;
    }

    private Map<LocalDate, Long> dailyCounts(String sql, LocalDate start, LocalDate today) {
        return db.sql(sql).params(start.atStartOfDay(), today.plusDays(1).atStartOfDay())
                .query(DailyCount.class).list().stream()
                .collect(Collectors.toMap(DailyCount::reportDate, DailyCount::total));
    }

    private long count(String sql) {
        return db.sql(sql).query(Long.class).single();
    }

    private int pages(long count, int size) {
        return Math.toIntExact((count + size - 1) / size);
    }
}

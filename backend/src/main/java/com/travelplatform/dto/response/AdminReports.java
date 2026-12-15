package com.travelplatform.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.math.BigDecimal;

public final class AdminReports {
    private AdminReports() {}

    public record Day(LocalDate date, long users, long bookings) {}
    public record Revenue(String currency, BigDecimal amount) {}
    public record Statistics(long users, long bookings, long cancellations, List<Day> days,
                      boolean paymentsAvailable, List<Revenue> revenue) {}
    public record ReviewRow(long id, long userId, int rating, String comment) {}
    public record Reviews(boolean available, AdminPage<ReviewRow> page) {}
    public record RefundRow(long id, long bookingId, BigDecimal amount, String currency) {}
    public record Refunds(boolean available, boolean retryAvailable, AdminPage<RefundRow> page) {}
}

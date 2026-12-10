package com.travelplatform.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the automatic status changes once a minute: unpaid bookings past their payment window
 * become EXPIRED, and confirmed bookings whose service has ended become COMPLETED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingScheduler {

    private final BookingService bookingService;

    // Single-instance by design: with several app instances every instance runs this job. The data stays
    // correct (@Version makes the losing writer skip), but the work is repeated and each loser logs a warning.
    // Running more than one instance needs a distributed lock (for example ShedLock); not added for now.
    // fixedDelay: the next run starts one minute after the previous one finished, so runs never overlap.
    @Scheduled(fixedDelay = 60_000)
    void run() {
        try {
            int expired = bookingService.expireOverdue();
            if (expired > 0) {
                log.info("Expired {} overdue booking(s)", expired);
            }
        } catch (RuntimeException e) {
            // An exception that escapes here would be logged by Spring, but each job is caught
            // on its own so one failing job never stops the other.
            log.error("Expiring overdue bookings failed", e);
        }

        try {
            int completed = bookingService.completeFinished();
            if (completed > 0) {
                log.info("Completed {} finished booking(s)", completed);
            }
        } catch (RuntimeException e) {
            log.error("Completing finished bookings failed", e);
        }
    }
}

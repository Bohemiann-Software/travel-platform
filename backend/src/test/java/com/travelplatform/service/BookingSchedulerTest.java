package com.travelplatform.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingSchedulerTest {

    @Mock
    private BookingService bookingService;

    @InjectMocks
    private BookingScheduler bookingScheduler;

    @Test
    @DisplayName("run expires overdue bookings and completes finished ones")
    void run_callsBothServiceMethods() {
        when(bookingService.expireOverdue()).thenReturn(2);
        when(bookingService.completeFinished()).thenReturn(1);

        bookingScheduler.run();

        verify(bookingService).expireOverdue();
        verify(bookingService).completeFinished();
    }

    @Test
    @DisplayName("run still completes finished bookings when expiring fails, and the error does not escape")
    void run_expireFailure_stillCompletesFinished() {
        when(bookingService.expireOverdue()).thenThrow(new RuntimeException("database down"));

        assertThatCode(() -> bookingScheduler.run()).doesNotThrowAnyException();

        verify(bookingService).completeFinished();
    }

    @Test
    @DisplayName("run does not let a completeFinished failure escape (an exception must not stop the schedule)")
    void run_completeFailure_doesNotEscape() {
        when(bookingService.completeFinished()).thenThrow(new RuntimeException("database down"));

        assertThatCode(() -> bookingScheduler.run()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("run is scheduled with a fixed delay of one minute")
    void run_isScheduledEveryMinute() throws NoSuchMethodException {
        Scheduled scheduled = BookingScheduler.class.getDeclaredMethod("run").getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.fixedDelay()).isEqualTo(60_000L);
    }
}

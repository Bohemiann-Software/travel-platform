package com.travelplatform.service;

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
class PackageDepartureSchedulerTest {

    @Mock
    private PackageService packageService;

    @InjectMocks
    private PackageDepartureScheduler scheduler;

    @Test
    void runDeactivatesPackagesWithNoUpcomingDepartures() {
        when(packageService.deactivateDepartedPackages()).thenReturn(1);

        scheduler.run();

        verify(packageService).deactivateDepartedPackages();
    }

    @Test
    void runDoesNotLetFailuresEscapeTheSchedule() {
        when(packageService.deactivateDepartedPackages()).thenThrow(new RuntimeException("database down"));

        assertThatCode(() -> scheduler.run()).doesNotThrowAnyException();
    }

    @Test
    void runIsScheduledOncePerMinute() throws NoSuchMethodException {
        Scheduled scheduled = PackageDepartureScheduler.class.getDeclaredMethod("run").getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.fixedDelay()).isEqualTo(60_000L);
    }
}

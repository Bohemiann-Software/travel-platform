package com.travelplatform.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PackageDepartureScheduler {

    private final PackageService packageService;

    @Scheduled(fixedDelay = 60_000)
    void run() {
        try {
            int deactivated = packageService.deactivateDepartedPackages();
            if (deactivated > 0) {
                log.info("Unpublished {} package(s) with no upcoming departures", deactivated);
            }
        } catch (RuntimeException e) {
            log.error("Unpublishing packages after their final departure failed", e);
        }
    }
}

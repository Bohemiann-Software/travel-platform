package com.travelplatform.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled methods (used by BookingScheduler). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

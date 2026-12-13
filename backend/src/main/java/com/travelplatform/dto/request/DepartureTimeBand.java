package com.travelplatform.dto.request;

import java.time.LocalTime;

/**
 * Part of the day of the first departure, in the local time of the departure
 * airport: the Morning / Afternoon / Evening / Night chips of the results screen.
 */
public enum DepartureTimeBand {
    NIGHT(0, 5),
    MORNING(5, 12),
    AFTERNOON(12, 18),
    EVENING(18, 24);

    private final int fromHour;
    private final int toHourExclusive;

    DepartureTimeBand(int fromHour, int toHourExclusive) {
        this.fromHour = fromHour;
        this.toHourExclusive = toHourExclusive;
    }

    public boolean contains(LocalTime time) {
        return time.getHour() >= fromHour && time.getHour() < toHourExclusive;
    }
}

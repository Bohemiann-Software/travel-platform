package com.travelplatform.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Booking settings read from the {@code booking.*} keys in application.yml. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "booking")
public class BookingProperties {

    /** Minutes a new booking waits for payment before it expires: one hour. */
    private int paymentWindowMinutes = 60;

    /** The same for a package, which keeps seats away from everyone else while it waits: one hour. */
    private int packagePaymentWindowMinutes = 60;

    /** Time zone in which service dates and "today" are understood. */
    private String serviceZone = "Europe/Istanbul";
}

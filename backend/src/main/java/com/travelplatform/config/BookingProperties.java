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

    /** Minutes a new booking waits for payment before it expires. */
    private int paymentWindowMinutes = 30;

    /** Email of the development stub user (used only by the dev/test profiles). */
    private String devStubUserEmail = "dev-stub@travelplatform.local";
}

package com.travelplatform.dto.response;

import com.travelplatform.service.gateway.model.BoardType;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One bookable room option.
 *
 * {@code offerId} is the provider's short-lived token: it is passed to the
 * booking API and is never stored, because the offer expires (AD-06 of the
 * software design report).
 */
@Getter
@Builder
public class HotelOfferResponse {

    private String offerId;
    private String roomName;
    private BoardType boardType;
    private String boardName;
    private Integer maxOccupancy;

    /** Price of one night, which is what the filters and the price level use. */
    private BigDecimal nightlyAmount;

    /** Price of the whole stay for the requested number of rooms. */
    private BigDecimal totalAmount;

    /** Currency the provider returned; the platform never converts it. */
    private String currency;

    private boolean refundable;

    /** Deadline for a free cancellation; null when the option is not refundable. */
    private Instant freeCancellationUntil;
}

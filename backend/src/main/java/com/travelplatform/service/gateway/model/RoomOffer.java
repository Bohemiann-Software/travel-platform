package com.travelplatform.service.gateway.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * One bookable room option of a hotel, normalized across providers.
 *
 * @param offerId               provider token needed to book this option; short-lived, never stored
 * @param roomName              room name as the provider gives it
 * @param boardType             normalized board type
 * @param boardName             provider's own wording, shown next to the normalized value
 * @param maxOccupancy          how many guests the room takes
 * @param totalAmount           total price for the whole stay in {@code currency}
 * @param currency              currency the provider returned; never converted
 * @param refundable            whether the option can be cancelled free of charge
 * @param freeCancellationUntil deadline for a free cancellation, null when not refundable
 */
public record RoomOffer(
        String offerId,
        String roomName,
        BoardType boardType,
        String boardName,
        Integer maxOccupancy,
        BigDecimal totalAmount,
        String currency,
        boolean refundable,
        Instant freeCancellationUntil
) {

    /**
     * Price for one night, which is what the price level and the price filter
     * use so that a long stay is not treated as expensive only because its
     * total is high.
     */
    public BigDecimal nightlyAmount(long nights) {
        if (totalAmount == null) {
            return null;
        }
        long safeNights = Math.max(nights, 1);
        return totalAmount.divide(BigDecimal.valueOf(safeNights), 2, RoundingMode.HALF_UP);
    }
}

package com.travelplatform.dto.response;

import java.math.BigDecimal;

/**
 * What cancelling a booking would do, answered before the traveler confirms. Nothing is changed by asking.
 *
 * @param cancellable  whether the cancellation would be accepted now
 * @param paid         whether the booking has been paid
 * @param refundAmount what goes back to the traveler; zero when nothing was paid or a fare penalty keeps it all
 */
public record CancellationPreviewResponse(boolean cancellable, boolean paid, BigDecimal refundAmount,
                                          String currency) {
}

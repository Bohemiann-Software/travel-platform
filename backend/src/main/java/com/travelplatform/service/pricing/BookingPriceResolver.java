package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Hands a booking request to the one {@link PriceProvider} registered for its item type. */
@Component
public class BookingPriceResolver {

    private final Map<BookingItemType, PriceProvider> providers = new EnumMap<>(BookingItemType.class);

    /** Spring passes every PriceProvider bean; a clash stops the app at startup instead of pricing at random. */
    public BookingPriceResolver(List<PriceProvider> priceProviders) {
        for (PriceProvider provider : priceProviders) {
            for (BookingItemType type : provider.itemTypes()) {
                if (providers.put(type, provider) != null) {
                    throw new IllegalStateException("More than one price provider for " + type);
                }
            }
        }
    }

    public Quote quote(CreateBookingRequest request) {
        PriceProvider provider = providers.get(request.getItemType());
        if (provider == null) {
            throw new IllegalStateException("No price provider for " + request.getItemType());
        }
        return provider.quote(request);
    }
}

package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingPriceResolverTest {

    private static PriceProvider provider(String amount, BookingItemType... types) {
        return new PriceProvider() {
            @Override
            public Set<BookingItemType> itemTypes() {
                return Set.of(types);
            }

            @Override
            public Quote quote(CreateBookingRequest request) {
                return new Quote(new BigDecimal(amount), "EUR");
            }
        };
    }

    private static CreateBookingRequest requestFor(BookingItemType type) {
        return CreateBookingRequest.builder().itemType(type).build();
    }

    @Test
    @DisplayName("asks the provider that prices the requested item type")
    void quote_picksProviderByItemType() {
        BookingPriceResolver resolver = new BookingPriceResolver(List.of(
                provider("100.00", BookingItemType.FLIGHT),
                provider("200.00", BookingItemType.HOTEL, BookingItemType.PACKAGE)));

        assertThat(resolver.quote(requestFor(BookingItemType.FLIGHT)).totalAmount()).isEqualByComparingTo("100.00");
        assertThat(resolver.quote(requestFor(BookingItemType.PACKAGE)).totalAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("fails when no provider prices the item type, instead of booking without a price")
    void quote_noProvider_throws() {
        BookingPriceResolver resolver = new BookingPriceResolver(List.of(provider("100.00", BookingItemType.FLIGHT)));

        assertThatThrownBy(() -> resolver.quote(requestFor(BookingItemType.HOTEL)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HOTEL");
    }

    @Test
    @DisplayName("refuses to start when two providers price the same item type")
    void twoProvidersForOneType_failsAtStartup() {
        List<PriceProvider> clashing = List.of(
                provider("100.00", BookingItemType.HOTEL), provider("200.00", BookingItemType.HOTEL));

        assertThatThrownBy(() -> new BookingPriceResolver(clashing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HOTEL");
    }
}

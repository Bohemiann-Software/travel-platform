package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ClientDeclaredPriceProviderTest {

    private final ClientDeclaredPriceProvider provider = new ClientDeclaredPriceProvider();

    @Test
    @DisplayName("stands in for every item type until the real providers exist")
    void itemTypes_coversAllTypes() {
        assertThat(provider.itemTypes())
                .containsExactlyInAnyOrder(BookingItemType.FLIGHT, BookingItemType.HOTEL);
    }

    @Test
    @DisplayName("returns the amount and currency the client sent")
    void quote_returnsClientValues() {
        Quote quote = provider.quote(CreateBookingRequest.builder()
                .itemType(BookingItemType.FLIGHT)
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY")
                .build());

        assertThat(quote).isEqualTo(new Quote(new BigDecimal("1500.00"), "TRY"));
    }
}

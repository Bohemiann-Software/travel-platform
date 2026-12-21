package com.travelplatform.service;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FareConditionsLookupTest {

    @Mock
    private FlightService flightService;

    @InjectMocks
    private FareConditionsLookup lookup;

    private static CreateBookingRequest request(BookingItemType type, String offerId, int travelers) {
        return CreateBookingRequest.builder()
                .itemType(type)
                .externalOfferId(offerId)
                .travelerCount(travelers)
                .build();
    }

    @Test
    void keepsWhatTheFareAllows() {
        FlightOfferResponse offer = mock(FlightOfferResponse.class);
        when(offer.conditions()).thenReturn(new FlightConditionsResponse(
                1, 1, true, new BigDecimal("50.00"), false, null));
        when(flightService.getOffer("off_1", 2, 0, 0)).thenReturn(offer);

        Map<String, Object> result = lookup.forBooking(request(BookingItemType.FLIGHT, "off_1", 2));

        assertThat(result).containsEntry("refundAllowed", false)
                .containsEntry("changeAllowed", true)
                .containsEntry("changePenalty", new BigDecimal("50.00"))
                .containsEntry("checkedBags", 1);
        assertThat(result.get("refundPenalty")).isNull();
    }

    @Test
    void hotelsAndPackagesHaveNoFareConditions() {
        assertThat(lookup.forBooking(request(BookingItemType.HOTEL, "x", 1))).isNull();
        verifyNoInteractions(flightService);
    }

    @Test
    void aBookingIsStillMadeWhenTheOfferCannotBeRead() {
        when(flightService.getOffer(anyString(), anyInt(), anyInt(), anyInt()))
                .thenThrow(new ResourceNotFoundException("gone"));

        assertThat(lookup.forBooking(request(BookingItemType.FLIGHT, "off_2", 1))).isNull();
    }

    @Test
    void moreThanNineTravelersAreAskedAsNine() {
        FlightOfferResponse offer = mock(FlightOfferResponse.class);
        when(offer.conditions()).thenReturn(null);
        when(flightService.getOffer("off_3", 9, 0, 0)).thenReturn(offer);

        assertThat(lookup.forBooking(request(BookingItemType.FLIGHT, "off_3", 12))).isNull();
    }
}

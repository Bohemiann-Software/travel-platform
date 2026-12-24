package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.FlightService;
import com.travelplatform.service.ShownPrices;
import com.travelplatform.dto.response.FlightSliceResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import static org.mockito.Mockito.verifyNoInteractions;
import java.util.Optional;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FlightPriceProviderTest {

    @Mock
    private FlightService flightService;

    @Mock
    private ShownPrices shownPrices;

    @InjectMocks
    private FlightPriceProvider provider;

    private FlightOfferResponse offers;

    private static CreateBookingRequest request(String amount, String currency, int travelers) {
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("off_1")
                .travelerCount(travelers)
                .totalAmount(new BigDecimal(amount))
                .currency(currency)
                .build();
    }

    private void offerCosts(String amount, int askedFor) {
        FlightOfferResponse offer = mock(FlightOfferResponse.class);
        org.mockito.Mockito.lenient().when(offer.totalAmount()).thenReturn(new BigDecimal(amount));
        org.mockito.Mockito.lenient().when(offer.currency()).thenReturn("EUR");
        org.mockito.Mockito.lenient().when(offer.passengerCount()).thenReturn(null);
        offers = offer;
        org.mockito.Mockito.lenient().when(offer.conditions()).thenReturn(new FlightConditionsResponse(
                1, 1, true, new BigDecimal("50.00"), false, null));
        when(flightService.getOffer("off_1", askedFor, 0, 0)).thenReturn(offer);
    }

    private void offerIsFor(Integer passengers) {
        org.mockito.Mockito.lenient().when(offers.passengerCount()).thenReturn(passengers);
    }

    @Test
    void theProvidersPriceIsChargedWhateverTheClientSent() {
        offerCosts("117.64", 1);

        // a provider prices an offer anew when asked about it, so the two may differ by a few cents
        assertThat(provider.quote(request("0.01", "EUR", 1)).totalAmount()).isEqualByComparingTo("117.64");
    }

    @Test
    void theRightPriceIsAcceptedWithTheFareTermsFromOneProviderCall() {
        offerCosts("117.64", 2);

        Quote quote = provider.quote(request("117.64", "EUR", 2));

        assertThat(quote.totalAmount()).isEqualByComparingTo("117.64");
        assertThat(quote.currency()).isEqualTo("EUR");
        assertThat(quote.fareConditions()).containsEntry("refundAllowed", false).containsEntry("checkedBags", 1);
        verify(flightService, times(1)).getOffer("off_1", 2, 0, 0);
    }

    @Test
    void theSameNumberInAnotherCurrencyIsRefused() {
        offerCosts("117.64", 1);

        assertThatThrownBy(() -> provider.quote(request("117.64", "TRY", 1)))
                .isInstanceOf(InvalidBookingStateException.class);
    }

    @Test
    void anOfferForOnePersonCannotBeBookedForFive() {
        offerCosts("117.64", 5);
        offerIsFor(1);

        assertThatThrownBy(() -> provider.quote(request("117.64", "EUR", 5)))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining("1 traveller");
    }

    @Test
    void theNumberOfTravellersTheOfferIsForIsAccepted() {
        offerCosts("235.28", 2);
        offerIsFor(2);

        assertThat(provider.quote(request("235.28", "EUR", 2)).totalAmount()).isEqualByComparingTo("235.28");
    }

    @Test
    void anOfferThatIsGoneCannotBeBooked() {
        when(flightService.getOffer("off_1", 1, 0, 0)).thenThrow(new ResourceNotFoundException("gone"));

        assertThatThrownBy(() -> provider.quote(request("117.64", "EUR", 1)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void moreThanNineTravelersAreAskedAsNine() {
        offerCosts("900.00", 9);

        assertThat(provider.quote(request("900.00", "EUR", 12)).totalAmount()).isEqualByComparingTo("900.00");
    }

    private static FlightSliceResponse slice(String departs, String arrives) {
        return new FlightSliceResponse("IST", "LHR", null, null, LocalDateTime.parse(departs),
                LocalDateTime.parse(arrives), 0, 0, java.util.List.of(), java.util.List.of());
    }

    private static CreateBookingRequest dated(String start, String end) {
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.FLIGHT).externalOfferId("off_1").travelerCount(1)
                .totalAmount(new BigDecimal("117.64")).currency("EUR")
                .serviceStartDate(LocalDate.parse(start)).serviceEndDate(LocalDate.parse(end))
                .build();
    }

    private void flightsOnTheTenthAndTheSeventeenth() {
        offerCosts("117.64", 1);
        org.mockito.Mockito.lenient().when(offers.slices()).thenReturn(java.util.List.of(
                slice("2027-02-10T19:20", "2027-02-11T09:10"), slice("2027-02-17T08:00", "2027-02-17T14:00")));
    }

    @Test
    void theDatesOfTheFlightsAreAccepted() {
        flightsOnTheTenthAndTheSeventeenth();

        assertThat(provider.quote(dated("2027-02-10", "2027-02-17")).totalAmount()).isEqualByComparingTo("117.64");
    }

    @Test
    void aLaterDateThanTheFlightIsRefused() {
        flightsOnTheTenthAndTheSeventeenth();

        // a later start would keep the refund open after the flight has left
        assertThatThrownBy(() -> provider.quote(dated("2027-06-01", "2027-06-02")))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining("2027-02-10");
    }

    @Test
    void thePriceTheTravellerWasShownIsChargedWithoutAskingAgain() {
        FlightOfferResponse remembered = mock(FlightOfferResponse.class);
        when(remembered.totalAmount()).thenReturn(new BigDecimal("219.50"));
        when(remembered.passengerCount()).thenReturn(1);
        when(remembered.currency()).thenReturn("EUR");
        when(shownPrices.flight("off_1", 1, new BigDecimal("219.50"), "EUR")).thenReturn(Optional.of(remembered));

        assertThat(provider.quote(request("219.50", "EUR", 1)).totalAmount()).isEqualByComparingTo("219.50");
        verifyNoInteractions(flightService);
    }

    @Test
    void theQuoteSaysUntilWhenTheFareIsHeld() {
        offerCosts("117.64", 1);
        org.mockito.Mockito.lenient().when(offers.expiresAt())
                .thenReturn(java.time.Instant.parse("2027-01-01T10:30:00Z"));

        assertThat(provider.quote(request("117.64", "EUR", 1)).heldUntil())
                .isEqualTo(java.time.Instant.parse("2027-01-01T10:30:00Z"));
    }
}

package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.service.HotelService;
import com.travelplatform.service.ShownPrices;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.gateway.model.RoomOffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import static org.mockito.Mockito.verifyNoInteractions;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HotelPriceProviderTest {

    private static final Instant DEADLINE = Instant.parse("2027-01-10T00:00:00Z");

    @Mock
    private HotelService hotelService;

    @Mock
    private ShownPrices shownPrices;

    @InjectMocks
    private HotelPriceProvider provider;

    private static HotelOffer offer(String offerId, String room, String total, boolean refundable) {
        return new HotelOffer("MOCK", "h-1", "Hotel", "Istanbul", "TR", null, null, null, null, null, null, Set.of(),
                new RoomOffer(offerId, room, BoardType.BREAKFAST, "Breakfast", 2, new BigDecimal(total), "EUR",
                        refundable, refundable ? DEADLINE : null));
    }

    private void roomsNow(HotelOffer... offers) {
        when(hotelService.liveRoomOffers(eq("h-1"), any())).thenReturn(List.of(offers));
    }

    private static CreateBookingRequest.CreateBookingRequestBuilder request(String total, Map<String, Object> extra) {
        Map<String, Object> snapshot = new HashMap<>(Map.of("source", "MOCK", "externalId", "h-1",
                "roomName", "Double", "boardType", "BREAKFAST", "rooms", 2));
        snapshot.putAll(extra);
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.HOTEL)
                .externalOfferId("rate-old")
                .travelerCount(3)
                .serviceStartDate(LocalDate.of(2027, 1, 12))
                .serviceEndDate(LocalDate.of(2027, 1, 14))
                .totalAmount(new BigDecimal(total))
                .currency("EUR")
                .snapshotDetails(snapshot);
    }

    @Test
    void theProvidersPriceIsChargedWhateverTheClientSent() {
        roomsNow(offer("rate-new", "Double", "265.12", false));

        assertThat(provider.quote(request("0.01", Map.of()).build()).totalAmount()).isEqualByComparingTo("265.12");
    }

    @Test
    void ofTwoRatesOfTheRoomTheOneClosestToTheShownPriceIsCharged() {
        roomsNow(offer("rate-a", "Double", "200.00", false), offer("rate-b", "Double", "265.30", true));

        assertThat(provider.quote(request("265.12", Map.of()).build()).totalAmount()).isEqualByComparingTo("265.30");
    }

    @Test
    void theSameRoomAtTheSamePriceIsAcceptedEvenWithANewOfferId() {
        roomsNow(offer("rate-new", "Double", "265.12", false));

        Quote quote = provider.quote(request("265.12", Map.of()).build());

        assertThat(quote.totalAmount()).isEqualByComparingTo("265.12");
        ArgumentCaptor<HotelSearchQuery> asked = ArgumentCaptor.forClass(HotelSearchQuery.class);
        verify(hotelService).liveRoomOffers(eq("h-1"), asked.capture());
        assertThat(asked.getValue().adults()).isEqualTo(3);
        assertThat(asked.getValue().rooms()).isEqualTo(2);
        assertThat(asked.getValue().checkIn()).isEqualTo(LocalDate.of(2027, 1, 12));
        assertThat(asked.getValue().currency()).isEqualTo("EUR");
    }

    @Test
    void theRefundTermsComeFromTheProviderNotFromTheClient() {
        roomsNow(offer("rate-new", "Double", "265.12", false));

        Quote quote = provider.quote(request("265.12",
                Map.of("refundable", true, "freeCancellationUntil", "2099-01-01T00:00:00Z")).build());

        assertThat(quote.snapshotTerms()).containsEntry("refundable", false)
                .containsEntry("freeCancellationUntil", null);
    }

    @Test
    void aCheapRoomsPriceDoesNotBuyAnotherRoom() {
        roomsNow(offer("rate-a", "Double", "265.12", false), offer("rate-b", "Suite", "900.00", false));

        assertThat(provider.quote(request("265.12", Map.of("roomName", "Suite")).build()).totalAmount())
                .isEqualByComparingTo("900.00");
    }

    @Test
    void aRoomThatIsNoLongerOfferedCannotBeBooked() {
        roomsNow(offer("rate-a", "Twin", "265.12", false));

        assertThatThrownBy(() -> provider.quote(request("265.12", Map.of()).build()))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining("no longer available");
    }

    @Test
    void aStoredHotelIsAskedForByItsOwnExternalId() {
        HotelSummaryResponse stored = mock(HotelSummaryResponse.class);
        when(stored.getExternalId()).thenReturn("h-1");
        when(hotelService.getStoredHotel(5L)).thenReturn(stored);
        roomsNow(offer("rate-a", "Double", "265.12", false));

        Quote quote = provider.quote(request("265.12", Map.of("externalId", "someone-else")).hotelId(5L).build());

        assertThat(quote.totalAmount()).isEqualByComparingTo("265.12");
    }

    @Test
    void noBookingIsPricedWhenTheProviderCannotAnswer() {
        when(hotelService.liveRoomOffers(eq("h-1"), any()))
                .thenThrow(new ProviderUnavailableException("down"));

        assertThatThrownBy(() -> provider.quote(request("265.12", Map.of()).build()))
                .isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    void thePriceTheTravellerWasShownIsChargedWithoutAskingAgain() {
        when(shownPrices.rooms(eq("h-1"), any())).thenReturn(List.of(offer("rate-a", "Double", "265.12", true)));

        Quote quote = provider.quote(request("265.12", Map.of()).build());

        assertThat(quote.totalAmount()).isEqualByComparingTo("265.12");
        assertThat(quote.snapshotTerms()).containsEntry("refundable", true);
        verifyNoInteractions(hotelService);
    }

    @Test
    void aShownRoomDoesNotSetThePriceOfAnotherRoom() {
        when(shownPrices.rooms(eq("h-1"), any())).thenReturn(List.of(offer("rate-a", "Double", "265.12", false)));
        roomsNow(offer("rate-b", "Suite", "900.00", false));

        assertThat(provider.quote(request("265.12", Map.of("roomName", "Suite")).build()).totalAmount())
                .isEqualByComparingTo("900.00");
    }
}

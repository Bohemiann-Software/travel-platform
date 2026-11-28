package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MockHotelProviderTest {

    private final MockHotelProvider provider = new MockHotelProvider(new ObjectMapper());

    private static HotelSearchQuery query(String city, int nights, int adults) {
        LocalDate checkIn = LocalDate.of(2026, 12, 20);
        return new HotelSearchQuery(city, "TR", checkIn, checkIn.plusDays(nights), adults, 1, "EUR");
    }

    @Test
    @DisplayName("seeded data is loaded and covers more than one city")
    void seededDataIsLoaded() {
        assertThat(provider.source()).isEqualTo("MOCK");
        assertThat(provider.searchByCity(query("Istanbul", 2, 2))).isNotEmpty();
        assertThat(provider.searchByCity(query("Antalya", 2, 2))).isNotEmpty();
        assertThat(provider.searchByCity(query("Bodrum", 2, 2))).isNotEmpty();
    }

    @Test
    @DisplayName("search matches the city and ignores letter case")
    void searchFiltersByCity() {
        List<HotelOffer> offers = provider.searchByCity(query("istanbul", 2, 2));

        assertThat(offers).isNotEmpty();
        assertThat(offers).allSatisfy(offer -> assertThat(offer.city()).isEqualTo("Istanbul"));
        assertThat(provider.searchByCity(query("Reykjavik", 2, 2))).isEmpty();
    }

    @Test
    @DisplayName("search returns one offer per hotel and it is the cheapest room")
    void searchReturnsCheapestRoomPerHotel() {
        List<HotelOffer> offers = provider.searchByCity(query("Antalya", 2, 2));

        assertThat(offers).extracting(HotelOffer::externalId).doesNotHaveDuplicates();

        HotelOffer first = offers.get(0);
        List<HotelOffer> allRooms = provider.findRoomOffers(first.externalId(), query("Antalya", 2, 2));
        BigDecimal cheapest = allRooms.stream()
                .map(offer -> offer.room().totalAmount())
                .min(BigDecimal::compareTo)
                .orElseThrow();
        assertThat(first.room().totalAmount()).isEqualByComparingTo(cheapest);
    }

    @Test
    @DisplayName("the total grows with the number of nights, the nightly price stays the same")
    void totalDependsOnNights() {
        String hotelId = provider.searchByCity(query("Izmir", 2, 2)).get(0).externalId();

        HotelOffer twoNights = provider.findRoomOffers(hotelId, query("Izmir", 2, 2)).get(0);
        HotelOffer fourNights = provider.findRoomOffers(hotelId, query("Izmir", 4, 2)).get(0);

        assertThat(fourNights.room().totalAmount())
                .isEqualByComparingTo(twoNights.room().totalAmount().multiply(BigDecimal.valueOf(2)));
        assertThat(fourNights.room().nightlyAmount(4))
                .isEqualByComparingTo(twoNights.room().nightlyAmount(2));
    }

    @Test
    @DisplayName("a room smaller than the party is not offered")
    void occupancyIsRespected() {
        List<HotelOffer> forFour = provider.searchByCity(query("Bodrum", 2, 4));

        assertThat(forFour).isNotEmpty();
        assertThat(forFour).allSatisfy(offer ->
                assertThat(offer.room().maxOccupancy()).isGreaterThanOrEqualTo(4));
    }

    @Test
    @DisplayName("detail returns every room option of the hotel, an unknown hotel returns none")
    void findRoomOffers() {
        String hotelId = provider.searchByCity(query("Trabzon", 2, 2)).get(0).externalId();

        assertThat(provider.findRoomOffers(hotelId, query("Trabzon", 2, 2))).hasSizeGreaterThan(1);
        assertThat(provider.findRoomOffers("does-not-exist", query("Trabzon", 2, 2))).isEmpty();
    }

    @Test
    @DisplayName("board types and amenity codes are already normalized")
    void offersUseNormalizedValues() {
        List<HotelOffer> offers = provider.searchByCity(query("Istanbul", 2, 2));

        assertThat(offers).allSatisfy(offer -> {
            assertThat(offer.room().boardType()).isNotNull();
            assertThat(offer.room().currency()).isEqualTo("EUR");
            assertThat(offer.amenityCodes()).isNotEmpty();
            assertThat(offer.amenityCodes()).allSatisfy(code ->
                    assertThat(code).matches("[A-Z_]+"));
        });
        assertThat(offers).anySatisfy(offer ->
                assertThat(offer.room().boardType()).isIn(BoardType.ROOM_ONLY, BoardType.BREAKFAST,
                        BoardType.HALF_BOARD, BoardType.ALL_INCLUSIVE));
    }

    @Test
    @DisplayName("amenity codes can also be asked for separately, like the real provider does")
    void amenityCodesFor() {
        List<HotelOffer> offers = provider.searchByCity(query("Istanbul", 2, 2));
        String first = offers.get(0).externalId();

        Map<String, Set<String>> codes = provider.amenityCodesFor(List.of(first, "does-not-exist"));

        assertThat(codes).containsOnlyKeys(first);
        assertThat(codes.get(first)).isEqualTo(offers.get(0).amenityCodes());
        assertThat(provider.amenityCodesFor(List.of())).isEmpty();
    }

    @Test
    @DisplayName("a refundable room carries a free cancellation deadline before check-in")
    void refundableRoomsHaveADeadline() {
        List<HotelOffer> offers = provider.searchByCity(query("Ankara", 2, 2));

        assertThat(offers).anySatisfy(offer -> {
            assertThat(offer.room().refundable()).isTrue();
            assertThat(offer.room().freeCancellationUntil()).isNotNull();
            assertThat(offer.room().freeCancellationUntil())
                    .isBefore(LocalDate.of(2026, 12, 20).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        });
    }
}

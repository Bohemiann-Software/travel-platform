package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mapping test against the response captured from the real LiteAPI sandbox
 * during WBS-2.1 (fixtures/liteapi_rates_sample.json). It covers the part of
 * the adapter that can break silently — field names, money, board types and
 * cancellation policies — without calling the sandbox from CI.
 */
class LiteApiHotelProviderTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 20);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final LiteApiHotelProvider provider =
            new LiteApiHotelProvider(null, new HotelProperties());

    private LiteApiHotelProvider.RatesResponse sample() throws Exception {
        try (InputStream stream = new ClassPathResource("fixtures/liteapi_rates_sample.json").getInputStream()) {
            return objectMapper.readValue(stream, LiteApiHotelProvider.RatesResponse.class);
        }
    }

    private static HotelSearchQuery query() {
        return new HotelSearchQuery("Istanbul", "TR", CHECK_IN, CHECK_IN.plusDays(2), 2, 1, "EUR");
    }

    @Test
    @DisplayName("the captured sandbox response maps onto our offer model")
    void mapsTheCapturedResponse() throws Exception {
        List<HotelOffer> offers = provider.mapOffers(sample(), query());

        assertThat(offers).isNotEmpty();
        assertThat(offers).allSatisfy(offer -> {
            assertThat(offer.source()).isEqualTo("LITEAPI");
            assertThat(offer.externalId()).isNotBlank();
            assertThat(offer.name()).isNotBlank();
            assertThat(offer.room().totalAmount()).isGreaterThan(BigDecimal.ZERO);
            assertThat(offer.room().currency()).isNotBlank();
            assertThat(offer.room().offerId()).isNotBlank();
        });
    }

    @Test
    @DisplayName("hotel metadata is taken from the hotels block of the response")
    void takesMetadataFromTheHotelsBlock() throws Exception {
        List<HotelOffer> offers = provider.mapOffers(sample(), query());

        assertThat(offers).anySatisfy(offer -> {
            assertThat(offer.city()).isEqualTo("Istanbul");
            assertThat(offer.country()).isEqualTo("TR");
            assertThat(offer.name()).contains("Istanbul");
        });
    }

    @Test
    @DisplayName("the provider code RO becomes ROOM_ONLY and the provider wording is kept")
    void normalizesBoardTypes() throws Exception {
        List<HotelOffer> offers = provider.mapOffers(sample(), query());

        assertThat(offers).anySatisfy(offer -> {
            assertThat(offer.room().boardType()).isEqualTo(BoardType.ROOM_ONLY);
            assertThat(offer.room().boardName()).isEqualTo("Room Only");
        });
    }

    @Test
    @DisplayName("a cancellation policy makes the room refundable with the earliest deadline")
    void readsCancellationPolicies() throws Exception {
        List<HotelOffer> offers = provider.mapOffers(sample(), query());

        assertThat(offers).anySatisfy(offer -> {
            assertThat(offer.room().refundable()).isTrue();
            assertThat(offer.room().freeCancellationUntil()).isNotNull();
        });
    }

    @Test
    @DisplayName("the rates response carries no facilities, so offers arrive without amenities")
    void offersCarryNoAmenities() throws Exception {
        List<HotelOffer> offers = provider.mapOffers(sample(), query());

        assertThat(offers).allSatisfy(offer -> assertThat(offer.amenityCodes()).isEmpty());
    }

    @Test
    @DisplayName("provider facility ids are mapped onto our amenity codes")
    void mapsFacilityIdsOntoAmenityCodes() {
        Set<String> codes = provider.mapFacilities(List.of(47, 3, 4, 109, 557, 17));

        assertThat(codes).containsExactlyInAnyOrder(
                "WIFI", "RESTAURANT", "PET_FRIENDLY", "AIR_CONDITIONING", "SPA", "AIRPORT_SHUTTLE");
    }

    @Test
    @DisplayName("several facility ids of the same kind collapse into one code")
    void duplicateFacilitiesCollapse() {
        assertThat(provider.mapFacilities(List.of(11, 492))).containsExactly("GYM");
        assertThat(provider.mapFacilities(List.of(2, 674))).containsExactly("PARKING");
    }

    @Test
    @DisplayName("a facility id we do not know is ignored, not guessed")
    void unknownFacilityIdsAreIgnored() {
        assertThat(provider.mapFacilities(List.of(99999999))).isEmpty();
        assertThat(provider.mapFacilities(List.of(3, 99999999))).containsExactly("RESTAURANT");
        assertThat(provider.mapFacilities(null)).isEmpty();
        assertThat(provider.mapFacilities(List.of())).isEmpty();
    }

    @Test
    @DisplayName("asking for no hotels does not call the provider")
    void amenityLookupWithoutHotels() {
        // restClient is null in this test, so a call would fail loudly
        assertThat(provider.amenityCodesFor(List.of())).isEmpty();
        assertThat(provider.amenityCodesFor(null)).isEmpty();
    }

    @Test
    @DisplayName("an empty or missing response maps to no offers instead of failing")
    void handlesAnEmptyResponse() {
        assertThat(provider.mapOffers(null, query())).isEmpty();
        assertThat(provider.mapOffers(
                new LiteApiHotelProvider.RatesResponse(null, null, true), query())).isEmpty();
        assertThat(provider.mapOffers(
                new LiteApiHotelProvider.RatesResponse(List.of(), List.of(), true), query())).isEmpty();
    }

    @Test
    @DisplayName("board type codes of every provider wording are normalized")
    void boardTypeMapping() {
        assertThat(BoardType.fromProviderCode("RO")).isEqualTo(BoardType.ROOM_ONLY);
        assertThat(BoardType.fromProviderCode("bi")).isEqualTo(BoardType.BREAKFAST);
        assertThat(BoardType.fromProviderCode("HB")).isEqualTo(BoardType.HALF_BOARD);
        assertThat(BoardType.fromProviderCode("FB")).isEqualTo(BoardType.FULL_BOARD);
        assertThat(BoardType.fromProviderCode("AI")).isEqualTo(BoardType.ALL_INCLUSIVE);
        assertThat(BoardType.fromProviderCode("something-new")).isEqualTo(BoardType.UNKNOWN);
        assertThat(BoardType.fromProviderCode(null)).isEqualTo(BoardType.UNKNOWN);
    }
}

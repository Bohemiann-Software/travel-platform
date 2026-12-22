package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.LiteApiModels.Amount;
import com.travelplatform.service.gateway.LiteApiModels.CancelPolicyInfo;
import com.travelplatform.service.gateway.LiteApiModels.CancellationPolicies;
import com.travelplatform.service.gateway.LiteApiModels.HotelMeta;
import com.travelplatform.service.gateway.LiteApiModels.HotelRates;
import com.travelplatform.service.gateway.LiteApiModels.Rate;
import com.travelplatform.service.gateway.LiteApiModels.RatesResponse;
import com.travelplatform.service.gateway.LiteApiModels.RetailRate;
import com.travelplatform.service.gateway.LiteApiModels.RoomType;
import com.travelplatform.service.gateway.LiteApiModels.StaticContent;
import com.travelplatform.service.gateway.LiteApiModels.StaticContentResponse;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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
            new LiteApiHotelProvider(null, new HotelProperties(), objectMapper);

    private RatesResponse sample() throws Exception {
        try (InputStream stream = new ClassPathResource("fixtures/liteapi_rates_sample.json").getInputStream()) {
            return objectMapper.readValue(stream, RatesResponse.class);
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
                new RatesResponse(null, null, true), query())).isEmpty();
        assertThat(provider.mapOffers(
                new RatesResponse(List.of(), List.of(), true), query())).isEmpty();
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
    // ------------------------------------------------- descriptive content

    private StaticContent content() throws Exception {
        try (InputStream stream = new ClassPathResource(
                "fixtures/liteapi_hotel_content_sample.json").getInputStream()) {
            return objectMapper.readValue(stream,
                    StaticContentResponse.class).data();
        }
    }

    @Test
    @DisplayName("the captured content response maps onto description, gallery, landmarks and hotel profile")
    void mapsTheCapturedContent() throws Exception {
        HotelContent mapped = provider.toContent(content());

        assertThat(mapped.description()).isNotBlank();
        assertThat(mapped.images()).isNotEmpty();
        assertThat(mapped.images()).allSatisfy(image ->
                assertThat(image.url()).startsWith("http"));
        assertThat(mapped.landmarks()).isNotEmpty();
        assertThat(mapped.profile()).isNotNull();
        assertThat(mapped.profile().name()).isEqualTo("Ramada by Wyndham Istanbul Old City");
        assertThat(mapped.profile().city()).isEqualTo("Istanbul");
        assertThat(mapped.profile().countryCode()).isEqualTo("TR");
        assertThat(mapped.profile().address()).isEqualTo("Turgut Özal Millet Caddesi 82, Fındıkzade");
        assertThat(mapped.profile().stars()).isEqualTo((short) 4);
        assertThat(mapped.profile().providerRating()).isEqualTo(9.1);
        assertThat(mapped.profile().providerReviewCount()).isEqualTo(3554);
        assertThat(mapped.profile().latitude()).isEqualTo(41.011973);
        assertThat(mapped.profile().longitude()).isEqualTo(28.940587);
        assertThat(mapped.profile().mainPhotoUrl()).startsWith("http");
        assertThat(mapped.profile().thumbnailUrl()).startsWith("http");
    }

    @Test
    @DisplayName("duplicate image URLs are removed and the default image comes first")
    void deduplicatesImagesAndPrioritizesDefaultImage() {
        StaticContent raw = new StaticContent(
                "lp1",
                null,
                List.of(
                        new LiteApiModels.Image("https://img.example/2.jpg", "lobby", 1, false),
                        new LiteApiModels.Image("https://img.example/1.jpg", "building", 2, true),
                        new LiteApiModels.Image("https://img.example/2.jpg", "duplicate", 3, false)
                ),
                null);

        HotelContent mapped = provider.toContent(raw);

        assertThat(mapped.images()).extracting(HotelContent.HotelImage::url)
                .containsExactly("https://img.example/1.jpg", "https://img.example/2.jpg");
    }

    @Test
    @DisplayName("the provider HTML never reaches the response")
    void stripsTheProviderMarkup() throws Exception {
        String raw = content().hotelDescription();
        assertThat(raw).contains("<p>");

        String text = provider.toContent(content()).description();

        assertThat(text).doesNotContain("<").doesNotContain(">").doesNotContain("&nbsp;");
        assertThat(text).contains("Convenient Location");
    }

    @Test
    @DisplayName("landmarks come back nearest first, so the page can show the closest one")
    void sortsLandmarksByDistance() throws Exception {
        List<HotelContent.Landmark> landmarks = provider.toContent(content()).landmarks();

        assertThat(landmarks).isSortedAccordingTo(
                Comparator.comparing(HotelContent.Landmark::distanceKm));
        assertThat(landmarks.get(0).distanceKm())
                .isLessThanOrEqualTo(landmarks.get(landmarks.size() - 1).distanceKm());
    }

    @Test
    @DisplayName("the gallery is capped, because the provider returns dozens of photographs")
    void capsTheGallery() throws Exception {
        HotelProperties small = new HotelProperties();
        small.setMaxImages(2);
        small.setMaxLandmarks(3);
        LiteApiHotelProvider capped = new LiteApiHotelProvider(null, small);

        HotelContent mapped = capped.toContent(content());

        assertThat(mapped.images()).hasSize(2);
        assertThat(mapped.landmarks()).hasSize(3);
    }

    @Test
    @DisplayName("a hotel with no description, pictures or landmarks maps to empty content")
    void toleratesAnEmptyContentResponse() {
        HotelContent mapped = provider.toContent(
                new StaticContent("lp123", null, null, null));

        assertThat(mapped.description()).isNull();
        assertThat(mapped.images()).isEmpty();
        assertThat(mapped.landmarks()).isEmpty();
    }

    @Test
    @DisplayName("NRFN refundableTag marks a rate non-refundable even if penalty infos exist")
    void honorsRefundableTagOverPolicyList() {
        Rate rate = new Rate(
                "Standard Room",
                "RO",
                "Room Only",
                2,
                new RetailRate(List.of(new Amount(120.0, "EUR"))),
                new CancellationPolicies(
                        List.of(new CancelPolicyInfo("2026-12-19 10:00:00", 120.0, "EUR", "amount")),
                        "NRFN"));
        RatesResponse response = new RatesResponse(
                List.of(new HotelRates("lp1", List.of(new RoomType("offer-1", "rt-1", List.of(rate))))),
                List.of(new HotelMeta("lp1", "Test Hotel", null, null, null, "6", "0", "0", null, null)),
                true);

        List<HotelOffer> offers = provider.mapOffers(response, query());

        assertThat(offers).hasSize(1);
        HotelOffer offer = offers.get(0);
        assertThat(offer.room().refundable()).isFalse();
        assertThat(offer.room().freeCancellationUntil()).isNull();
        assertThat(offer.stars()).isNull();
        assertThat(offer.city()).isEqualTo("Istanbul");
        assertThat(offer.country()).isEqualTo("TR");
    }

    @Test
    @DisplayName("buildRequest creates one occupancy per requested room")
    void buildRequestHonorsRoomsCount() {
        HotelSearchQuery multiRoom = new HotelSearchQuery(
                "Istanbul", "TR", CHECK_IN, CHECK_IN.plusDays(2), 3, 2, "EUR");

        Map<String, Object> body = provider.buildRequest(multiRoom, null);

        @SuppressWarnings("unchecked")
        List<Map<String, Integer>> occupancies = (List<Map<String, Integer>>) body.get("occupancies");
        assertThat(occupancies).containsExactly(Map.of("adults", 2), Map.of("adults", 1));
        assertThat(body).containsEntry("countryCode", "TR");
    }

    @Test
    @DisplayName("city hotel searches do not require a country code")
    void buildRequestCanSearchByCityWithoutCountryCode() {
        HotelSearchQuery cityOnly = new HotelSearchQuery(
                "London", null, CHECK_IN, CHECK_IN.plusDays(2), 1, 1, "EUR");

        Map<String, Object> body = provider.buildRequest(cityOnly, null);

        assertThat(body).containsEntry("cityName", "London").doesNotContainKey("countryCode");
    }

    @Test
    @DisplayName("board type and cache key normalization are safe under Turkish default locale")
    void turkishLocaleDoesNotBreakNormalization() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(BoardType.fromProviderCode("bi")).isEqualTo(BoardType.BREAKFAST);
            assertThat(BoardType.fromProviderCode("ai")).isEqualTo(BoardType.ALL_INCLUSIVE);
            HotelSearchQuery padded = new HotelSearchQuery(
                    " Istanbul ", " tr ", CHECK_IN, CHECK_IN.plusDays(2), 2, 1, " eur ");
            assertThat(padded.cacheKey()).isEqualTo("istanbul|TR|2026-12-20|2026-12-22|2|1|EUR");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @DisplayName("4xx client errors fail fast without retrying")
    void clientErrorsDoNotRetry() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://liteapi.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HotelProperties props = new HotelProperties();
        props.setMaxAttempts(3);
        props.setRetryBackoffMillis(0);
        LiteApiHotelProvider client = new LiteApiHotelProvider(builder.build(), props, objectMapper);

        server.expect(once(), requestTo("https://liteapi.test/hotels/rates"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.searchByCity(query()))
                .isInstanceOf(ProviderUnavailableException.class);
        server.verify();
    }

    @Test
    @DisplayName("429 rate limits are retried and succeed when a later attempt succeeds")
    void rateLimitsAreRetried() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://liteapi.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HotelProperties props = new HotelProperties();
        props.setMaxAttempts(3);
        props.setRetryBackoffMillis(0);
        LiteApiHotelProvider client = new LiteApiHotelProvider(builder.build(), props, objectMapper);

        server.expect(times(2), requestTo("https://liteapi.test/hotels/rates"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(once(), requestTo("https://liteapi.test/hotels/rates"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"data\":[],\"hotels\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.searchByCity(query())).isEmpty();
        server.verify();
    }

    @Test
    @DisplayName("404 on content lookup returns empty without retrying")
    void contentNotFoundReturnsEmptyWithoutRetrying() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://liteapi.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HotelProperties props = new HotelProperties();
        props.setMaxAttempts(3);
        props.setRetryBackoffMillis(0);
        LiteApiHotelProvider client = new LiteApiHotelProvider(builder.build(), props, objectMapper);

        server.expect(once(), requestTo("https://liteapi.test/data/hotel?hotelId=unknown"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.contentFor("unknown")).isEmpty();
        server.verify();
    }
}

package com.travelplatform.service.gateway;

import com.travelplatform.service.gateway.model.CabinClass;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import com.travelplatform.exception.BadRequestException;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DuffelFlightProviderTest {

    private static final String BASE = "https://api.duffel.com";
    private static final FlightSearchCriteria ONE_WAY =
            new FlightSearchCriteria("IST", "LHR", LocalDate.of(2026, 12, 20), null, 1, CabinClass.ECONOMY);

    private MockRestServiceServer server;
    private RestClient restClient;
    private DuffelFlightProvider provider;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer duffel_test_dummy")
                .defaultHeader("Duffel-Version", "v2");
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
        provider = new DuffelFlightProvider(restClient, "EUR");
    }

    @Test
    @DisplayName("Sends the search request and maps the offers")
    void searchSendsRequestAndMapsOffers() throws IOException {
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer duffel_test_dummy"))
                .andExpect(header("Duffel-Version", "v2"))
                .andExpect(jsonPath("$.data.slices[0].origin").value("IST"))
                .andExpect(jsonPath("$.data.slices[0].destination").value("LHR"))
                .andExpect(jsonPath("$.data.slices[0].departure_date").value("2026-12-20"))
                .andExpect(jsonPath("$.data.passengers.length()").value(1))
                .andExpect(jsonPath("$.data.cabin_class").value("economy"))
                .andRespond(withSuccess(sampleResponse(), MediaType.APPLICATION_JSON));

        List<FlightOffer> offers = provider.search(ONE_WAY);

        assertThat(offers).hasSize(18);
        assertThat(offers).allSatisfy(offer -> assertThat(offer.provider()).isEqualTo("duffel"));
        server.verify();
    }

    @Test
    @DisplayName("Adds the return slice for a round trip and one passenger entry per adult")
    void roundTripBody() throws IOException {
        FlightSearchCriteria roundTrip = new FlightSearchCriteria(
                "IST", "LHR", LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 27), 2, CabinClass.BUSINESS);
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andExpect(jsonPath("$.data.slices.length()").value(2))
                .andExpect(jsonPath("$.data.slices[1].origin").value("LHR"))
                .andExpect(jsonPath("$.data.slices[1].destination").value("IST"))
                .andExpect(jsonPath("$.data.slices[1].departure_date").value("2026-12-27"))
                .andExpect(jsonPath("$.data.passengers.length()").value(2))
                .andExpect(jsonPath("$.data.cabin_class").value("business"))
                .andRespond(withSuccess(sampleResponse(), MediaType.APPLICATION_JSON));

        provider.search(roundTrip);

        server.verify();
    }

    @Test
    @DisplayName("Drops offers that are not in the platform currency")
    void dropsOtherCurrencies() throws IOException {
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withSuccess(sampleResponse(), MediaType.APPLICATION_JSON));
        // every offer in the sample is EUR, so a USD platform currency leaves none
        DuffelFlightProvider usdProvider = new DuffelFlightProvider(restClient, "USD");

        assertThat(usdProvider.search(ONE_WAY)).isEmpty();
    }

    @Test
    @DisplayName("Maps HTTP 429 to ProviderRateLimitException with the reset time")
    void rateLimit() {
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .header("ratelimit-reset", "Fri, 20 Nov 2026 12:47:00 GMT"));

        assertThatThrownBy(() -> provider.search(ONE_WAY))
                .isInstanceOfSatisfying(ProviderRateLimitException.class, ex ->
                        assertThat(ex.getRetryAfter()).isEqualTo(Instant.parse("2026-11-20T12:47:00Z")));
    }

    @Test
    @DisplayName("Maps HTTP 422 to BadRequestException with the provider message")
    void validationError() {
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"errors\":[{\"message\":\"departure_date must be in the future\"}]}"));

        assertThatThrownBy(() -> provider.search(ONE_WAY))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("departure_date must be in the future");
    }

    @Test
    @DisplayName("Maps rejected credentials and server errors to ProviderUnavailableException without leaking details")
    void unavailable() {
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> provider.search(ONE_WAY))
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessageNotContaining("Bearer");

        server.reset();
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> provider.search(ONE_WAY)).isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    @DisplayName("getOffer returns empty when Duffel answers 404")
    void getOfferNotFound() {
        server.expect(requestTo(BASE + "/air/offers/off_gone"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        Optional<FlightOffer> offer = provider.getOffer("off_gone");

        assertThat(offer).isEmpty();
    }

    private static String sampleResponse() throws IOException {
        try (var in = new ClassPathResource("mock/flights/IST-LHR.json").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    @DisplayName("Sends children and infants as their own passenger types")
    void sendsChildAndInfantPassengers() throws IOException {
        FlightSearchCriteria family = new FlightSearchCriteria(
                "IST", "LHR", LocalDate.of(2026, 12, 20), null, 2, 1, 1, CabinClass.ECONOMY);
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andExpect(jsonPath("$.data.passengers.length()").value(4))
                .andExpect(jsonPath("$.data.passengers[0].type").value("adult"))
                .andExpect(jsonPath("$.data.passengers[1].type").value("adult"))
                .andExpect(jsonPath("$.data.passengers[2].type").value("child"))
                .andExpect(jsonPath("$.data.passengers[3].type").value("infant_without_seat"))
                .andRespond(withSuccess(sampleResponse(), MediaType.APPLICATION_JSON));

        provider.search(family);

        server.verify();
    }

    @Test
    @DisplayName("Our own rate limiter stops calls before they reach Duffel")
    void ownRateLimiterBlocksBeforeCallingDuffel() throws IOException {
        DuffelFlightProvider limited = new DuffelFlightProvider(
                restClient, "EUR", new ProviderRateLimiter(1, java.time.Duration.ofMinutes(1)));
        server.expect(requestTo(BASE + "/air/offer_requests?return_offers=true"))
                .andRespond(withSuccess(sampleResponse(), MediaType.APPLICATION_JSON));

        limited.search(ONE_WAY);

        // the server expected only one request, so a second HTTP call would fail the test
        assertThatThrownBy(() -> limited.search(ONE_WAY)).isInstanceOf(ProviderRateLimitException.class);
        server.verify();
    }
}

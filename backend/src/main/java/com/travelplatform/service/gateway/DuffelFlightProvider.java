package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import com.travelplatform.exception.BadRequestException;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

/**
 * Flight provider that calls the Duffel API (test mode token during development).
 * Registered by FlightProviderConfig when app.flights.provider=duffel. The access token
 * comes from the DUFFEL_ACCESS_TOKEN environment variable and is never logged.
 * Only offers in the platform currency are returned, because the glossary allows a single
 * currency and no conversion.
 *
 * Every call to Duffel first passes our own {@link ProviderRateLimiter}, so the provider
 * quota is protected independently of what Duffel itself answers.
 */
public class DuffelFlightProvider implements FlightProvider {

    private static final Logger log = LoggerFactory.getLogger(DuffelFlightProvider.class);
    private static final String PROVIDER_NAME = "duffel";

    private final RestClient restClient;
    private final String platformCurrency;
    private final ObjectMapper objectMapper;
    private final ProviderRateLimiter rateLimiter;
    private final DuffelOfferMapper mapper = new DuffelOfferMapper(PROVIDER_NAME);

    public DuffelFlightProvider(RestClient restClient, String platformCurrency, ObjectMapper objectMapper,
                                ProviderRateLimiter rateLimiter) {
        this.restClient = restClient;
        this.platformCurrency = platformCurrency;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
    }

    public DuffelFlightProvider(RestClient restClient, String platformCurrency, ObjectMapper objectMapper) {
        this(restClient, platformCurrency, objectMapper, null);
    }

    /** For tests: a RestClient bound to MockRestServiceServer. */
    DuffelFlightProvider(RestClient restClient, String platformCurrency) {
        this(restClient, platformCurrency, new ObjectMapper(), null);
    }

    /** For tests: a provider with its own rate limiter. */
    DuffelFlightProvider(RestClient restClient, String platformCurrency, ProviderRateLimiter rateLimiter) {
        this(restClient, platformCurrency, new ObjectMapper(), rateLimiter);
    }

    @Override
    public List<FlightOffer> search(FlightSearchCriteria criteria) {
        JsonNode response = call(() -> restClient.post()
                .uri("/air/offer_requests?return_offers=true")
                .contentType(MediaType.APPLICATION_JSON)
                .body(buildRequestBody(criteria))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, res) -> {
                    throw translate(res);
                })
                .body(JsonNode.class));

        List<FlightOffer> offers = mapper.mapOffers(response);
        List<FlightOffer> inPlatformCurrency = offers.stream()
                .filter(offer -> platformCurrency.equalsIgnoreCase(offer.currency()))
                .toList();
        if (inPlatformCurrency.size() < offers.size()) {
            log.warn("Dropped {} Duffel offers that are not in {}",
                    offers.size() - inPlatformCurrency.size(), platformCurrency);
        }
        return inPlatformCurrency;
    }

    @Override
    public Optional<FlightOffer> getOffer(String offerId) {
        try {
            JsonNode response = call(() -> restClient.get()
                    .uri("/air/offers/{id}", offerId)
                    .retrieve()
                    .onStatus(status -> status.isError() && status.value() != 404, (request, res) -> {
                        throw translate(res);
                    })
                    .body(JsonNode.class));
            FlightOffer offer = mapper.mapOffer(response.path("data"));
            return platformCurrency.equalsIgnoreCase(offer.currency()) ? Optional.of(offer) : Optional.empty();
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    private ObjectNode buildRequestBody(FlightSearchCriteria criteria) {
        ObjectNode data = objectMapper.createObjectNode();
        ArrayNode slices = data.putArray("slices");
        slices.addObject()
                .put("origin", criteria.origin())
                .put("destination", criteria.destination())
                .put("departure_date", criteria.departureDate().toString());
        if (criteria.isRoundTrip()) {
            slices.addObject()
                    .put("origin", criteria.destination())
                    .put("destination", criteria.origin())
                    .put("departure_date", criteria.returnDate().toString());
        }
        ArrayNode passengers = data.putArray("passengers");
        addPassengers(passengers, "adult", criteria.adults());
        addPassengers(passengers, "child", criteria.children());
        addPassengers(passengers, "infant_without_seat", criteria.infants());
        data.put("cabin_class", criteria.cabinClass().providerValue());
        return objectMapper.createObjectNode().set("data", data);
    }

    private static void addPassengers(ArrayNode passengers, String duffelType, int count) {
        for (int i = 0; i < count; i++) {
            passengers.addObject().put("type", duffelType);
        }
    }

    private <T> T call(java.util.function.Supplier<T> request) {
        if (rateLimiter != null) {
            rateLimiter.acquire();
        }
        try {
            return request.get();
        } catch (ProviderUnavailableException | BadRequestException | HttpClientErrorException.NotFound ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ProviderUnavailableException("The flight provider could not be reached", ex);
        }
    }

    private RuntimeException translate(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        if (status == 429) {
            return new ProviderRateLimitException(
                    "Flight provider rate limit reached",
                    parseReset(response.getHeaders().getFirst("ratelimit-reset")));
        }
        if (status == 400 || status == 422) {
            return new BadRequestException("The flight search was rejected: " + firstErrorMessage(response));
        }
        if (status == 401 || status == 403) {
            log.error("Duffel rejected the configured credentials (HTTP {})", status);
            return new ProviderUnavailableException("The flight provider is not available right now");
        }
        log.warn("Duffel returned HTTP {}", status);
        return new ProviderUnavailableException("The flight provider is not available right now");
    }

    private String firstErrorMessage(ClientHttpResponse response) {
        try {
            JsonNode message = objectMapper.readTree(response.getBody()).path("errors").path(0).path("message");
            return message.isTextual() ? message.asText() : "invalid search";
        } catch (IOException ex) {
            return "invalid search";
        }
    }

    private static Instant parseReset(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}

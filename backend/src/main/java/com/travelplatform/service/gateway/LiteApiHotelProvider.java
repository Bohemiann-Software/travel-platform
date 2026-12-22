package com.travelplatform.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.service.gateway.LiteApiModels.RatesResponse;
import com.travelplatform.service.gateway.LiteApiModels.StaticContent;
import com.travelplatform.service.gateway.LiteApiModels.StaticContentResponse;
import com.travelplatform.service.gateway.LiteApiModels.StaticHotel;
import com.travelplatform.service.gateway.LiteApiModels.StaticHotelsResponse;
import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Hotel offers from LiteAPI / Nuitée Connect (travel API research v1.0, §4).
 *
 * Facts the adapter is built around, all measured in the research activity:
 * the sandbox key goes into the {@code X-API-Key} header, {@code POST /hotels/rates}
 * accepts a city name so no hotel identifiers are needed first, the sandbox
 * allows about five requests per second and answers HTTP 429 above that, and
 * the returned {@code offerId} is short-lived, so it is passed to the booking
 * flow and never stored.
 *
 * Transient failures (HTTP 429, 5xx, and network I/O errors) are retried with
 * exponential backoff (honoring {@code Retry-After} on 429). Permanent 4xx
 * errors fail fast as {@link ProviderUnavailableException} without wasting
 * retries.
 */
@Slf4j
public class LiteApiHotelProvider implements HotelProvider {

    public static final String SOURCE = "LITEAPI";
    private static final long MAX_RETRY_AFTER_MILLIS = 30_000L;

    private final RestClient restClient;
    private final HotelProperties properties;
    private final LiteApiMapper mapper;

    public LiteApiHotelProvider(RestClient restClient, HotelProperties properties, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.properties = properties;
        this.mapper = new LiteApiMapper(properties, objectMapper);
    }

    public LiteApiHotelProvider(RestClient restClient, HotelProperties properties) {
        this(restClient, properties, new ObjectMapper());
    }

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public List<HotelOffer> searchByCity(HotelSearchQuery query) {
        RatesResponse response = postRates(buildRequest(query, null));
        return mapper.cheapestPerHotel(mapper.mapOffers(response, query));
    }

    @Override
    public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
        RatesResponse response = postRates(buildRequest(query, List.of(externalId)));
        return mapper.mapOffers(response, query).stream()
                .filter(offer -> offer.externalId().equalsIgnoreCase(externalId))
                .toList();
    }

    @Override
    public Map<String, Set<String>> amenityCodesFor(Collection<String> externalIds) {
        if (externalIds == null || externalIds.isEmpty() || !mapper.hasFacilityMap()) {
            return Map.of();
        }
        List<String> ids = externalIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> !id.isBlank())
                .distinct()
                .toList();

        Map<String, Set<String>> codesByHotel = new LinkedHashMap<>();
        int batchSize = Math.max(1, properties.getFacilityBatchSize());
        for (int from = 0; from < ids.size(); from += batchSize) {
            List<String> batch = ids.subList(from, Math.min(from + batchSize, ids.size()));
            StaticHotelsResponse response = getStaticHotels(batch);
            if (response == null || response.data() == null) {
                continue;
            }
            for (StaticHotel hotel : response.data()) {
                if (hotel == null || hotel.id() == null) {
                    continue;
                }
                codesByHotel.put(hotel.id(), mapper.mapFacilities(hotel.facilityIds()));
            }
        }
        return codesByHotel;
    }

    /**
     * Description, photographs and nearby landmarks of one hotel, from the
     * provider's static content endpoint. A 404 is treated as absent content
     * rather than a provider outage.
     */
    @Override
    public Optional<HotelContent> contentFor(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return Optional.empty();
        }
        StaticContentResponse response;
        try {
            response = withRetry("GET /data/hotel", () -> restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/data/hotel")
                            .queryParam("hotelId", externalId)
                            .build())
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, clientResponse) ->
                            handleErrorStatus(clientResponse, true))
                    .body(StaticContentResponse.class));
        } catch (ContentNotFoundException ignored) {
            return Optional.empty();
        }

        if (response == null || response.data() == null) {
            return Optional.empty();
        }
        HotelContent content = mapper.toContent(response.data());
        return content.description() == null
                && content.images().isEmpty()
                && content.landmarks().isEmpty()
                && content.profile() == null
                ? Optional.empty()
                : Optional.of(content);
    }

    /** Visible for testing: maps a parsed provider response onto our model. */
    List<HotelOffer> mapOffers(RatesResponse response, HotelSearchQuery query) {
        return mapper.mapOffers(response, query);
    }

    /** Visible for testing: the provider's static content mapped onto ours. */
    HotelContent toContent(StaticContent data) {
        return mapper.toContent(data);
    }

    /** Visible for testing: facility ids to our amenity codes, unknown ids dropped. */
    Set<String> mapFacilities(List<Integer> facilityIds) {
        return mapper.mapFacilities(facilityIds);
    }

    /** Visible for testing: builds the POST /hotels/rates request payload. */
    Map<String, Object> buildRequest(HotelSearchQuery query, List<String> hotelIds) {
        Map<String, Object> body = new HashMap<>();
        if (hotelIds == null || hotelIds.isEmpty()) {
            body.put("cityName", query.city());
            if (query.countryCode() != null && !query.countryCode().isBlank()) {
                body.put("countryCode", query.countryCode());
            }
        } else {
            body.put("hotelIds", hotelIds);
        }
        body.put("checkin", query.checkIn().toString());
        body.put("checkout", query.checkOut().toString());
        body.put("occupancies", buildOccupancies(query.adults(), query.rooms()));
        body.put("currency", query.currency());
        body.put("guestNationality", properties.getGuestNationality());
        body.put("maxRatesPerHotel", hotelIds == null || hotelIds.isEmpty()
                ? properties.getMaxRatesPerHotel()
                : properties.getMaxRatesPerHotelDetail());
        return body;
    }

    static List<Map<String, Integer>> buildOccupancies(int adults, int rooms) {
        int safeRooms = Math.max(rooms, 1);
        int safeAdults = Math.max(adults, 1);
        int base = safeAdults / safeRooms;
        int remainder = safeAdults % safeRooms;
        List<Map<String, Integer>> occupancies = new ArrayList<>(safeRooms);
        for (int i = 0; i < safeRooms; i++) {
            int roomAdults = Math.max(1, base + (i < remainder ? 1 : 0));
            occupancies.add(Map.of("adults", roomAdults));
        }
        return occupancies;
    }

    private StaticHotelsResponse getStaticHotels(List<String> hotelIds) {
        return withRetry("GET /data/hotels", () -> restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/data/hotels")
                        .queryParam("hotelIds", String.join(",", hotelIds))
                        .build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) ->
                        handleErrorStatus(clientResponse, false))
                .body(StaticHotelsResponse.class));
    }

    private RatesResponse postRates(Map<String, Object> body) {
        RatesResponse response = withRetry("POST /hotels/rates", () -> restClient.post()
                .uri("/hotels/rates")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) ->
                        handleErrorStatus(clientResponse, false))
                .body(RatesResponse.class));
        return response == null ? new RatesResponse(List.of(), List.of(), null) : response;
    }

    private void handleErrorStatus(ClientHttpResponse response, boolean allowNotFound) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        if (allowNotFound && status.value() == HttpStatus.NOT_FOUND.value()) {
            throw new ContentNotFoundException();
        }
        if (status.value() == HttpStatus.TOO_MANY_REQUESTS.value() || status.is5xxServerError()) {
            Long retryAfterMillis = parseRetryAfterMillis(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
            throw new RetryableProviderException("LiteAPI answered " + status, retryAfterMillis);
        }
        throw new ProviderUnavailableException("LiteAPI rejected request with " + status);
    }

    private static Long parseRetryAfterMillis(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(headerValue.trim());
            if (seconds < 0) {
                return null;
            }
            return Math.min(seconds * 1000L, MAX_RETRY_AFTER_MILLIS);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private <T> T withRetry(String what, Supplier<T> call) {
        int attempts = Math.max(1, properties.getMaxAttempts());
        RuntimeException lastFailure = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return call.get();
            } catch (RetryableProviderException cause) {
                lastFailure = cause;
                if (attempt < attempts) {
                    long delayMillis = computeBackoffMillis(attempt, cause.retryAfterMillis());
                    log.warn("LiteAPI {} attempt {} of {} failed ({}), retrying in {} ms",
                            what, attempt, attempts, cause.getMessage(), delayMillis);
                    sleep(delayMillis);
                }
            } catch (ResourceAccessException cause) {
                lastFailure = cause;
                if (attempt < attempts) {
                    long delayMillis = computeBackoffMillis(attempt, null);
                    log.warn("LiteAPI {} attempt {} of {} failed ({}), retrying in {} ms",
                            what, attempt, attempts, cause.getMessage(), delayMillis);
                    sleep(delayMillis);
                }
            } catch (RestClientException cause) {
                throw new ProviderUnavailableException("LiteAPI " + what + " failed: " + cause.getMessage(), cause);
            }
        }
        throw new ProviderUnavailableException(
                "LiteAPI " + what + " failed after " + attempts + " attempts", lastFailure);
    }

    private long computeBackoffMillis(int attempt, Long retryAfterMillis) {
        long base = Math.max(0, properties.getRetryBackoffMillis());
        long exponential = base * (1L << Math.min(attempt - 1, 10));
        long delay = retryAfterMillis == null ? exponential : Math.max(exponential, retryAfterMillis);
        return Math.min(delay, MAX_RETRY_AFTER_MILLIS);
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ProviderUnavailableException("LiteAPI retry was interrupted", interrupted);
        }
    }

    /** Thrown inside the RestClient status handler for retryable 429/5xx responses. */
    private static class RetryableProviderException extends RuntimeException {
        private final Long retryAfterMillis;

        RetryableProviderException(String message, Long retryAfterMillis) {
            super(message);
            this.retryAfterMillis = retryAfterMillis;
        }

        Long retryAfterMillis() {
            return retryAfterMillis;
        }
    }

    /** Thrown when GET /data/hotel answers 404 so contentFor returns Optional.empty(). */
    private static class ContentNotFoundException extends RuntimeException {
    }
}

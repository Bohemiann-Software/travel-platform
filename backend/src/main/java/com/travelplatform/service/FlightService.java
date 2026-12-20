package com.travelplatform.service;

import com.travelplatform.config.FlightProperties;
import com.travelplatform.dto.request.DepartureTimeBand;
import com.travelplatform.dto.request.FlightSearchRequest;
import com.travelplatform.dto.request.FlightSortOption;
import com.travelplatform.dto.response.AirlineFacetResponse;
import com.travelplatform.dto.response.FlightFacetsResponse;
import com.travelplatform.dto.response.FlightHighlightResponse;
import com.travelplatform.dto.response.FlightHighlightsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.dto.response.FlightSearchResponse;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.FlightMapper;
import com.travelplatform.service.gateway.FlightProvider;
import com.travelplatform.service.gateway.MockFlightProvider;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import com.travelplatform.service.gateway.model.FlightConditions;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Flight search, filtering, sorting and offer detail (FR-07 to FR-10, UC-03).
 *
 * The provider only answers "which offers exist for this route, date, cabin and number of
 * adults". Filters, sorting, paging and the numbers of the filter panel are applied here,
 * so the real provider and the mock behave identically. The airline filter and the airline
 * counts use the carrier shown on the row (marketing carrier of the first outbound segment).
 *
 * Two provider-related rules live here, as in the hotel service: identical searches are
 * served from a short-lived in-memory cache, which keeps the demo inside the provider's
 * rate limit (NFR-06), and when the provider cannot answer the sample data is served with
 * {@code fallbackData} set instead of failing the request (NFR-08).
 */
@Slf4j
@Service
public class FlightService {

    private static final int CACHE_PRUNE_THRESHOLD = 200;

    private final FlightProvider provider;
    private final MockFlightProvider fallbackProvider;
    private final FlightMapper mapper;
    private final FlightProperties properties;
    private final Clock clock;
    private final Map<String, CachedOffers> cache = new ConcurrentHashMap<>();

    @Autowired
    public FlightService(FlightProvider provider,
                         MockFlightProvider fallbackProvider,
                         FlightMapper mapper,
                         FlightProperties properties) {
        this(provider, fallbackProvider, mapper, properties, Clock.systemUTC());
    }

    /** Visible for testing, so the cache window can be controlled. */
    FlightService(FlightProvider provider,
                  MockFlightProvider fallbackProvider,
                  FlightMapper mapper,
                  FlightProperties properties,
                  Clock clock) {
        this.provider = provider;
        this.fallbackProvider = fallbackProvider;
        this.mapper = mapper;
        this.properties = properties;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ search

    public FlightSearchResponse search(FlightSearchRequest request) {
        FlightSearchCriteria criteria = new FlightSearchCriteria(
                request.getOrigin(), request.getDestination(), request.getDepartureDate(),
                request.getReturnDate(), request.getAdults(), request.getChildren(), request.getInfants(),
                request.getCabinClass());
        ProviderResult result = offersFor(criteria);

        List<Candidate> all = result.offers().stream()
                .map(offer -> toCandidate(offer, criteria.passengerCount()))
                .toList();
        List<Candidate> matching = all.stream().filter(candidate -> matches(candidate, request)).toList();
        List<Candidate> sorted = sort(matching, request.getSort());

        int size = request.getSize();
        int page = request.getPage();
        int from = (int) Math.min((long) page * size, sorted.size());
        int to = Math.min(from + size, sorted.size());
        List<FlightOfferResponse> content = sorted.subList(from, to).stream()
                .map(candidate -> mapper.toOfferResponse(candidate.offer(), criteria.passengerCount()))
                .toList();

        String dataSource = result.offers().isEmpty() ? null : result.offers().get(0).provider();
        return new FlightSearchResponse(
                content,
                page,
                size,
                sorted.size(),
                (int) Math.ceil(sorted.size() / (double) size),
                all.size(),
                properties.getCurrency(),
                dataSource,
                result.fallbackData(),
                result.fetchedAt(),
                highlights(matching),
                facets(all));
    }

    /**
     * One offer, asked from the provider so that its price and availability are current. The
     * sample data answers instead when the provider cannot, which only knows sample offers.
     *
     * @throws ResourceNotFoundException when the offer is unknown or has expired
     * @throws BadRequestException when the passenger mix is not allowed (see
     *         {@link FlightSearchCriteria#validatePassengers})
     */
    public FlightOfferResponse getOffer(String offerId, int adults, int children, int infants) {
        FlightSearchCriteria.validatePassengers(adults, children, infants);
        Optional<FlightOffer> offer;
        try {
            offer = provider.getOffer(offerId);
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Flight provider unavailable for offer {}, trying the sample data: {}",
                    offerId, unavailable.getMessage());
            offer = fallbackProvider.getOffer(offerId);
        }
        return offer
                .map(found -> mapper.toOfferResponse(found, adults + children + infants))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "The flight offer was not found or is no longer available"));
    }

    /**
     * The fare conditions of one offer, asked from the provider (the sample data answers when the provider is
     * down). Empty when the offer is unknown or nobody can tell: a booking is still possible without them.
     */
    public Optional<FlightConditions> findConditions(String offerId) {
        Optional<FlightOffer> offer;
        try {
            offer = provider.getOffer(offerId);
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Flight provider unavailable for offer {}, trying the sample data: {}",
                    offerId, unavailable.getMessage());
            offer = fallbackProvider.getOffer(offerId);
        }
        return offer.map(FlightOffer::conditions);
    }

    // ------------------------------------------------------------ provider call

    /** Cache first, then the provider, then the sample data. */
    private ProviderResult offersFor(FlightSearchCriteria criteria) {
        String key = cacheKey(criteria);
        Instant now = clock.instant();

        CachedOffers cached = cache.get(key);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return new ProviderResult(cached.offers(), cached.fallbackData(), cached.fetchedAt());
        }

        ProviderResult result;
        try {
            result = new ProviderResult(provider.search(criteria), false, now);
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Flight provider unavailable, serving sample data: {}", unavailable.getMessage());
            result = new ProviderResult(fallbackProvider.search(criteria), true, now);
        }

        long ttlMinutes = properties.getCacheTtlMinutes();
        if (ttlMinutes > 0 && !result.offers().isEmpty()) {
            if (cache.size() >= CACHE_PRUNE_THRESHOLD) {
                cache.values().removeIf(entry -> !entry.expiresAt().isAfter(now));
            }
            cache.put(key, new CachedOffers(result.offers(), now.plusSeconds(ttlMinutes * 60),
                    result.fallbackData(), now));
        }
        return result;
    }

    private static String cacheKey(FlightSearchCriteria criteria) {
        return String.join("|", criteria.origin(), criteria.destination(),
                String.valueOf(criteria.departureDate()), String.valueOf(criteria.returnDate()),
                String.valueOf(criteria.adults()), String.valueOf(criteria.children()),
                String.valueOf(criteria.infants()), criteria.cabinClass().name());
    }

    // ----------------------------------------------------------------- filters

    private Candidate toCandidate(FlightOffer offer, int passengers) {
        LocalTime departureTime = mapper.firstDepartureLocal(offer).toLocalTime();
        return new Candidate(offer, mapper.pricePerPassenger(offer, passengers),
                mapper.totalDuration(offer).toMinutes(), mapper.maxStops(offer), departureTime,
                mapper.carrierCode(offer).toUpperCase(Locale.ROOT), mapper.carrierName(offer));
    }

    private boolean matches(Candidate candidate, FlightSearchRequest request) {
        if (request.getMaxStops() != null && candidate.stops() > request.getMaxStops()) {
            return false;
        }
        Set<String> airlines = normalizedAirlines(request);
        if (!airlines.isEmpty()
                && !airlines.contains(candidate.carrierCode())) {
            return false;
        }
        if (request.getMinPrice() != null && candidate.pricePerPassenger().compareTo(request.getMinPrice()) < 0) {
            return false;
        }
        if (request.getMaxPrice() != null && candidate.pricePerPassenger().compareTo(request.getMaxPrice()) > 0) {
            return false;
        }
        List<DepartureTimeBand> bands = request.getDepartureTimes();
        if (bands != null && !bands.isEmpty()
                && bands.stream().noneMatch(band -> band.contains(candidate.departureTime()))) {
            return false;
        }
        return !request.isCheckedBagIncluded() || hasCheckedBag(candidate.offer());
    }

    private static boolean hasCheckedBag(FlightOffer offer) {
        return offer.conditions() != null && offer.conditions().checkedBags() >= 1;
    }

    private static Set<String> normalizedAirlines(FlightSearchRequest request) {
        Set<String> codes = new HashSet<>();
        if (request.getAirlines() != null) {
            for (String code : request.getAirlines()) {
                if (code != null && !code.isBlank()) {
                    codes.add(code.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        return codes;
    }

    // ----------------------------------------------------------------- sorting

    private static final Comparator<Candidate> BY_PRICE = Comparator.comparing(Candidate::pricePerPassenger);
    private static final Comparator<Candidate> BY_DURATION = Comparator.comparingLong(Candidate::durationMinutes);
    private static final Comparator<Candidate> BY_DEPARTURE = Comparator.comparing(
            candidate -> candidate.offer().slices().get(0).segments().get(0).departingAt());

    private List<Candidate> sort(List<Candidate> candidates, FlightSortOption option) {
        FlightSortOption sort = option == null ? FlightSortOption.PRICE_ASC : option;
        Comparator<Candidate> comparator = switch (sort) {
            case PRICE_ASC -> BY_PRICE.thenComparing(BY_DURATION).thenComparing(BY_DEPARTURE);
            case DURATION_ASC -> BY_DURATION.thenComparing(BY_PRICE).thenComparing(BY_DEPARTURE);
            case DEPARTURE_ASC -> BY_DEPARTURE.thenComparing(BY_PRICE);
            case BEST_VALUE -> bestValueComparator(candidates);
        };
        return candidates.stream().sorted(comparator).toList();
    }

    /**
     * Price and travel time weighed equally, each scaled from 0 (best of this list) to 1 (worst
     * of this list), so a result that is both cheap and quick comes first. Ties go to the price.
     */
    private Comparator<Candidate> bestValueComparator(List<Candidate> candidates) {
        if (candidates.isEmpty()) {
            return BY_PRICE;
        }
        double minPrice = candidates.stream().mapToDouble(c -> c.pricePerPassenger().doubleValue()).min().orElse(0);
        double maxPrice = candidates.stream().mapToDouble(c -> c.pricePerPassenger().doubleValue()).max().orElse(0);
        long minMinutes = candidates.stream().mapToLong(Candidate::durationMinutes).min().orElse(0);
        long maxMinutes = candidates.stream().mapToLong(Candidate::durationMinutes).max().orElse(0);
        return Comparator.<Candidate>comparingDouble(candidate ->
                        0.5 * scale(candidate.pricePerPassenger().doubleValue(), minPrice, maxPrice)
                                + 0.5 * scale(candidate.durationMinutes(), minMinutes, maxMinutes))
                .thenComparing(BY_PRICE)
                .thenComparing(BY_DURATION);
    }

    private static double scale(double value, double min, double max) {
        return max <= min ? 0 : (value - min) / (max - min);
    }

    // ------------------------------------------------------ highlights, facets

    private FlightHighlightsResponse highlights(List<Candidate> matching) {
        if (matching.isEmpty()) {
            return new FlightHighlightsResponse(null, null, null);
        }
        return new FlightHighlightsResponse(
                highlight(sort(matching, FlightSortOption.PRICE_ASC).get(0)),
                highlight(sort(matching, FlightSortOption.DURATION_ASC).get(0)),
                highlight(sort(matching, FlightSortOption.BEST_VALUE).get(0)));
    }

    private static FlightHighlightResponse highlight(Candidate candidate) {
        return new FlightHighlightResponse(candidate.offer().offerId(), candidate.pricePerPassenger(),
                candidate.durationMinutes());
    }

    private FlightFacetsResponse facets(List<Candidate> all) {
        int direct = (int) all.stream().filter(candidate -> candidate.stops() == 0).count();
        int oneStop = (int) all.stream().filter(candidate -> candidate.stops() == 1).count();
        int twoOrMore = (int) all.stream().filter(candidate -> candidate.stops() >= 2).count();

        Map<String, List<Candidate>> byAirline = new LinkedHashMap<>();
        for (Candidate candidate : all) {
            byAirline.computeIfAbsent(candidate.carrierCode(), code -> new java.util.ArrayList<>()).add(candidate);
        }
        List<AirlineFacetResponse> airlines = byAirline.entrySet().stream()
                .map(entry -> new AirlineFacetResponse(
                        entry.getKey(),
                        entry.getValue().get(0).carrierName(),
                        entry.getValue().size(),
                        entry.getValue().stream().map(Candidate::pricePerPassenger)
                                .min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO)))
                .sorted(Comparator.comparing(AirlineFacetResponse::cheapestPricePerPassenger)
                        .thenComparing(AirlineFacetResponse::name))
                .toList();

        BigDecimal minPrice = all.stream().map(Candidate::pricePerPassenger).min(Comparator.naturalOrder()).orElse(null);
        BigDecimal maxPrice = all.stream().map(Candidate::pricePerPassenger).max(Comparator.naturalOrder()).orElse(null);
        return new FlightFacetsResponse(direct, oneStop, twoOrMore, airlines, minPrice, maxPrice);
    }

    // ----------------------------------------------------------------- records

    private record Candidate(FlightOffer offer, BigDecimal pricePerPassenger, long durationMinutes,
                             int stops, LocalTime departureTime, String carrierCode, String carrierName) {
    }

    private record ProviderResult(List<FlightOffer> offers, boolean fallbackData, Instant fetchedAt) {
    }

    private record CachedOffers(List<FlightOffer> offers, Instant expiresAt, boolean fallbackData,
                                Instant fetchedAt) {
    }
}

package com.travelplatform.service;

import com.travelplatform.config.HotelProperties;
import com.travelplatform.dto.request.HotelSearchRequest;
import com.travelplatform.dto.request.HotelSortOption;
import com.travelplatform.dto.response.HotelDetailResponse;
import com.travelplatform.dto.response.HotelOfferResponse;
import com.travelplatform.dto.response.HotelSearchResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.HotelMapper;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.service.gateway.HotelProvider;
import com.travelplatform.service.gateway.MockHotelProvider;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hotel search, filtering, comparison and detail (FR-12 to FR-15, UC-06).
 *
 * The provider only answers "which hotels are available in this city for these
 * dates". Everything the user can change afterwards — filters, sorting, paging,
 * price levels — happens here, so the behaviour cannot differ between the real
 * provider and the mock.
 *
 * Two provider-related rules live here as well:
 * identical searches are served from a short-lived in-memory cache, which also
 * protects the sandbox quota (5 requests per second), and a provider failure
 * falls back to the seeded data with {@code fallbackData} set, instead of
 * failing the request (FR-11).
 */
@Slf4j
@Service
public class HotelService {

    private final HotelProvider provider;
    private final MockHotelProvider fallbackProvider;
    private final HotelRepository hotelRepository;
    private final AmenityRepository amenityRepository;
    private final HotelMapper hotelMapper;
    private final HotelPriceLevelCalculator priceLevelCalculator;
    private final HotelProperties properties;
    private final Clock clock;
    private final Map<String, CachedOffers> cache = new ConcurrentHashMap<>();

    @Autowired
    public HotelService(HotelProvider provider,
                        MockHotelProvider fallbackProvider,
                        HotelRepository hotelRepository,
                        AmenityRepository amenityRepository,
                        HotelMapper hotelMapper,
                        HotelPriceLevelCalculator priceLevelCalculator,
                        HotelProperties properties) {
        this(provider, fallbackProvider, hotelRepository, amenityRepository, hotelMapper,
                priceLevelCalculator, properties, Clock.systemUTC());
    }

    /** Visible for testing, so the cache window can be controlled. */
    HotelService(HotelProvider provider,
                 MockHotelProvider fallbackProvider,
                 HotelRepository hotelRepository,
                 AmenityRepository amenityRepository,
                 HotelMapper hotelMapper,
                 HotelPriceLevelCalculator priceLevelCalculator,
                 HotelProperties properties,
                 Clock clock) {
        this.provider = provider;
        this.fallbackProvider = fallbackProvider;
        this.hotelRepository = hotelRepository;
        this.amenityRepository = amenityRepository;
        this.hotelMapper = hotelMapper;
        this.priceLevelCalculator = priceLevelCalculator;
        this.properties = properties;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ search

    @Transactional(readOnly = true)
    public HotelSearchResponse search(HotelSearchRequest request) {
        HotelSearchQuery query = toQuery(request);
        ProviderResult result = offersFor(query);
        long nights = query.nights();

        List<HotelOffer> filtered = result.offers().stream()
                .filter(offer -> matchesPrice(offer, request, nights))
                .filter(offer -> matchesStars(offer, request))
                .filter(offer -> matchesAmenities(offer, request))
                .filter(offer -> matchesBoardType(offer, request))
                .toList();

        Map<String, Hotel> storedByExternalId = storedHotels(filtered);
        Map<String, RatingResponse> ratings = ourRatings(filtered, storedByExternalId);

        List<HotelOffer> rated = filtered.stream()
                .filter(offer -> matchesRating(offer, request, ratings))
                .toList();

        List<Short> priceLevels = priceLevelCalculator.levels(
                rated.stream().map(offer -> offer.room().nightlyAmount(nights)).toList());

        List<HotelSummaryResponse> summaries = new ArrayList<>(rated.size());
        for (int index = 0; index < rated.size(); index++) {
            HotelOffer offer = rated.get(index);
            Hotel stored = storedByExternalId.get(offer.externalId());
            summaries.add(hotelMapper.toSummaryResponse(
                    offer,
                    stored == null ? null : stored.getId(),
                    priceLevels.get(index),
                    ratings.get(offer.externalId()),
                    nights));
        }

        summaries.sort(comparator(request.getSort()));
        return page(summaries, request, nights, result.fallbackData());
    }

    // ------------------------------------------------------------------ detail

    @Transactional(readOnly = true)
    public HotelDetailResponse getDetail(String source,
                                         String externalId,
                                         LocalDate checkIn,
                                         LocalDate checkOut,
                                         int adults,
                                         int rooms,
                                         String currency) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new BadRequestException("Check-out must be after check-in");
        }
        HotelSearchQuery query = new HotelSearchQuery(null, null, checkIn, checkOut,
                Math.max(adults, 1), Math.max(rooms, 1), currencyOrDefault(currency));

        boolean fallbackData = false;
        List<HotelOffer> offers;
        try {
            offers = provider.findRoomOffers(externalId, query);
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Hotel provider {} unavailable for hotel {}, serving seeded data: {}",
                    provider.source(), externalId, unavailable.getMessage());
            offers = fallbackProvider.findRoomOffers(externalId, query);
            fallbackData = true;
        }

        if (offers.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No room option is available for hotel " + externalId + " on these dates");
        }

        long nights = query.nights();
        List<HotelOfferResponse> roomResponses = offers.stream()
                .map(offer -> hotelMapper.toOfferResponse(offer.room(), nights))
                .sorted(Comparator.comparing(HotelOfferResponse::getTotalAmount,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        HotelOffer first = offers.get(0);
        Optional<Hotel> stored = hotelRepository.findBySourceAndExternalId(
                source == null ? first.source() : source, externalId);

        return hotelMapper.toDetailResponse(
                first,
                stored.map(Hotel::getId).orElse(null),
                ratingFor(stored.orElse(null)),
                roomResponses,
                nights,
                fallbackData);
    }

    /** A hotel we already store locally, used by the modules that only need the record. */
    @Transactional(readOnly = true)
    public HotelSummaryResponse getStoredHotel(Long id) {
        Hotel hotel = hotelRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + id));
        return hotelMapper.toSummaryResponse(hotel, ratingFor(hotel));
    }

    /**
     * Writes the hotel record if it is not stored yet and returns it.
     *
     * A hotel exists locally only once it is really needed: on a booking, a
     * review or a package that uses it (ER v1.3, decision 2). This is the entry
     * point for those modules — the booking API needs {@code hotels.id} for a
     * {@code HOTEL} booking.
     */
    @Transactional
    public Hotel ensureStored(HotelOffer offer, Short priceLevel) {
        Objects.requireNonNull(offer, "offer");
        return hotelRepository.findBySourceAndExternalId(offer.source(), offer.externalId())
                .orElseGet(() -> hotelRepository.save(Hotel.builder()
                        .source(offer.source())
                        .externalId(offer.externalId())
                        .name(offer.name())
                        .city(offer.city() == null ? "" : offer.city())
                        .country(offer.country() == null ? "" : offer.country())
                        .address(offer.address())
                        .stars(offer.stars())
                        .priceLevel(priceLevel)
                        .mainPhotoUrl(offer.mainPhotoUrl())
                        .thumbnailUrl(offer.thumbnailUrl())
                        .amenities(resolveAmenities(offer.amenityCodes()))
                        .build()));
    }

    // ------------------------------------------------------------------ internals

    private HotelSearchQuery toQuery(HotelSearchRequest request) {
        if (request.getCheckIn() == null || request.getCheckOut() == null
                || !request.getCheckOut().isAfter(request.getCheckIn())) {
            throw new BadRequestException("Check-out must be after check-in");
        }
        return new HotelSearchQuery(
                request.getCity(),
                request.getCountryCode(),
                request.getCheckIn(),
                request.getCheckOut(),
                request.getAdults(),
                request.getRooms(),
                currencyOrDefault(request.getCurrency()));
    }

    private String currencyOrDefault(String currency) {
        return currency == null || currency.isBlank()
                ? properties.getDefaultCurrency()
                : currency.toUpperCase(Locale.ROOT);
    }

    /** Cache first, then the provider, then the seeded fallback. */
    private ProviderResult offersFor(HotelSearchQuery query) {
        String key = query.cacheKey();
        Instant now = clock.instant();

        CachedOffers cached = cache.get(key);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return new ProviderResult(cached.offers(), cached.fallbackData());
        }

        ProviderResult result;
        try {
            result = new ProviderResult(provider.searchByCity(query), false);
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Hotel provider {} unavailable, serving seeded data: {}",
                    provider.source(), unavailable.getMessage());
            result = new ProviderResult(fallbackProvider.searchByCity(query), true);
        }

        long ttlMinutes = properties.getCacheTtlMinutes();
        if (ttlMinutes > 0 && !result.offers().isEmpty()) {
            cache.put(key, new CachedOffers(result.offers(), now.plusSeconds(ttlMinutes * 60),
                    result.fallbackData()));
        }
        return result;
    }

    private boolean matchesPrice(HotelOffer offer, HotelSearchRequest request, long nights) {
        BigDecimal nightly = offer.room() == null ? null : offer.room().nightlyAmount(nights);
        if (nightly == null) {
            return false;
        }
        if (request.getMinPrice() != null && nightly.compareTo(request.getMinPrice()) < 0) {
            return false;
        }
        return request.getMaxPrice() == null || nightly.compareTo(request.getMaxPrice()) <= 0;
    }

    private boolean matchesStars(HotelOffer offer, HotelSearchRequest request) {
        List<Short> wanted = request.getStars();
        if (wanted == null || wanted.isEmpty()) {
            return true;
        }
        return offer.stars() != null && wanted.contains(offer.stars());
    }

    private boolean matchesAmenities(HotelOffer offer, HotelSearchRequest request) {
        List<String> wanted = request.getAmenities();
        if (wanted == null || wanted.isEmpty()) {
            return true;
        }
        Set<String> available = offer.amenityCodes() == null
                ? Set.of()
                : offer.amenityCodes().stream()
                        .map(code -> code.toUpperCase(Locale.ROOT))
                        .collect(java.util.stream.Collectors.toSet());
        return wanted.stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .allMatch(available::contains);
    }

    private boolean matchesBoardType(HotelOffer offer, HotelSearchRequest request) {
        if (request.getBoardType() == null) {
            return true;
        }
        return offer.room() != null && request.getBoardType() == offer.room().boardType();
    }

    /**
     * Our own average is the rating we own, but the reviews module (WBS-12.1)
     * is not implemented yet. Until it is, a rating filter falls back to the
     * provider's score converted from its ten point scale, so the filter is
     * useful instead of dropping every hotel. The two values stay separate
     * fields in the response, so nothing is presented as ours that is not.
     */
    private boolean matchesRating(HotelOffer offer, HotelSearchRequest request,
                                  Map<String, RatingResponse> ratings) {
        Double minRating = request.getMinRating();
        if (minRating == null) {
            return true;
        }
        RatingResponse ourRating = ratings.get(offer.externalId());
        if (ourRating != null && ourRating.getAverage() != null) {
            return ourRating.getAverage() >= minRating;
        }
        return offer.providerRating() != null && (offer.providerRating() / 2.0) >= minRating;
    }

    private Map<String, Hotel> storedHotels(List<HotelOffer> offers) {
        Map<String, Hotel> stored = new java.util.HashMap<>();
        for (HotelOffer offer : offers) {
            hotelRepository.findBySourceAndExternalId(offer.source(), offer.externalId())
                    .ifPresent(hotel -> stored.put(offer.externalId(), hotel));
        }
        return stored;
    }

    /**
     * Average of our own published reviews per hotel. The reviews table arrives
     * with WBS-12.1 (Berkay); until then every hotel reports no ratings, which
     * is the truth rather than a placeholder number.
     */
    private Map<String, RatingResponse> ourRatings(List<HotelOffer> offers, Map<String, Hotel> stored) {
        Map<String, RatingResponse> ratings = new java.util.HashMap<>();
        for (HotelOffer offer : offers) {
            ratings.put(offer.externalId(), ratingFor(stored.get(offer.externalId())));
        }
        return ratings;
    }

    private RatingResponse ratingFor(Hotel hotel) {
        // WBS-12.1 replaces this with an aggregate over the reviews of this hotel.
        return RatingResponse.builder().average(null).count(0).build();
    }

    private Set<Amenity> resolveAmenities(Set<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return new HashSet<>();
        }
        List<String> normalized = codes.stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        // codes with no match in the seeded reference list are ignored (ER v1.3)
        return new LinkedHashSet<>(amenityRepository.findByCodeIn(normalized));
    }

    private Comparator<HotelSummaryResponse> comparator(HotelSortOption sort) {
        HotelSortOption option = sort == null ? HotelSortOption.PRICE_ASC : sort;
        Comparator<HotelSummaryResponse> byNightly = Comparator.comparing(
                summary -> summary.getOffer() == null ? null : summary.getOffer().getNightlyAmount(),
                Comparator.nullsLast(Comparator.naturalOrder()));

        return switch (option) {
            case PRICE_ASC -> byNightly;
            case PRICE_DESC -> byNightly.reversed();
            case RATING_DESC -> Comparator
                    .comparing((HotelSummaryResponse summary) ->
                                    summary.getOurRating() == null ? null : summary.getOurRating().getAverage(),
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(summary -> summary.getProviderRating(),
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(byNightly);
            case STARS_DESC -> Comparator
                    .comparing(HotelSummaryResponse::getStars, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(byNightly);
            case NAME_ASC -> Comparator
                    .comparing(HotelSummaryResponse::getName,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(byNightly);
        };
    }

    private HotelSearchResponse page(List<HotelSummaryResponse> summaries,
                                     HotelSearchRequest request,
                                     long nights,
                                     boolean fallbackData) {
        int size = Math.min(Math.max(request.getSize(), 1), properties.getMaxPageSize());
        int page = Math.max(request.getPage(), 0);
        int from = Math.min(page * size, summaries.size());
        int to = Math.min(from + size, summaries.size());
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) summaries.size() / size);

        return HotelSearchResponse.builder()
                .content(summaries.subList(from, to))
                .page(page)
                .size(size)
                .totalElements(summaries.size())
                .totalPages(totalPages)
                .nights(nights)
                .fallbackData(fallbackData)
                .build();
    }

    private record ProviderResult(List<HotelOffer> offers, boolean fallbackData) {
    }

    private record CachedOffers(List<HotelOffer> offers, Instant expiresAt, boolean fallbackData) {
    }
}

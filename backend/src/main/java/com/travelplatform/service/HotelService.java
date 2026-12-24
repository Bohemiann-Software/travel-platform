package com.travelplatform.service;

import com.travelplatform.service.gateway.model.HotelContent;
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
import com.travelplatform.entity.ReviewStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.HotelMapper;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.ReviewRepository;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Hotel search, filtering, comparison and detail (FR-10 to FR-12, UC-06).
 *
 * The provider only answers "which hotels are available in this city for these
 * dates". Everything the user can change afterwards — filters, sorting, paging,
 * price levels — happens here, so the behaviour cannot differ between the real
 * provider and the mock.
 *
 * Three provider-related rules live here as well:
 * identical searches are served from a short-lived in-memory cache, which also
 * protects the sandbox quota (5 requests per second); a provider failure falls
 * back to the seeded data with {@code fallbackData} set instead of failing the
 * request (FR-13); and amenities are looked up only when they are needed,
 * because some providers serve them from a second endpoint — for a page without
 * an amenity filter that is one extra call for the twenty hotels on the page,
 * and for a filtered search it is one call per batch of hotels.
 */
@Slf4j
@Service
public class HotelService {

    private final HotelProvider provider;
    private final MockHotelProvider fallbackProvider;
    private final HotelRepository hotelRepository;
    private final AmenityRepository amenityRepository;
    private final ReviewRepository reviewRepository;
    private final HotelMapper hotelMapper;
    private final HotelPriceLevelCalculator priceLevelCalculator;
    private final HotelProperties properties;
    private final Clock clock;
    private final Map<String, CachedOffers> cache = new ConcurrentHashMap<>();

    /**
     * Descriptive content does not depend on the stay, so it is cached on its
     * own key and survives a change of dates on the detail page.
     */
    private final Map<String, CachedContent> contentCache = new ConcurrentHashMap<>();

    @Autowired
    public HotelService(HotelProvider provider,
                        MockHotelProvider fallbackProvider,
                        HotelRepository hotelRepository,
                        AmenityRepository amenityRepository,
                        ReviewRepository reviewRepository,
                        HotelMapper hotelMapper,
                        HotelPriceLevelCalculator priceLevelCalculator,
                        HotelProperties properties) {
        this(provider, fallbackProvider, hotelRepository, amenityRepository, reviewRepository, hotelMapper,
                priceLevelCalculator, properties, Clock.systemUTC());
    }

    /** Visible for testing, so the cache window can be controlled. */
    HotelService(HotelProvider provider,
                 MockHotelProvider fallbackProvider,
                 HotelRepository hotelRepository,
                 AmenityRepository amenityRepository,
                 ReviewRepository reviewRepository,
                 HotelMapper hotelMapper,
                 HotelPriceLevelCalculator priceLevelCalculator,
                 HotelProperties properties,
                 Clock clock) {
        this.provider = provider;
        this.fallbackProvider = fallbackProvider;
        this.hotelRepository = hotelRepository;
        this.amenityRepository = amenityRepository;
        this.reviewRepository = reviewRepository;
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

        List<HotelOffer> candidates = result.offers().stream()
                .filter(offer -> matchesPrice(offer, request, nights))
                .filter(offer -> matchesStars(offer, request))
                .filter(offer -> matchesBoardType(offer, request))
                .toList();

        // amenities are only fetched for the whole result set when they are filtered on
        Map<String, Set<String>> amenities = new HashMap<>();
        List<String> wantedAmenities = normalizedAmenities(request);
        if (!wantedAmenities.isEmpty()) {
            amenities.putAll(amenitiesFor(candidates));
            candidates = candidates.stream()
                    .filter(offer -> hasAllAmenities(offer, wantedAmenities, amenities))
                    .toList();
        }

        Map<String, Hotel> storedByExternalId = storedHotels(candidates);
        Map<String, RatingResponse> ratings = ourRatings(candidates, storedByExternalId);

        List<HotelOffer> matching = candidates.stream()
                .filter(offer -> matchesRating(offer, request, ratings))
                .toList();

        Map<String, Short> priceLevels = priceLevels(matching, nights);

        List<HotelOffer> sorted = new ArrayList<>(matching);
        sorted.sort(comparator(request.getSort(), ratings, nights));

        int size = Math.min(Math.max(request.getSize(), 1), properties.getMaxPageSize());
        int page = Math.max(request.getPage(), 0);
        int from = Math.min(page * size, sorted.size());
        int to = Math.min(from + size, sorted.size());
        List<HotelOffer> pageOffers = sorted.subList(from, to);

        // without an amenity filter only the page needs amenities, which is one call
        List<HotelOffer> missingAmenities = pageOffers.stream()
                .filter(offer -> !amenities.containsKey(offer.externalId()))
                .toList();
        if (!missingAmenities.isEmpty()) {
            amenities.putAll(amenitiesFor(missingAmenities));
        }

        List<HotelSummaryResponse> content = new ArrayList<>(pageOffers.size());
        for (HotelOffer offer : pageOffers) {
            Hotel stored = storedByExternalId.get(offer.externalId());
            content.add(hotelMapper.toSummaryResponse(
                    offer,
                    stored == null ? null : stored.getId(),
                    priceLevels.get(offer.externalId()),
                    ratings.get(offer.externalId()),
                    amenities.getOrDefault(offer.externalId(), Set.of()),
                    nights));
        }

        return HotelSearchResponse.builder()
                .content(content)
                .page(page)
                .size(size)
                .totalElements(sorted.size())
                .totalPages(size == 0 ? 0 : (int) Math.ceil((double) sorted.size() / size))
                .nights(nights)
                .fallbackData(result.fallbackData())
                .build();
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
            Optional<CachedMatch> cached = cachedOfferFor(source, externalId, query);
            if (cached.isPresent()) {
                log.info("No live room offers for hotel {} on {}..{}; serving cached search offer",
                        externalId, checkIn, checkOut);
                offers = List.of(cached.get().offer());
                fallbackData = cached.get().fallbackData();
            }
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
                stored.orElse(null),
                ratingFor(stored.orElse(null)),
                amenitiesFor(List.of(first)).getOrDefault(first.externalId(), Set.of()),
                roomResponses,
                contentFor(externalId),
                nights,
                fallbackData);
    }

    /** The provider's room offers as they are now: no cache and no sample data, because this decides a price. */
    public List<HotelOffer> liveRoomOffers(String externalId, HotelSearchQuery query) {
        return provider.findRoomOffers(externalId, query);
    }

    /** A hotel we already store locally, used by the modules that only need the record. */
    @Transactional(readOnly = true)
    public HotelSummaryResponse getStoredHotel(Long id) {
        Hotel hotel = hotelRepository.findWithAmenitiesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + id));
        return hotelMapper.toSummaryResponse(hotel, ratingFor(hotel));
    }

    @Transactional(readOnly = true)
    public List<HotelSummaryResponse> listStoredHotels() {
        return hotelRepository.findAllByOrderByNameAsc().stream()
                .map(hotel -> hotelMapper.toSummaryResponse(hotel, ratingFor(hotel)))
                .toList();
    }

    @Transactional
    public HotelSummaryResponse storeSearchSelection(
            String source,
            String externalId,
            HotelSearchRequest request) {
        if (source == null || source.isBlank() || externalId == null || externalId.isBlank()) {
            throw new BadRequestException("Hotel source and external ID are required");
        }

        HotelSearchQuery query = toQuery(request);
        HotelOffer offer = offersFor(query).offers().stream()
                .filter(candidate -> candidate.source().equalsIgnoreCase(source.trim())
                        && candidate.externalId().equals(externalId.trim()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "The selected hotel is no longer available for these dates"));
        Short priceLevel = priceLevels(List.of(offer), query.nights()).get(offer.externalId());
        Hotel hotel = ensureStored(offer, priceLevel);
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
                .orElseGet(() -> {
                    Set<String> codes = offer.amenityCodes() == null || offer.amenityCodes().isEmpty()
                            ? amenitiesFor(List.of(offer)).getOrDefault(offer.externalId(), Set.of())
                            : offer.amenityCodes();
                    return hotelRepository.save(Hotel.builder()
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
                            .amenities(resolveAmenities(codes))
                            .build());
                });
    }

    /**
     * Writes the hotel record if it is not stored yet and returns it, from the
     * few facts a booking keeps about the hotel it was made for.
     *
     * The booking does not carry the provider offer, only what the traveller saw
     * (source, provider id, name, city), which is all the local record needs for
     * reviews and for "my bookings". Country, stars and photos are left empty and
     * stay with the provider.
     */
    @Transactional
    public Hotel ensureStored(String source, String externalId, String name, String city) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(externalId, "externalId");
        Objects.requireNonNull(name, "name");
        return hotelRepository.findBySourceAndExternalId(source, externalId)
                .orElseGet(() -> hotelRepository.save(Hotel.builder()
                        .source(source)
                        .externalId(externalId)
                        .name(name)
                        .city(city == null ? "" : city)
                        .country("")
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
            cache.put(key, new CachedOffers(query, result.offers(), now.plusSeconds(ttlMinutes * 60),
                    result.fallbackData()));
        }
        return result;
    }

    /**
     * Looks up a still-valid search offer for the same stay when a live detail
     * query returns no rates (or fails for a hotel not in the seeded fallback).
     */
    private Optional<CachedMatch> cachedOfferFor(String source, String externalId, HotelSearchQuery stay) {
        Instant now = clock.instant();
        for (CachedOffers cached : cache.values()) {
            if (!cached.expiresAt().isAfter(now)) {
                continue;
            }
            HotelSearchQuery q = cached.query();
            if (!Objects.equals(q.checkIn(), stay.checkIn())
                    || !Objects.equals(q.checkOut(), stay.checkOut())
                    || q.adults() != stay.adults()
                    || q.rooms() != stay.rooms()
                    || !Objects.equals(q.currency(), stay.currency())) {
                continue;
            }
            for (HotelOffer offer : cached.offers()) {
                if (offer.externalId() != null
                        && offer.externalId().equalsIgnoreCase(externalId)
                        && (source == null || source.isBlank() || offer.source().equalsIgnoreCase(source))) {
                    return Optional.of(new CachedMatch(offer, cached.fallbackData()));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Amenity codes per hotel: what the offer already carries, and for the rest
     * one lookup at the provider. A failure here only costs the amenity list, so
     * it is logged and the search still answers.
     */
    private Map<String, Set<String>> amenitiesFor(List<HotelOffer> offers) {
        Map<String, Set<String>> codes = new HashMap<>();
        List<String> missing = new ArrayList<>();

        for (HotelOffer offer : offers) {
            if (offer.amenityCodes() != null && !offer.amenityCodes().isEmpty()) {
                codes.put(offer.externalId(), offer.amenityCodes());
            } else {
                missing.add(offer.externalId());
            }
        }

        if (!missing.isEmpty()) {
            try {
                codes.putAll(provider.amenityCodesFor(missing));
            } catch (ProviderUnavailableException unavailable) {
                log.warn("Amenities could not be read from provider {}: {}",
                        provider.source(), unavailable.getMessage());
            }
        }
        return codes;
    }

    private List<String> normalizedAmenities(HotelSearchRequest request) {
        if (request.getAmenities() == null) {
            return List.of();
        }
        return request.getAmenities().stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .filter(code -> !code.isEmpty())
                .distinct()
                .toList();
    }

    private boolean hasAllAmenities(HotelOffer offer, List<String> wanted,
                                    Map<String, Set<String>> amenities) {
        Set<String> available = amenities.getOrDefault(offer.externalId(), Set.of()).stream()
                .map(code -> code.toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return available.containsAll(wanted);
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

    private boolean matchesBoardType(HotelOffer offer, HotelSearchRequest request) {
        if (request.getBoardType() == null) {
            return true;
        }
        return offer.room() != null && request.getBoardType() == offer.room().boardType();
    }

    /**
     * Our own average is the rating we own. A hotel that has no published
     * review yet falls back to the provider's score converted from its ten
     * point scale, so the filter is useful instead of dropping every hotel. The
     * two values stay separate fields in the response, so nothing is presented
     * as ours that is not.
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

    private Map<String, Short> priceLevels(List<HotelOffer> offers, long nights) {
        List<Short> levels = priceLevelCalculator.levels(
                offers.stream().map(offer -> offer.room().nightlyAmount(nights)).toList());
        Map<String, Short> byExternalId = new HashMap<>();
        for (int index = 0; index < offers.size(); index++) {
            byExternalId.put(offers.get(index).externalId(), levels.get(index));
        }
        return byExternalId;
    }

    private Map<String, Hotel> storedHotels(List<HotelOffer> offers) {
        Map<String, Hotel> stored = new HashMap<>();
        for (HotelOffer offer : offers) {
            hotelRepository.findBySourceAndExternalId(offer.source(), offer.externalId())
                    .ifPresent(hotel -> stored.put(offer.externalId(), hotel));
        }
        return stored;
    }

    /**
     * Average of our own published reviews per hotel (WBS-12.1), read for all
     * stored hotels of the result in one grouped query. A hotel that is not
     * stored locally cannot have a review, so it reports no rating.
     */
    private Map<String, RatingResponse> ourRatings(List<HotelOffer> offers, Map<String, Hotel> stored) {
        List<Long> storedIds = stored.values().stream().map(Hotel::getId).toList();
        Map<Long, RatingResponse> byHotelId = new HashMap<>();
        if (!storedIds.isEmpty()) {
            for (ReviewRepository.TargetRatingAggregate row
                    : reviewRepository.aggregatesForHotels(storedIds, ReviewStatus.PUBLISHED)) {
                byHotelId.put(row.getTargetId(), ReviewService.toRating(row));
            }
        }
        Map<String, RatingResponse> ratings = new HashMap<>();
        for (HotelOffer offer : offers) {
            Hotel hotel = stored.get(offer.externalId());
            ratings.put(offer.externalId(),
                    hotel == null ? noRating() : byHotelId.getOrDefault(hotel.getId(), noRating()));
        }
        return ratings;
    }

    private RatingResponse ratingFor(Hotel hotel) {
        if (hotel == null) {
            return noRating();
        }
        return ReviewService.toRating(reviewRepository.aggregateForHotel(hotel.getId(), ReviewStatus.PUBLISHED));
    }

    private static RatingResponse noRating() {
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

    private Comparator<HotelOffer> comparator(HotelSortOption sort,
                                              Map<String, RatingResponse> ratings,
                                              long nights) {
        HotelSortOption option = sort == null ? HotelSortOption.PRICE_ASC : sort;
        Comparator<HotelOffer> byNightly = Comparator.comparing(
                offer -> offer.room() == null ? null : offer.room().nightlyAmount(nights),
                Comparator.nullsLast(Comparator.naturalOrder()));

        return switch (option) {
            case PRICE_ASC -> byNightly;
            case PRICE_DESC -> byNightly.reversed();
            case RATING_DESC -> Comparator
                    .comparing((HotelOffer offer) -> {
                        RatingResponse rating = ratings.get(offer.externalId());
                        return rating == null ? null : rating.getAverage();
                    }, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(HotelOffer::providerRating,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(byNightly);
            case STARS_DESC -> Comparator
                    .comparing(HotelOffer::stars, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(byNightly);
            case NAME_ASC -> Comparator
                    .comparing(HotelOffer::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(byNightly);
        };
    }

    /**
     * The description, photographs and landmarks of a hotel, or nothing.
     *
     * The page is built to work without any of it, so a provider that does not
     * supply content and a provider that cannot be reached are treated the
     * same way here: the detail is still served, one section lighter. Failing
     * the whole page because a photograph gallery could not be fetched would
     * be the wrong trade.
     */
    private HotelContent contentFor(String externalId) {
        Instant now = clock.instant();
        CachedContent cached = contentCache.get(externalId);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.content();
        }
        HotelContent content;
        try {
            content = provider.contentFor(externalId).orElse(HotelContent.empty());
        } catch (ProviderUnavailableException unavailable) {
            log.warn("Hotel provider {} returned no content for hotel {}: {}",
                    provider.source(), externalId, unavailable.getMessage());
            return HotelContent.empty();
        }
        long ttlMinutes = properties.getCacheTtlMinutes();
        if (ttlMinutes > 0) {
            contentCache.put(externalId,
                    new CachedContent(content, now.plusSeconds(ttlMinutes * 60)));
        }
        return content;
    }

    private record ProviderResult(List<HotelOffer> offers, boolean fallbackData) {
    }

    private record CachedContent(HotelContent content, Instant expiresAt) {
    }

    private record CachedOffers(HotelSearchQuery query, List<HotelOffer> offers,
                                Instant expiresAt, boolean fallbackData) {
    }

    private record CachedMatch(HotelOffer offer, boolean fallbackData) {
    }
}

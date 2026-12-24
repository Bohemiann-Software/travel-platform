package com.travelplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.HotelProperties;
import com.travelplatform.dto.request.HotelSearchRequest;
import com.travelplatform.dto.request.HotelSortOption;
import com.travelplatform.dto.response.HotelDetailResponse;
import com.travelplatform.dto.response.HotelSearchResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.HotelMapper;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.entity.ReviewStatus;
import com.travelplatform.service.gateway.HotelProvider;
import com.travelplatform.service.gateway.MockHotelProvider;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import com.travelplatform.service.gateway.model.BoardType;
import com.travelplatform.service.gateway.model.HotelContent;
import com.travelplatform.service.gateway.model.HotelOffer;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The service is tested against the seeded mock provider, exactly as CI runs
 * it, so the filtering, sorting, paging, price level, cache and fallback rules
 * are covered without touching a sandbox.
 */
class HotelServiceTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 20);
    private static final LocalDate CHECK_OUT = LocalDate.of(2026, 12, 22);

    private MockHotelProvider seeded;
    private HotelRepository hotelRepository;
    private AmenityRepository amenityRepository;
    private SearchedHotelRecorder searchedHotels;
    private ReviewRepository reviewRepository;
    private HotelProperties properties;
    private Clock clock;

    private final ShownPrices shownPrices = mock(ShownPrices.class);

    @BeforeEach
    void setUp() {
        seeded = new MockHotelProvider(new ObjectMapper());
        hotelRepository = mock(HotelRepository.class);
        amenityRepository = mock(AmenityRepository.class);
        searchedHotels = mock(SearchedHotelRecorder.class);
        reviewRepository = mock(ReviewRepository.class);
        properties = new HotelProperties();
        properties.setCacheTtlMinutes(0);
        clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);
        when(hotelRepository.findBySourceAndExternalId(anyString(), anyString()))
                .thenReturn(Optional.empty());
    }

    private HotelService serviceWith(HotelProvider provider) {
        return new HotelService(provider, seeded, hotelRepository,
                new HotelCatalogService(hotelRepository, amenityRepository), searchedHotels, reviewRepository,
                new HotelMapper(), new HotelPriceLevelCalculator(), properties, clock, shownPrices);
    }

    private HotelService service() {
        return serviceWith(seeded);
    }

    private static HotelSearchRequest.HotelSearchRequestBuilder request() {
        return HotelSearchRequest.builder()
                .city("Istanbul")
                .countryCode("TR")
                .checkIn(CHECK_IN)
                .checkOut(CHECK_OUT)
                .adults(2)
                .rooms(1)
                .sort(HotelSortOption.PRICE_ASC)
                .page(0)
                .size(20);
    }

    @Test
    @DisplayName("search returns the hotels of the city with the nights it priced")
    void searchReturnsCityHotels() {
        HotelSearchResponse response = service().search(request().build());

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getNights()).isEqualTo(2);
        assertThat(response.isFallbackData()).isFalse();
        assertThat(response.getTotalElements()).isEqualTo(response.getContent().size());
        assertThat(response.getContent()).allSatisfy(hotel -> {
            assertThat(hotel.getCity()).isEqualTo("Istanbul");
            assertThat(hotel.getOffer().getCurrency()).isEqualTo("EUR");
            assertThat(hotel.getOffer().getTotalAmount()).isEqualByComparingTo(
                    hotel.getOffer().getNightlyAmount().multiply(BigDecimal.valueOf(2)));
        });
    }

    @Test
    @DisplayName("selecting a hotel search result stores it and returns its local ID")
    void storesSelectedSearchResultInTheLocalCatalog() {
        when(amenityRepository.findByCodeIn(any())).thenReturn(List.of());
        when(hotelRepository.save(any(Hotel.class))).thenAnswer(invocation -> {
            Hotel saved = invocation.getArgument(0);
            saved.setId(41L);
            return saved;
        });
        HotelSearchRequest searchRequest = request().build();
        HotelSummaryResponse result = service().search(searchRequest).getContent().get(0);

        HotelSummaryResponse selected = service().storeSearchSelection(
                result.getSource(), result.getExternalId(), searchRequest);

        assertThat(selected.getHotelId()).isEqualTo(41L);
        assertThat(selected.getName()).isEqualTo(result.getName());
        verify(hotelRepository).save(any(Hotel.class));
    }

    @Test
    @DisplayName("the default order is the cheapest nightly price first")
    void sortsByNightlyPriceAscendingByDefault() {
        List<HotelSummaryResponse> content = service().search(request().build()).getContent();

        assertThat(content).extracting(hotel -> hotel.getOffer().getNightlyAmount()).isSorted();
    }

    @Test
    @DisplayName("PRICE_DESC reverses the order and NAME_ASC sorts by name")
    void supportsOtherSortOrders() {
        List<HotelSummaryResponse> byPriceDesc = service()
                .search(request().sort(HotelSortOption.PRICE_DESC).build()).getContent();
        List<HotelSummaryResponse> byName = service()
                .search(request().sort(HotelSortOption.NAME_ASC).build()).getContent();

        assertThat(byPriceDesc).extracting(hotel -> hotel.getOffer().getNightlyAmount())
                .isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(byName).extracting(HotelSummaryResponse::getName)
                .isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
    }

    @Test
    @DisplayName("the price filter works on the nightly price, not on the total")
    void filtersByNightlyPriceRange() {
        HotelSearchResponse response = service()
                .search(request().minPrice(new BigDecimal("90")).maxPrice(new BigDecimal("110")).build());

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getOffer().getNightlyAmount()).isBetween(
                        new BigDecimal("90"), new BigDecimal("110")));
    }

    @Test
    @DisplayName("the star filter keeps only the selected star ratings")
    void filtersByStars() {
        HotelSearchResponse response = service().search(request().stars(List.of((short) 5)).build());

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getStars()).isEqualTo((short) 5));
    }

    @Test
    @DisplayName("every requested amenity must be present, not just one of them")
    void filtersByAllAmenities() {
        HotelSearchResponse response = service()
                .search(request().city("Antalya").amenities(List.of("wifi", "SPA")).build());

        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getAmenities()).contains("WIFI", "SPA"));

        HotelSearchResponse impossible = service()
                .search(request().amenities(List.of("WIFI", "NOT_A_REAL_CODE")).build());
        assertThat(impossible.getContent()).isEmpty();
    }

    @Test
    @DisplayName("the board type filter keeps only matching room options")
    void filtersByBoardType() {
        HotelSearchResponse response = service()
                .search(request().city("Antalya").boardType(BoardType.ALL_INCLUSIVE).build());

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getOffer().getBoardType()).isEqualTo(BoardType.ALL_INCLUSIVE));
    }

    @Test
    @DisplayName("price levels are computed inside the result set and follow the price")
    void assignsPriceLevels() {
        List<HotelSummaryResponse> content = service().search(request().build()).getContent();

        assertThat(content).allSatisfy(hotel ->
                assertThat(hotel.getPriceLevel()).isBetween((short) 1, (short) 5));
        assertThat(content.get(0).getPriceLevel()).isEqualTo((short) 1);
        assertThat(content.get(content.size() - 1).getPriceLevel())
                .isGreaterThanOrEqualTo(content.get(0).getPriceLevel());
    }

    @Test
    @DisplayName("paging returns the requested slice and reports the totals")
    void pagesResults() {
        HotelSearchResponse firstPage = service().search(request().page(0).size(2).build());
        HotelSearchResponse secondPage = service().search(request().page(1).size(2).build());

        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(firstPage.getSize()).isEqualTo(2);
        assertThat(firstPage.getTotalPages())
                .isEqualTo((int) Math.ceil(firstPage.getTotalElements() / 2.0));
        assertThat(secondPage.getContent()).isNotEmpty();
        assertThat(secondPage.getContent().get(0).getExternalId())
                .isNotEqualTo(firstPage.getContent().get(0).getExternalId());
    }

    @Test
    @DisplayName("a page beyond the last one is empty instead of failing")
    void pageBeyondTheEndIsEmpty() {
        HotelSearchResponse response = service().search(request().page(99).size(10).build());

        assertThat(response.getContent()).isEmpty();
        assertThat(response.getTotalElements()).isPositive();
    }

    @Test
    @DisplayName("a hotel without published reviews reports no rating of our own")
    void ourRatingIsSeparateFromTheProviderRating() {
        List<HotelSummaryResponse> content = service().search(request().build()).getContent();

        assertThat(content).allSatisfy(hotel -> {
            assertThat(hotel.getOurRating()).isNotNull();
            assertThat(hotel.getOurRating().getAverage()).isNull();
            assertThat(hotel.getOurRating().getCount()).isZero();
        });
        assertThat(content).anySatisfy(hotel -> assertThat(hotel.getProviderRating()).isNotNull());
    }

    private static ReviewRepository.TargetRatingAggregate row(long hotelId, double average, long count) {
        return new ReviewRepository.TargetRatingAggregate() {
            @Override
            public Long getTargetId() {
                return hotelId;
            }

            @Override
            public Double getAverage() {
                return average;
            }

            @Override
            public Long getReviewCount() {
                return count;
            }
        };
    }

    @Test
    @DisplayName("a stored hotel carries the average of its published reviews, the others stay unrated (WBS-12.1)")
    void ourRatingComesFromThePublishedReviews() {
        HotelService service = service();
        String reviewedId = service.search(request().build()).getContent().get(0).getExternalId();
        Hotel stored = Hotel.builder().source("MOCK").externalId(reviewedId).build();
        stored.setId(42L);
        when(hotelRepository.findBySourceAndExternalId("MOCK", reviewedId)).thenReturn(Optional.of(stored));
        when(reviewRepository.aggregatesForHotels(List.of(42L), ReviewStatus.PUBLISHED))
                .thenReturn(List.of(row(42L, 4.5, 2)));

        List<HotelSummaryResponse> content = service.search(request().build()).getContent();

        HotelSummaryResponse reviewed = content.stream()
                .filter(hotel -> hotel.getExternalId().equals(reviewedId)).findFirst().orElseThrow();
        assertThat(reviewed.getOurRating().getAverage()).isEqualTo(4.5);
        assertThat(reviewed.getOurRating().getCount()).isEqualTo(2L);
        assertThat(content).filteredOn(hotel -> !hotel.getExternalId().equals(reviewedId))
                .allSatisfy(hotel -> assertThat(hotel.getOurRating().getAverage()).isNull());
    }

    @Test
    @DisplayName("the detail page of a stored hotel shows its average too")
    void detailCarriesOurRating() {
        HotelService service = service();
        String externalId = service.search(request().build()).getContent().get(0).getExternalId();
        Hotel stored = Hotel.builder().source("MOCK").externalId(externalId).build();
        stored.setId(42L);
        when(hotelRepository.findBySourceAndExternalId("MOCK", externalId)).thenReturn(Optional.of(stored));
        when(reviewRepository.aggregateForHotel(42L, ReviewStatus.PUBLISHED))
                .thenReturn(new ReviewRepository.RatingAggregate() {
                    @Override
                    public Double getAverage() {
                        return 3.0;
                    }

                    @Override
                    public Long getReviewCount() {
                        return 1L;
                    }
                });

        HotelDetailResponse detail = service.getDetail("MOCK", externalId, CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getOurRating().getAverage()).isEqualTo(3.0);
        assertThat(detail.getOurRating().getCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("a provider failure is answered with seeded data flagged as fallback")
    void fallsBackWhenTheProviderFails() {
        HotelProvider failing = new HotelProvider() {
            @Override
            public String source() {
                return "LITEAPI";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                throw new ProviderUnavailableException("429 Too Many Requests");
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                throw new ProviderUnavailableException("429 Too Many Requests");
            }
        };

        HotelSearchResponse response = serviceWith(failing).search(request().build());

        assertThat(response.isFallbackData()).isTrue();
        assertThat(response.getContent()).isNotEmpty();
    }

    @Test
    @DisplayName("an identical search inside the cache window does not call the provider again")
    void cachesIdenticalSearches() {
        AtomicInteger calls = new AtomicInteger();
        HotelProvider counting = new HotelProvider() {
            @Override
            public String source() {
                return "MOCK";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                calls.incrementAndGet();
                return seeded.searchByCity(query);
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                return seeded.findRoomOffers(externalId, query);
            }
        };
        properties.setCacheTtlMinutes(5);
        HotelService service = serviceWith(counting);

        service.search(request().build());
        service.search(request().build());
        service.search(request().city("Antalya").build());

        assertThat(calls.get()).isEqualTo(2);
    }

    /**
     * A provider like LiteAPI returns availability without facilities, so the
     * service has to ask for amenities separately. This stub behaves that way
     * and records which hotels were asked about.
     */
    private static final class AmenitylessProvider implements HotelProvider {

        private final MockHotelProvider seeded;
        private final List<List<String>> amenityCalls = new ArrayList<>();
        private boolean failAmenityLookup;

        private AmenitylessProvider(MockHotelProvider seeded) {
            this.seeded = seeded;
        }

        private static HotelOffer withoutAmenities(HotelOffer offer) {
            return new HotelOffer(offer.source(), offer.externalId(), offer.name(), offer.city(),
                    offer.country(), offer.address(), offer.stars(), offer.providerRating(),
                    offer.providerReviewCount(), offer.mainPhotoUrl(), offer.thumbnailUrl(),
                    Set.of(), offer.room());
        }

        @Override
        public String source() {
            return "LITEAPI";
        }

        @Override
        public List<HotelOffer> searchByCity(HotelSearchQuery query) {
            return seeded.searchByCity(query).stream().map(AmenitylessProvider::withoutAmenities).toList();
        }

        @Override
        public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
            return seeded.findRoomOffers(externalId, query).stream()
                    .map(AmenitylessProvider::withoutAmenities).toList();
        }

        @Override
        public Map<String, Set<String>> amenityCodesFor(java.util.Collection<String> externalIds) {
            amenityCalls.add(List.copyOf(externalIds));
            if (failAmenityLookup) {
                throw new ProviderUnavailableException("429 Too Many Requests");
            }
            return seeded.amenityCodesFor(externalIds);
        }
    }

    @Test
    @DisplayName("without an amenity filter only the hotels on the page are looked up")
    void amenitiesAreLookedUpForThePageOnly() {
        AmenitylessProvider provider = new AmenitylessProvider(seeded);
        HotelSearchResponse response = serviceWith(provider).search(request().page(0).size(2).build());

        assertThat(response.getContent()).hasSize(2);
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getAmenities()).isNotEmpty());
        assertThat(provider.amenityCalls).hasSize(1);
        assertThat(provider.amenityCalls.get(0)).hasSize(2);
    }

    @Test
    @DisplayName("an amenity filter looks the whole result set up, then filters on it")
    void amenityFilterLooksUpEveryCandidate() {
        AmenitylessProvider provider = new AmenitylessProvider(seeded);
        HotelSearchResponse unfiltered = serviceWith(provider).search(request().build());

        AmenitylessProvider filtering = new AmenitylessProvider(seeded);
        HotelSearchResponse response = serviceWith(filtering)
                .search(request().amenities(List.of("WIFI", "SPA")).build());

        assertThat(filtering.amenityCalls).isNotEmpty();
        assertThat(filtering.amenityCalls.get(0)).hasSize((int) unfiltered.getTotalElements());
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getAmenities()).contains("WIFI", "SPA"));
        assertThat(response.getTotalElements()).isLessThan(unfiltered.getTotalElements());
    }

    @Test
    @DisplayName("a failed amenity lookup costs the amenity list, not the search")
    void amenityLookupFailureDoesNotFailTheSearch() {
        AmenitylessProvider provider = new AmenitylessProvider(seeded);
        provider.failAmenityLookup = true;

        HotelSearchResponse response = serviceWith(provider).search(request().size(3).build());

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent()).allSatisfy(hotel ->
                assertThat(hotel.getAmenities()).isEmpty());
        assertThat(response.isFallbackData()).isFalse();
    }

    @Test
    @DisplayName("check-out must be after check-in")
    void rejectsAnInvalidStay() {
        HotelService service = service();
        HotelSearchRequest invalid = request().checkOut(CHECK_IN).build();

        assertThatThrownBy(() -> service.search(invalid))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Check-out must be after check-in");
    }

    @Test
    @DisplayName("detail returns every room option, cheapest first")
    void detailReturnsRoomsCheapestFirst() {
        String externalId = service().search(request().city("Bodrum").build())
                .getContent().get(0).getExternalId();

        HotelDetailResponse detail = service()
                .getDetail("MOCK", externalId, CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getRooms()).hasSizeGreaterThan(1);
        assertThat(detail.getRooms()).extracting(room -> room.getTotalAmount()).isSorted();
        assertThat(detail.getNights()).isEqualTo(2);
        assertThat(detail.getExternalId()).isEqualTo(externalId);
        assertThat(detail.isFallbackData()).isFalse();
    }

    @Test
    @DisplayName("detail falls back to the cached search offer when the provider returns no room offers")
    void detailFallsBackToCachedSearchOfferWhenEmpty() {
        HotelOffer searchOffer = seeded.searchByCity(new HotelSearchQuery(
                "Istanbul", "TR", CHECK_IN, CHECK_OUT, 2, 1, "EUR")).get(0);
        HotelOffer liteApiOffer = new HotelOffer(
                "LITEAPI", "lp1d2bf", searchOffer.name(), searchOffer.city(), searchOffer.country(),
                searchOffer.address(), searchOffer.stars(), searchOffer.providerRating(),
                searchOffer.providerReviewCount(), searchOffer.mainPhotoUrl(), searchOffer.thumbnailUrl(),
                searchOffer.amenityCodes(), searchOffer.room(), searchOffer.latitude(), searchOffer.longitude());

        HotelProvider emptyDetailProvider = new HotelProvider() {
            @Override
            public String source() {
                return "LITEAPI";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                return List.of(liteApiOffer);
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                return List.of();
            }
        };

        properties.setCacheTtlMinutes(5);
        HotelService service = serviceWith(emptyDetailProvider);
        service.search(request().build());

        HotelDetailResponse detail = service.getDetail("LITEAPI", "lp1d2bf", CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getExternalId()).isEqualTo("lp1d2bf");
        assertThat(detail.isFallbackData()).isFalse();
        assertThat(detail.getRooms()).hasSize(1);
        assertThat(detail.getRooms().get(0).getOfferId()).isEqualTo(liteApiOffer.room().offerId());
    }

    @Test
    @DisplayName("detail falls back to the cached search offer when the provider fails for a non-seeded hotel")
    void detailFallsBackToCachedSearchOfferWhenProviderFails() {
        HotelOffer searchOffer = seeded.searchByCity(new HotelSearchQuery(
                "Istanbul", "TR", CHECK_IN, CHECK_OUT, 2, 1, "EUR")).get(0);
        HotelOffer liteApiOffer = new HotelOffer(
                "LITEAPI", "lp1d2bf", searchOffer.name(), searchOffer.city(), searchOffer.country(),
                searchOffer.address(), searchOffer.stars(), searchOffer.providerRating(),
                searchOffer.providerReviewCount(), searchOffer.mainPhotoUrl(), searchOffer.thumbnailUrl(),
                searchOffer.amenityCodes(), searchOffer.room(), searchOffer.latitude(), searchOffer.longitude());

        HotelProvider failingDetailProvider = new HotelProvider() {
            @Override
            public String source() {
                return "LITEAPI";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                return List.of(liteApiOffer);
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                throw new ProviderUnavailableException("429 Too Many Requests");
            }
        };

        properties.setCacheTtlMinutes(5);
        HotelService service = serviceWith(failingDetailProvider);
        service.search(request().build());

        HotelDetailResponse detail = service.getDetail("LITEAPI", "lp1d2bf", CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getExternalId()).isEqualTo("lp1d2bf");
        assertThat(detail.isFallbackData()).isFalse();
        assertThat(detail.getRooms()).hasSize(1);
    }

    @Test
    @DisplayName("detail does not reuse a cached search offer for different dates")
    void detailDoesNotReuseCachedOfferForDifferentDates() {
        HotelOffer searchOffer = seeded.searchByCity(new HotelSearchQuery(
                "Istanbul", "TR", CHECK_IN, CHECK_OUT, 2, 1, "EUR")).get(0);
        HotelOffer liteApiOffer = new HotelOffer(
                "LITEAPI", "lp1d2bf", searchOffer.name(), searchOffer.city(), searchOffer.country(),
                searchOffer.address(), searchOffer.stars(), searchOffer.providerRating(),
                searchOffer.providerReviewCount(), searchOffer.mainPhotoUrl(), searchOffer.thumbnailUrl(),
                searchOffer.amenityCodes(), searchOffer.room(), searchOffer.latitude(), searchOffer.longitude());

        HotelProvider emptyDetailProvider = new HotelProvider() {
            @Override
            public String source() {
                return "LITEAPI";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                return List.of(liteApiOffer);
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                return List.of();
            }
        };

        properties.setCacheTtlMinutes(5);
        HotelService service = serviceWith(emptyDetailProvider);
        service.search(request().build());

        assertThatThrownBy(() -> service.getDetail(
                "LITEAPI", "lp1d2bf", CHECK_IN.plusDays(1), CHECK_OUT.plusDays(1), 2, 1, "EUR"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("detail of a hotel with no availability is a 404, not an empty page")
    void detailOfUnknownHotelIsNotFound() {
        HotelService service = service();

        assertThatThrownBy(() -> service.getDetail("MOCK", "does-not-exist", CHECK_IN, CHECK_OUT, 2, 1, "EUR"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("detail rejects an invalid stay before calling the provider")
    void detailRejectsAnInvalidStay() {
        HotelService service = service();

        assertThatThrownBy(() -> service.getDetail("MOCK", "any", CHECK_OUT, CHECK_IN, 2, 1, "EUR"))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(amenityRepository);
    }

    @Test
    @DisplayName("a stored hotel is returned by its own identifier")
    void returnsStoredHotel() {
        Hotel stored = Hotel.builder()
                .source("MOCK")
                .externalId("lp6a87c")
                .name("Hilton Istanbul Bomonti")
                .city("Istanbul")
                .country("TR")
                .stars((short) 5)
                .priceLevel((short) 5)
                .amenities(Set.of(Amenity.builder().code("WIFI").name("Wi-Fi").build()))
                .build();
        when(hotelRepository.findWithAmenitiesById(7L)).thenReturn(Optional.of(stored));

        HotelSummaryResponse response = service().getStoredHotel(7L);

        assertThat(response.getName()).isEqualTo("Hilton Istanbul Bomonti");
        assertThat(response.getAmenities()).containsExactly("WIFI");
    }

    @Test
    @DisplayName("an unknown stored hotel is a 404")
    void storedHotelNotFound() {
        when(hotelRepository.findWithAmenitiesById(99L)).thenReturn(Optional.empty());
        HotelService service = service();

        assertThatThrownBy(() -> service.getStoredHotel(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    @DisplayName("ensureStored writes the hotel once and reuses it afterwards")
    void ensureStoredWritesOnlyOnce() {
        HotelOffer offer = seeded.searchByCity(new HotelSearchQuery(
                "Istanbul", "TR", CHECK_IN, CHECK_OUT, 2, 1, "EUR")).get(0);
        Amenity wifi = Amenity.builder().code("WIFI").name("Wi-Fi").build();
        when(amenityRepository.findByCodeIn(any())).thenReturn(List.of(wifi));
        when(hotelRepository.save(any(Hotel.class))).thenAnswer(call -> call.getArgument(0));

        Hotel created = service().ensureStored(offer, (short) 3);

        assertThat(created.getSource()).isEqualTo("MOCK");
        assertThat(created.getExternalId()).isEqualTo(offer.externalId());
        assertThat(created.getPriceLevel()).isEqualTo((short) 3);
        assertThat(created.getAmenities()).containsExactly(wifi);
        verify(hotelRepository).save(any(Hotel.class));

        Hotel existing = Hotel.builder().source("MOCK").externalId(offer.externalId()).build();
        when(hotelRepository.findBySourceAndExternalId("MOCK", offer.externalId()))
                .thenReturn(Optional.of(existing));

        assertThat(service().ensureStored(offer, (short) 3)).isSameAs(existing);
    }
    @Test
    @DisplayName("detail carries the description, the gallery and the nearest landmarks")
    void detailCarriesTheDescriptiveContent() {
        HotelProvider described = new ContentProvider(seeded, new HotelContent(
                "A small hotel beside the tram stop.",
                List.of(new HotelContent.HotelImage("https://img.example/1.jpg", "building"),
                        new HotelContent.HotelImage("https://img.example/2.jpg", null)),
                List.of(new HotelContent.Landmark("Hagia Sophia", "landmark", 3.2))));
        HotelService service = serviceWith(described);
        String externalId = service.search(request().city("Bodrum").build())
                .getContent().get(0).getExternalId();

        HotelDetailResponse detail =
                service.getDetail("MOCK", externalId, CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getDescription()).isEqualTo("A small hotel beside the tram stop.");
        assertThat(detail.getImages()).hasSize(2);
        assertThat(detail.getImages().get(0).getCaption()).isEqualTo("building");
        assertThat(detail.getLandmarks()).singleElement()
                .satisfies(landmark -> assertThat(landmark.getName()).isEqualTo("Hagia Sophia"));
    }

    @Test
    @DisplayName("detail resolves hotel name and metadata from content when rates omit hotel metadata")
    void detailResolvesMetadataFromContentWhenOfferNameIsExternalId() {
        HotelOffer idOnlyOffer = new HotelOffer(
                "LITEAPI",
                "lp2b66a",
                "lp2b66a",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of("WIFI"),
                new com.travelplatform.service.gateway.model.RoomOffer(
                        "offer-1",
                        "Standard Room",
                        BoardType.BREAKFAST,
                        "Breakfast Included",
                        2,
                        new BigDecimal("240.00"),
                        "EUR",
                        true,
                        null));
        HotelContent richContent = new HotelContent(
                "A comfortable stay.",
                List.of(new HotelContent.HotelImage("https://img.example/1.jpg", "exterior")),
                List.of(),
                new HotelContent.HotelProfile(
                        "Ramada by Wyndham Istanbul Old City",
                        "Istanbul",
                        "TR",
                        "Turgut Ozal Millet Cd. 82",
                        (short) 4,
                        9.1,
                        3554,
                        "https://img.example/1.jpg",
                        "https://img.example/thumb.jpg",
                        41.011973,
                        28.940587));
        HotelProvider idOnlyProvider = new HotelProvider() {
            @Override
            public String source() {
                return "LITEAPI";
            }

            @Override
            public List<HotelOffer> searchByCity(HotelSearchQuery query) {
                return List.of(idOnlyOffer);
            }

            @Override
            public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
                return List.of(idOnlyOffer);
            }

            @Override
            public Optional<HotelContent> contentFor(String externalId) {
                return Optional.of(richContent);
            }
        };

        HotelDetailResponse detail = serviceWith(idOnlyProvider)
                .getDetail("LITEAPI", "lp2b66a", CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        assertThat(detail.getName()).isEqualTo("Ramada by Wyndham Istanbul Old City");
        assertThat(detail.getCity()).isEqualTo("Istanbul");
        assertThat(detail.getCountryCode()).isEqualTo("TR");
        assertThat(detail.getAddress()).isEqualTo("Turgut Ozal Millet Cd. 82");
        assertThat(detail.getStars()).isEqualTo((short) 4);
        assertThat(detail.getProviderRating()).isEqualTo(9.1);
        assertThat(detail.getLatitude()).isEqualTo(41.011973);
        assertThat(detail.getLongitude()).isEqualTo(28.940587);
    }

    @Test
    @DisplayName("a provider that cannot supply content still gets a detail page")
    void contentFailureDoesNotFailTheDetailPage() {
        ContentProvider unavailable = new ContentProvider(seeded, null);
        unavailable.failContent = true;
        HotelService service = serviceWith(unavailable);
        String externalId = service.search(request().city("Bodrum").build())
                .getContent().get(0).getExternalId();

        HotelDetailResponse detail =
                service.getDetail("MOCK", externalId, CHECK_IN, CHECK_OUT, 2, 1, "EUR");

        // the rooms are the page; the gallery is decoration, and it is the only thing missing
        assertThat(detail.getRooms()).isNotEmpty();
        assertThat(detail.getDescription()).isNull();
        assertThat(detail.getImages()).isEmpty();
        assertThat(detail.getLandmarks()).isEmpty();
        assertThat(detail.isFallbackData()).isFalse();
    }

    @Test
    @DisplayName("content does not depend on the stay, so changing the dates does not refetch it")
    void cachesContentAcrossStays() {
        ContentProvider counting = new ContentProvider(seeded,
                new HotelContent("text", List.of(), List.of()));
        properties.setCacheTtlMinutes(5);
        HotelService service = serviceWith(counting);
        String externalId = service.search(request().city("Bodrum").build())
                .getContent().get(0).getExternalId();

        service.getDetail("MOCK", externalId, CHECK_IN, CHECK_OUT, 2, 1, "EUR");
        service.getDetail("MOCK", externalId, CHECK_IN.plusDays(7), CHECK_OUT.plusDays(7), 2, 1, "EUR");

        assertThat(counting.contentCalls.get()).isEqualTo(1);
    }

    /** A provider with descriptive content, which can also be made to fail on it. */
    private static final class ContentProvider implements HotelProvider {

        private final MockHotelProvider seeded;
        private final HotelContent content;
        private final AtomicInteger contentCalls = new AtomicInteger();
        private boolean failContent;

        private ContentProvider(MockHotelProvider seeded, HotelContent content) {
            this.seeded = seeded;
            this.content = content;
        }

        @Override
        public String source() {
            return "MOCK";
        }

        @Override
        public List<HotelOffer> searchByCity(HotelSearchQuery query) {
            return seeded.searchByCity(query);
        }

        @Override
        public List<HotelOffer> findRoomOffers(String externalId, HotelSearchQuery query) {
            return seeded.findRoomOffers(externalId, query);
        }

        @Override
        public Optional<HotelContent> contentFor(String externalId) {
            contentCalls.incrementAndGet();
            if (failContent) {
                throw new ProviderUnavailableException("503 Service Unavailable");
            }
            return Optional.ofNullable(content);
        }
    }

    private Hotel storedFor(HotelProvider provider, String source, String externalId, String city) {
        when(hotelRepository.save(any(Hotel.class))).thenAnswer(inv -> inv.getArgument(0));
        return serviceWith(provider).ensureStoredForBooking(source, externalId, "Seen name", stay(city));
    }

    private static HotelSearchQuery stay(String city) {
        return new HotelSearchQuery(city, null, CHECK_IN, CHECK_OUT, 2, 1, "EUR");
    }

    @Test
    @DisplayName("a booked hotel is stored with the details of the provider")
    void bookingStoresTheProviderDetails() {
        when(amenityRepository.findByCodeIn(any()))
                .thenReturn(List.of(Amenity.builder().code("POOL").name("Pool").build()));

        Hotel stored = storedFor(seeded, "MOCK", "lpc9aef", "Istanbul");

        assertThat(stored.getName()).isEqualTo("Millennium Istanbul Golden Horn");
        assertThat(stored.getStars()).isEqualTo((short) 5);
        assertThat(stored.getAmenities()).extracting(Amenity::getCode).containsExactly("POOL");
        // the room rates of one hotel say nothing about how expensive it is in its city
        assertThat(stored.getPriceLevel()).isNull();
    }

    @Test
    @DisplayName("a booked hotel gets the price level of the search it came from, without asking the provider again")
    void bookingUsesTheSearchItCameFrom() {
        properties.setCacheTtlMinutes(5);
        when(hotelRepository.save(any(Hotel.class))).thenAnswer(inv -> inv.getArgument(0));
        HotelService service = service();
        List<HotelSummaryResponse> byPrice = service.search(request().build()).getContent();
        HotelSummaryResponse dearest = byPrice.get(byPrice.size() - 1);

        Hotel stored = service.ensureStoredForBooking("MOCK", dearest.getExternalId(), "Seen name", stay("Istanbul"));

        assertThat(stored.getPriceLevel()).isEqualTo(dearest.getPriceLevel()).isGreaterThan((short) 1);
    }

    @Test
    @DisplayName("a booked hotel the provider does not know, or cannot look up, keeps the name and city of the booking")
    void bookingWithoutProviderDetails() {
        HotelProvider down = mock(HotelProvider.class);
        when(down.findRoomOffers(any(), any())).thenThrow(new ProviderUnavailableException("down"));
        HotelProvider broken = mock(HotelProvider.class);
        when(broken.findRoomOffers(any(), any())).thenThrow(new IllegalStateException("unreadable answer"));

        for (HotelProvider provider : List.of(seeded, down, broken)) {
            Hotel stored = storedFor(provider, "LITEAPI", "lp123", "Istanbul");
            assertThat(stored.getSource()).isEqualTo("LITEAPI");
            assertThat(stored.getExternalId()).isEqualTo("lp123");
            assertThat(stored.getName()).isEqualTo("Seen name");
            assertThat(stored.getCity()).isEqualTo("Istanbul");
            assertThat(stored.getCountry()).isEmpty();
        }
    }

    @Test
    @DisplayName("the same id at another provider is another hotel")
    void bookingIgnoresOffersOfAnotherProvider() {
        Hotel stored = storedFor(seeded, "LITEAPI", "lpc9aef", null);

        assertThat(stored.getStars()).isNull();
        assertThat(stored.getCity()).isEmpty();
    }

    @Test
    @DisplayName("a booked hotel that is already complete is returned without a provider call")
    void bookingReusesACompleteHotel() {
        Hotel existing = Hotel.builder().source("LITEAPI").externalId("lp123").name("Old").city("").country("")
                .stars((short) 4).amenities(Set.of(Amenity.builder().code("POOL").name("Pool").build())).build();
        when(hotelRepository.findWithAmenitiesBySourceAndExternalId("LITEAPI", "lp123"))
                .thenReturn(Optional.of(existing));
        HotelProvider provider = mock(HotelProvider.class);

        assertThat(storedFor(provider, "LITEAPI", "lp123", "Istanbul")).isSameAs(existing);
        verifyNoInteractions(provider);
        verify(hotelRepository, never()).save(any(Hotel.class));
    }

    @Test
    @DisplayName("a search hands its page to the catalog, with price levels that ignore the traveller's filters")
    void searchFeedsTheCatalog() {
        List<HotelSummaryResponse> all = service().search(request().build()).getContent();
        HotelSummaryResponse dearest = all.get(all.size() - 1);
        org.mockito.Mockito.clearInvocations(searchedHotels);

        service().search(request().minPrice(dearest.getOffer().getNightlyAmount()).build());

        verify(searchedHotels).record(org.mockito.ArgumentMatchers.argThat(page -> {
            assertThat(page).singleElement().satisfies(entry -> {
                assertThat(entry.offer().externalId()).isEqualTo(dearest.getExternalId());
                assertThat(entry.amenityCodes()).containsExactlyInAnyOrderElementsOf(dearest.getAmenities());
                assertThat(entry.priceLevel()).isEqualTo(dearest.getPriceLevel()).isGreaterThan((short) 1);
            });
            return true;
        }));
    }

    @Test
    @DisplayName("seeded hotels that stand in for a provider that is down do not reach the catalog")
    void fallbackHotelsStayOutOfTheCatalog() {
        HotelProvider down = mock(HotelProvider.class);
        when(down.searchByCity(any())).thenThrow(new ProviderUnavailableException("down"));

        assertThat(serviceWith(down).search(request().build()).isFallbackData()).isTrue();
        verifyNoInteractions(searchedHotels);
    }

    @Test
    @DisplayName("a hotel selected by an admin gets its price level compared with the whole search")
    void selectionComparesThePriceWithTheSearch() {
        when(hotelRepository.save(any(Hotel.class))).thenAnswer(inv -> inv.getArgument(0));
        List<HotelSummaryResponse> all = service().search(request().build()).getContent();

        for (HotelSummaryResponse hotel : all) {
            assertThat(service().storeSearchSelection(hotel.getSource(), hotel.getExternalId(), request().build())
                    .getPriceLevel()).isEqualTo(hotel.getPriceLevel());
        }
        assertThat(all).extracting(HotelSummaryResponse::getPriceLevel).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("Remembers the rooms it shows on the search and detail screens")
    void remembersShownPrices() {
        service().search(request().build());
        org.mockito.Mockito.verify(shownPrices, org.mockito.Mockito.atLeastOnce())
                .rooms(anyString(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList());
    }
}

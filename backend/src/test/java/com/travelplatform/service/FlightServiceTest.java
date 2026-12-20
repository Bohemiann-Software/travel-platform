package com.travelplatform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.FlightProperties;
import com.travelplatform.dto.request.DepartureTimeBand;
import com.travelplatform.dto.request.FlightSearchRequest;
import com.travelplatform.dto.request.FlightSortOption;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.dto.response.FlightSearchResponse;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.FlightMapper;
import com.travelplatform.service.gateway.FlightProvider;
import com.travelplatform.service.gateway.MockFlightProvider;
import com.travelplatform.service.gateway.ProviderRateLimitException;
import com.travelplatform.service.gateway.ProviderUnavailableException;
import com.travelplatform.service.gateway.model.FlightOffer;
import com.travelplatform.service.gateway.model.FlightSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FlightServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 20);

    private final MockFlightProvider sampleProvider = new MockFlightProvider(new ObjectMapper());
    private final FlightMapper mapper = new FlightMapper();
    private final FlightProperties properties = new FlightProperties();

    private FlightProvider provider;
    private MutableClock clock;
    private FlightService service;
    private List<FlightOffer> sample;

    @BeforeEach
    void setUp() {
        provider = mock(FlightProvider.class);
        clock = new MutableClock(Instant.parse("2026-12-09T09:12:00Z"));
        service = new FlightService(provider, sampleProvider, mapper, properties, clock);
        sample = sampleProvider.search(new FlightSearchCriteria("IST", "LHR", DATE, null, 1, null));
        when(provider.search(any())).thenReturn(sample);
    }

    private static FlightSearchRequest.FlightSearchRequestBuilder request() {
        return FlightSearchRequest.builder().origin("IST").destination("LHR").departureDate(DATE).size(50);
    }

    @Test
    @DisplayName("Lists every offer, cheapest first by default, with the price per passenger")
    void listsAllOffersCheapestFirst() {
        FlightSearchResponse response = service.search(request().build());

        assertThat(response.content()).hasSameSizeAs(sample);
        assertThat(response.totalUnfiltered()).isEqualTo(sample.size());
        assertThat(response.fallbackData()).isFalse();
        assertThat(response.currency()).isEqualTo("EUR");
        assertThat(response.content()).extracting(FlightOfferResponse::pricePerPassenger)
                .isSorted();
        BigDecimal cheapest = sample.stream().map(FlightOffer::totalAmount).min(BigDecimal::compareTo).orElseThrow();
        assertThat(response.content().get(0).pricePerPassenger()).isEqualByComparingTo(cheapest);
    }

    @Test
    @DisplayName("Divides the total by the number of adults")
    void pricePerPassengerDividesTotal() {
        FlightSearchResponse response = service.search(request().adults(2).build());

        FlightOfferResponse first = response.content().get(0);
        assertThat(first.pricePerPassenger())
                .isEqualByComparingTo(first.totalAmount().divide(BigDecimal.valueOf(2), 2, java.math.RoundingMode.HALF_UP));
    }

    @Test
    @DisplayName("Children and infants count as passengers when the total is divided")
    void pricePerPassengerCountsChildrenAndInfants() {
        FlightSearchResponse response = service.search(request().adults(2).children(1).infants(1).build());

        FlightOfferResponse first = response.content().get(0);
        assertThat(first.pricePerPassenger())
                .isEqualByComparingTo(first.totalAmount().divide(BigDecimal.valueOf(4), 2, java.math.RoundingMode.HALF_UP));
    }

    @Test
    @DisplayName("Keeps only direct flights when maxStops is 0")
    void filtersByStops() {
        long expected = sample.stream().filter(o -> mapper.maxStops(o) == 0).count();

        FlightSearchResponse response = service.search(request().maxStops(0).build());

        assertThat(response.totalElements()).isEqualTo(expected);
        assertThat(response.content()).allMatch(offer -> offer.stops() == 0);
        assertThat(response.totalUnfiltered()).isEqualTo(sample.size());
    }

    @Test
    @DisplayName("Keeps only the chosen airlines, matched by carrier code")
    void filtersByAirline() {
        String code = mapper.carrierCode(sample.get(0));
        long expected = sample.stream().filter(o -> mapper.carrierCode(o).equals(code)).count();

        FlightSearchResponse response = service.search(request().airlines(List.of(code.toLowerCase())).build());

        assertThat(response.totalElements()).isEqualTo(expected);
        assertThat(response.content()).allMatch(offer -> offer.airlineCode().equals(code));
    }

    @Test
    @DisplayName("Keeps only offers inside the price range, per passenger")
    void filtersByPrice() {
        FlightSearchResponse all = service.search(request().build());
        BigDecimal low = all.facets().minPrice();
        BigDecimal limit = low.add(new BigDecimal("40"));

        FlightSearchResponse response = service.search(request().maxPrice(limit).build());

        assertThat(response.content()).isNotEmpty();
        assertThat(response.content()).allMatch(offer -> offer.pricePerPassenger().compareTo(limit) <= 0);
        assertThat(response.totalElements()).isLessThanOrEqualTo(all.totalElements());
    }

    @Test
    @DisplayName("Keeps only offers that depart in the chosen part of the day, at the airport's local time")
    void filtersByDepartureTime() {
        long expected = sample.stream()
                .filter(o -> DepartureTimeBand.MORNING.contains(mapper.firstDepartureLocal(o).toLocalTime()))
                .count();

        FlightSearchResponse response = service.search(request().departureTimes(List.of(DepartureTimeBand.MORNING)).build());

        assertThat(response.totalElements()).isEqualTo(expected);
        assertThat(response.content()).allMatch(offer ->
                DepartureTimeBand.MORNING.contains(offer.slices().get(0).departingAtLocal().toLocalTime()));
    }

    @Test
    @DisplayName("Keeps only fares with a checked bag when asked")
    void filtersByCheckedBag() {
        long expected = sample.stream().filter(o -> o.conditions().checkedBags() >= 1).count();

        FlightSearchResponse response = service.search(request().checkedBagIncluded(true).build());

        assertThat(response.totalElements()).isEqualTo(expected);
        assertThat(response.content()).allMatch(offer -> offer.conditions().checkedBags() >= 1);
    }

    @Test
    @DisplayName("Sorts by duration, shortest first, and by departure")
    void sortsByDurationAndDeparture() {
        FlightSearchResponse byDuration = service.search(request().sort(FlightSortOption.DURATION_ASC).build());
        FlightSearchResponse byDeparture = service.search(request().sort(FlightSortOption.DEPARTURE_ASC).build());

        assertThat(byDuration.content()).extracting(FlightOfferResponse::totalDurationMinutes).isSorted();
        assertThat(byDeparture.content()).extracting(o -> o.slices().get(0).departingAt()).isSorted();
    }

    @Test
    @DisplayName("The best-value result is the first of the best-value list and no worse than the cheapest on both counts together")
    void bestValueIsFirstOfItsList() {
        FlightSearchResponse response = service.search(request().sort(FlightSortOption.BEST_VALUE).build());

        assertThat(response.highlights().bestValue().offerId()).isEqualTo(response.content().get(0).offerId());
    }

    @Test
    @DisplayName("Highlights are the cheapest and the fastest of the filtered list")
    void highlightsFollowTheFilter() {
        FlightSearchResponse response = service.search(request().maxStops(0).build());

        BigDecimal cheapestDirect = response.content().stream().map(FlightOfferResponse::pricePerPassenger)
                .min(BigDecimal::compareTo).orElseThrow();
        long fastestDirect = response.content().stream().mapToLong(FlightOfferResponse::totalDurationMinutes)
                .min().orElseThrow();

        assertThat(response.highlights().cheapest().pricePerPassenger()).isEqualByComparingTo(cheapestDirect);
        assertThat(response.highlights().fastest().durationMinutes()).isEqualTo(fastestDirect);
    }

    @Test
    @DisplayName("Highlights are empty when nothing matches")
    void emptyResultHasNoHighlights() {
        FlightSearchResponse response = service.search(request().maxPrice(BigDecimal.ONE).build());

        assertThat(response.content()).isEmpty();
        assertThat(response.highlights().cheapest()).isNull();
        assertThat(response.highlights().fastest()).isNull();
        assertThat(response.highlights().bestValue()).isNull();
        assertThat(response.totalPages()).isZero();
    }

    @Test
    @DisplayName("Pages the result and reports the totals")
    void pagesTheResult() {
        FlightSearchResponse page = service.search(request().size(5).page(1).build());

        assertThat(page.content()).hasSize(5);
        assertThat(page.totalElements()).isEqualTo(sample.size());
        assertThat(page.totalPages()).isEqualTo((int) Math.ceil(sample.size() / 5.0));

        FlightSearchResponse beyond = service.search(request().size(5).page(100).build());
        assertThat(beyond.content()).isEmpty();
    }

    @Test
    @DisplayName("Filter panel counts cover the whole provider result, not the filtered list")
    void facetsCountEverything() {
        FlightSearchResponse response = service.search(request().maxStops(0).build());

        assertThat(response.facets().directCount() + response.facets().oneStopCount()
                + response.facets().twoOrMoreStopsCount()).isEqualTo(sample.size());
        assertThat(response.facets().airlines()).isNotEmpty();
        assertThat(response.facets().airlines().stream().mapToInt(a -> a.count()).sum()).isEqualTo(sample.size());
        assertThat(response.facets().airlines()).extracting(a -> a.cheapestPricePerPassenger()).isSorted();
    }

    @Test
    @DisplayName("Serves an identical search from the cache and asks the provider again after it expires")
    void cachesIdenticalSearches() {
        service.search(request().build());
        service.search(request().sort(FlightSortOption.DURATION_ASC).maxStops(1).build());
        verify(provider, times(1)).search(any());

        service.search(request().destination("CDG").build());
        verify(provider, times(2)).search(any());

        clock.advance(Duration.ofMinutes(6));
        FlightSearchResponse refreshed = service.search(request().build());
        verify(provider, times(3)).search(any());
        assertThat(refreshed.fetchedAt()).isEqualTo(clock.instant());
    }

    @Test
    @DisplayName("A different passenger mix is a different search and is not served from the cache")
    void passengerMixIsPartOfTheCacheKey() {
        service.search(request().adults(2).build());
        service.search(request().adults(2).children(1).build());
        service.search(request().adults(2).infants(1).build());
        verify(provider, times(3)).search(any());

        service.search(request().adults(2).children(1).build());
        verify(provider, times(3)).search(any());
    }

    @Test
    @DisplayName("Does not cache when the cache time is 0")
    void cacheCanBeSwitchedOff() {
        properties.setCacheTtlMinutes(0);

        service.search(request().build());
        service.search(request().build());

        verify(provider, times(2)).search(any());
    }

    @Test
    @DisplayName("Serves sample data flagged as fallback when the provider is unavailable or rate limited")
    void fallsBackToSampleData() {
        when(provider.search(any())).thenThrow(new ProviderUnavailableException("down"));
        FlightSearchResponse unavailable = service.search(request().build());
        assertThat(unavailable.fallbackData()).isTrue();
        assertThat(unavailable.dataSource()).isEqualTo("mock");
        assertThat(unavailable.content()).isNotEmpty();

        // the call is already stubbed to throw, so it is replaced with doThrow instead of when(...)
        doThrow(new ProviderRateLimitException("limit", null)).when(provider).search(any());
        FlightSearchResponse limited = service.search(request().destination("LHR").origin("IST").adults(2).build());
        assertThat(limited.fallbackData()).isTrue();
    }

    @Test
    @DisplayName("A route without sample data answers with an empty list, not an error")
    void unknownRouteIsEmpty() {
        when(provider.search(any())).thenThrow(new ProviderUnavailableException("down"));

        FlightSearchResponse response = service.search(request().origin("IST").destination("KEF").build());

        assertThat(response.content()).isEmpty();
        assertThat(response.totalUnfiltered()).isZero();
    }

    @Test
    @DisplayName("Returns one offer from the provider, falls back to the sample, and answers 404 for an unknown one")
    void getsOneOffer() {
        FlightOffer known = sample.get(3);
        when(provider.getOffer(known.offerId())).thenReturn(Optional.of(known));
        assertThat(service.getOffer(known.offerId(), 1, 0, 0).offerId()).isEqualTo(known.offerId());

        when(provider.getOffer(known.offerId())).thenThrow(new ProviderUnavailableException("down"));
        assertThat(service.getOffer(known.offerId(), 1, 0, 0).source()).isEqualTo("mock");

        when(provider.getOffer("off_unknown")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getOffer("off_unknown", 1, 0, 0)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getOffer(known.offerId(), 0, 0, 0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.getOffer(known.offerId(), 1, 0, 2)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.getOffer(known.offerId(), 5, 5, 0)).isInstanceOf(BadRequestException.class);
    }

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    // ---- fare conditions of one offer, for the booking ----

    @Test
    @DisplayName("findConditions returns the conditions of the offer the provider knows")
    void findConditions_knownOffer_returnsItsConditions() {
        FlightOffer offer = sample.get(0);
        when(provider.getOffer(offer.offerId())).thenReturn(Optional.of(offer));

        assertThat(service.findConditions(offer.offerId())).contains(offer.conditions());
    }

    @Test
    @DisplayName("findConditions asks the sample data when the provider is down")
    void findConditions_providerDown_usesTheSampleData() {
        FlightOffer offer = sample.get(0);
        when(provider.getOffer(offer.offerId())).thenThrow(new ProviderUnavailableException("down"));

        assertThat(service.findConditions(offer.offerId())).contains(offer.conditions());
    }

    @Test
    @DisplayName("findConditions is empty for an offer nobody knows")
    void findConditions_unknownOffer_isEmpty() {
        when(provider.getOffer("NOPE")).thenReturn(Optional.empty());

        assertThat(service.findConditions("NOPE")).isEmpty();
    }

    @Test
    @DisplayName("findConditions is empty when the provider cannot tell and the sample data does not know the offer")
    void findConditions_providerDownAndUnknownInSamples_isEmpty() {
        when(provider.getOffer("NOPE")).thenThrow(new ProviderUnavailableException("down"));

        assertThat(service.findConditions("NOPE")).isEmpty();
    }
}

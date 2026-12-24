package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.PackageRequest;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.entity.ReviewStatus;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.PackageMapper;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.repository.TravelPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.core.JdbcTemplate;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PackageServiceTest {

    @Mock
    private TravelPackageRepository travelPackageRepository;

    @Mock
    private PackageMapper packageMapper;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private HotelService hotelService;

    @Mock
    private ActivityRepository activityRepository;

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private BookingProperties bookingProperties;

    @Mock
    private Clock clock;

    @Mock
    private com.travelplatform.service.PackageCapacityService packageCapacityService;

    @Mock
    private com.travelplatform.repository.BookingRepository bookingRepository;

    @Mock
    private com.travelplatform.service.CurrentUserProvider currentUserProvider;

    @InjectMocks
    private PackageService packageService;

    private TravelPackage travelPackage;
    private PackageResponse response;

    @BeforeEach
    void setUp() {
        lenient().when(bookingProperties.getServiceZone()).thenReturn("Europe/Istanbul");
        lenient().when(clock.withZone(any(ZoneId.class))).thenReturn(
                Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        travelPackage = TravelPackage.builder()
                .id(1L)
                .title("Istanbul Getaway")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(LocalDate.of(2027, 1, 10), 20)))
                .build();
        response = PackageResponse.builder().id(1L).title("Istanbul Getaway").build();
    }

    @Test
    void searchNormalizesFiltersAndReturnsMappedPackages() {
        when(travelPackageRepository.findByActiveTrueOrderByTitleAsc())
                .thenReturn(List.of(travelPackage));
        when(reviewRepository.aggregatesForPackages(Set.of(1L), ReviewStatus.PUBLISHED)).thenReturn(List.of());
        when(packageMapper.toResponse(eq(travelPackage), anyMap(), anyMap(), any(RatingResponse.class)))
                .thenReturn(response);

        List<PackageResponse> result = packageService.search(" Istanbul ", " Getaway ");

        assertThat(result).containsExactly(response);
        verify(travelPackageRepository).findByActiveTrueOrderByTitleAsc();
        verify(reviewRepository).aggregatesForPackages(Set.of(1L), ReviewStatus.PUBLISHED);
    }

    @Test
    void getByIdThrowsWhenPackageDoesNotExist() {
        when(travelPackageRepository.findByIdAndActiveTrue(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> packageService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Package not found with id: 99");
    }

    @Test
    void aTravellerCanStillOpenABookedPackageThatIsOffSale() {
        when(travelPackageRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.empty());
        when(travelPackageRepository.findById(1L)).thenReturn(Optional.of(travelPackage));
        when(currentUserProvider.currentUserId()).thenReturn(8L);
        when(bookingRepository.existsByUserIdAndPackageIdAndStatusIn(eq(8L), eq(1L), any())).thenReturn(true);
        when(reviewRepository.aggregateForPackage(1L, ReviewStatus.PUBLISHED)).thenReturn(aggregate(4.0, 1L));
        when(packageMapper.toResponse(eq(travelPackage), anyMap(), anyMap(), any(RatingResponse.class)))
                .thenReturn(response);

        assertThat(packageService.getById(1L).getDepartures()).isEmpty();
    }

    @Test
    void aPackageThatIsOffSaleStaysHiddenFromEveryoneElse() {
        when(travelPackageRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.empty());
        when(travelPackageRepository.findById(1L)).thenReturn(Optional.of(travelPackage));
        when(currentUserProvider.currentUserId()).thenReturn(9L);

        assertThatThrownBy(() -> packageService.getById(1L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getByIdLoadsStoredHotelDetailsForThePackageResponse() {
        travelPackage.setHotels(Set.of(new TravelPackage.PackageHotel(7L, (short) 2)));
        HotelSummaryResponse hotel = HotelSummaryResponse.builder()
                .hotelId(7L)
                .name("Istanbul Grand Hotel")
                .build();
        when(travelPackageRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(travelPackage));
        when(hotelService.getStoredHotel(7L)).thenReturn(hotel);
        when(reviewRepository.aggregateForPackage(1L, ReviewStatus.PUBLISHED)).thenReturn(aggregate(4.5, 2L));
        when(packageMapper.toResponse(eq(travelPackage), anyMap(), anyMap(), any(RatingResponse.class)))
                .thenAnswer(invocation -> {
                    Map<Long, HotelSummaryResponse> hotelDetails = invocation.getArgument(1);
                    assertThat(hotelDetails).containsEntry(7L, hotel);
                    RatingResponse rating = invocation.getArgument(3);
                    assertThat(rating.getAverage()).isEqualTo(4.5);
                    assertThat(rating.getCount()).isEqualTo(2);
                    return response;
                });

        assertThat(packageService.getById(1L)).isSameAs(response);
        verify(hotelService).getStoredHotel(7L);
    }

    @Test
    void searchReturnsNoRatingWhenPackageHasNoPublishedReviews() {
        when(travelPackageRepository.findByActiveTrueOrderByTitleAsc()).thenReturn(List.of(travelPackage));
        when(reviewRepository.aggregatesForPackages(Set.of(1L), ReviewStatus.PUBLISHED)).thenReturn(List.of());
        when(packageMapper.toResponse(eq(travelPackage), anyMap(), anyMap(), any(RatingResponse.class)))
                .thenAnswer(invocation -> {
                    RatingResponse rating = invocation.getArgument(3);
                    assertThat(rating.getAverage()).isNull();
                    assertThat(rating.getCount()).isZero();
                    return response;
                });

        assertThat(packageService.search(null, null)).containsExactly(response);
    }

    @Test
    void searchHidesPackagesWhenEveryDepartureDateHasArrived() {
        travelPackage.setDepartures(Set.of(
                new TravelPackage.PackageDeparture(LocalDate.of(2026, 12, 15), 20)));
        when(travelPackageRepository.findByActiveTrueOrderByTitleAsc()).thenReturn(List.of(travelPackage));

        assertThat(packageService.search(null, null)).isEmpty();
    }

    @Test
    void searchHidesPackagesWithoutDepartureDates() {
        travelPackage.setDepartures(Set.of());
        when(travelPackageRepository.findByActiveTrueOrderByTitleAsc()).thenReturn(List.of(travelPackage));

        assertThat(packageService.search(null, null)).isEmpty();
    }

    @Test
    void deactivateDepartedPackagesUsesTodayInTheBookingTimeZone() {
        when(travelPackageRepository.deactivatePackagesWithoutUpcomingDepartures(LocalDate.of(2026, 12, 15)))
                .thenReturn(1);

        assertThat(packageService.deactivateDepartedPackages()).isEqualTo(1);
        verify(travelPackageRepository).deactivatePackagesWithoutUpcomingDepartures(LocalDate.of(2026, 12, 15));
    }

    @Test
    void createRejectsActivityOutsidePackageDateRange() {
        PackageRequest request = new PackageRequest();
        request.setDurationDays((short) 3);
        request.setCurrency("EUR");
        PackageRequest.ActivityRequest activity = new PackageRequest.ActivityRequest();
        activity.setActivityId(7L);
        activity.setDayNumber((short) 4);
        request.setActivities(List.of(activity));
        request.setDepartures(List.of(departure(LocalDate.of(2027, 1, 10), 20)));

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot exceed package duration");
    }

    @Test
    void createRejectsCurrencyDifferentFromSystemCurrency() {
        PackageRequest request = new PackageRequest();
        request.setCurrency("USD");

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Package currency must be EUR");
    }

    @Test
    void createRejectsAnEmptyFlightRow() {
        PackageRequest request = new PackageRequest();
        request.setCurrency("EUR");
        request.setFlights(List.of(new PackageRequest.FlightRequest()));

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("needs an ID or flight details");
    }

    @Test
    void createRejectsDuplicateItineraryDisplayOrdersAcrossItemTypes() {
        PackageRequest request = new PackageRequest();
        request.setCurrency("EUR");
        PackageRequest.FlightRequest flight = new PackageRequest.FlightRequest();
        flight.setOrigin("IST");
        flight.setDestination("FCO");
        flight.setDisplayOrder(0);
        PackageRequest.HotelRequest hotel = new PackageRequest.HotelRequest();
        hotel.setHotelId(7L);
        hotel.setNights((short) 2);
        hotel.setDisplayOrder(0);
        request.setFlights(List.of(flight));
        request.setHotels(List.of(hotel));

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("display orders must be unique");
    }

    @Test
    void createRejectsDuplicateDepartureDates() {
        PackageRequest request = new PackageRequest();
        request.setCurrency("EUR");
        request.setDepartures(List.of(
                departure(LocalDate.of(2027, 1, 10), 20),
                departure(LocalDate.of(2027, 1, 10), 25)));

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("A departure date can only be added once");
    }

    @Test
    void createRejectsDepartureDateThatHasArrived() {
        PackageRequest request = new PackageRequest();
        request.setCurrency("EUR");
        request.setDepartures(List.of(departure(LocalDate.of(2026, 12, 15), 20)));

        assertThatThrownBy(() -> packageService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must be in the future");
    }

    @Test
    void deleteSoftDeletesPackage() {
        when(travelPackageRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(travelPackage));
        when(travelPackageRepository.save(any(TravelPackage.class))).thenReturn(travelPackage);

        packageService.delete(1L);

        assertThat(travelPackage.isActive()).isFalse();
        verify(travelPackageRepository).save(travelPackage);
    }

    private static ReviewRepository.TargetRatingAggregate aggregate(double average, long count) {
        return new ReviewRepository.TargetRatingAggregate() {
            @Override
            public Long getTargetId() {
                return 1L;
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

    private static PackageRequest.DepartureRequest departure(LocalDate date, int capacity) {
        PackageRequest.DepartureRequest departure = new PackageRequest.DepartureRequest();
        departure.setDepartureDate(date);
        departure.setCapacity(capacity);
        return departure;
    }
}

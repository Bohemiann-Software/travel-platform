package com.travelplatform.service;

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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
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

    @InjectMocks
    private PackageService packageService;

    private TravelPackage travelPackage;
    private PackageResponse response;

    @BeforeEach
    void setUp() {
        travelPackage = TravelPackage.builder()
                .id(1L)
                .title("Istanbul Getaway")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .active(true)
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
    void createRejectsActivityOutsidePackageDateRange() {
        PackageRequest request = new PackageRequest();
        request.setDurationDays((short) 3);
        request.setCurrency("EUR");
        PackageRequest.ActivityRequest activity = new PackageRequest.ActivityRequest();
        activity.setActivityId(7L);
        activity.setDayNumber((short) 4);
        request.setActivities(List.of(activity));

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
}

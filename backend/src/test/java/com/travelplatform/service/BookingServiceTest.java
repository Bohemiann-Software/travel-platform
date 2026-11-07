package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-07T10:00:00Z");
    private static final Long USER_ID = 7L;

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingTransitioner bookingTransitioner;
    @Mock
    private CurrentUserProvider currentUserProvider;
    @Mock
    private BookingNumberGenerator bookingNumberGenerator;

    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        lenient().when(currentUserProvider.currentUserId()).thenReturn(USER_ID);
        bookingService = new BookingService(bookingRepository, bookingTransitioner, new BookingMapper(),
                currentUserProvider, bookingNumberGenerator, new BookingProperties(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void stubSaveAndNumber() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA");
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });
    }

    private CreateBookingRequest.CreateBookingRequestBuilder flightRequest() {
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .travelerCount(2)
                .serviceStartDate(LocalDate.of(2026, 12, 1))
                .serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY");
    }

    private Booking storedBooking(Long id, BookingStatus status) {
        Booking booking = Booking.builder()
                .bookingNumber("PRN-" + id)
                .userId(USER_ID)
                .itemType(BookingItemType.FLIGHT)
                .externalOfferId("OFFER-1")
                .status(status)
                .travelerCount((short) 2)
                .serviceStartDate(LocalDate.of(2026, 12, 1))
                .serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("1500.00"))
                .currency("TRY")
                .expiresAt(NOW.plusSeconds(1800))
                .build();
        booking.setId(id);
        return booking;
    }

    // ---- create: happy paths ----

    @Test
    @DisplayName("create saves a flight booking as PENDING_PAYMENT with owner, number and expiry 30 minutes ahead")
    void create_flight_savesPendingPaymentWithExpiryAndNumber() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(flightRequest().build());

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getBookingNumber()).isEqualTo("PRN-AAAA");
        assertThat(saved.getExpiresAt()).isEqualTo(Instant.parse("2026-11-07T10:30:00Z"));
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("1500.00");
        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(response.getBookingNumber()).isEqualTo("PRN-AAAA");
    }

    @Test
    @DisplayName("create accepts a hotel booking with a hotel id")
    void create_hotelWithHotelId_ok() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(CreateBookingRequest.builder()
                .itemType(BookingItemType.HOTEL).hotelId(3L).travelerCount(2)
                .serviceStartDate(LocalDate.of(2026, 12, 1)).serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("900.00")).currency("TRY").build());

        assertThat(response.getHotelId()).isEqualTo(3L);
    }

    @Test
    @DisplayName("create accepts a hotel booking with only an external offer id")
    void create_hotelWithOnlyExternalOffer_ok() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(CreateBookingRequest.builder()
                .itemType(BookingItemType.HOTEL).externalOfferId("HOTEL-OFFER-9").travelerCount(1)
                .serviceStartDate(LocalDate.of(2026, 12, 1)).serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("900.00")).currency("TRY").build());

        assertThat(response.getExternalOfferId()).isEqualTo("HOTEL-OFFER-9");
    }

    @Test
    @DisplayName("create accepts a package booking with a package id")
    void create_packageWithPackageId_ok() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(CreateBookingRequest.builder()
                .itemType(BookingItemType.PACKAGE).packageId(4L).travelerCount(2)
                .serviceStartDate(LocalDate.of(2026, 12, 1)).serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("5000.00")).currency("TRY").build());

        assertThat(response.getPackageId()).isEqualTo(4L);
    }

    // ---- create: item type rules ----

    private void assertRejected(CreateBookingRequest request) {
        assertThatThrownBy(() -> bookingService.create(request)).isInstanceOf(BadRequestException.class);
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    @DisplayName("create rejects a hotel booking with neither hotel id nor external offer")
    void create_hotelWithNeitherIdNorOffer_throwsBadRequest() {
        assertRejected(flightRequest().itemType(BookingItemType.HOTEL).externalOfferId(null).build());
    }

    @Test
    @DisplayName("create rejects a flight booking without an external offer")
    void create_flightWithoutOffer_throwsBadRequest() {
        assertRejected(flightRequest().externalOfferId(null).build());
    }

    @Test
    @DisplayName("create rejects a package booking without a package id")
    void create_packageWithoutPackageId_throwsBadRequest() {
        assertRejected(flightRequest().itemType(BookingItemType.PACKAGE).externalOfferId(null).build());
    }

    @Test
    @DisplayName("create rejects a flight booking that carries a hotel id")
    void create_flightWithHotelId_throwsBadRequest() {
        assertRejected(flightRequest().hotelId(3L).build());
    }

    @Test
    @DisplayName("create rejects a package booking that carries an external offer id")
    void create_packageWithExternalOffer_throwsBadRequest() {
        assertRejected(flightRequest().itemType(BookingItemType.PACKAGE).packageId(4L).build());
    }

    // ---- create: dates ----

    @Test
    @DisplayName("create accepts a service that starts today")
    void create_startDateToday_ok() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(flightRequest()
                .serviceStartDate(LocalDate.of(2026, 11, 7)).serviceEndDate(LocalDate.of(2026, 11, 7)).build());

        assertThat(response.getServiceStartDate()).isEqualTo(LocalDate.of(2026, 11, 7));
    }

    @Test
    @DisplayName("create rejects a service that started yesterday")
    void create_startDateYesterday_throwsBadRequest() {
        assertRejected(flightRequest().serviceStartDate(LocalDate.of(2026, 11, 6)).build());
    }

    @Test
    @DisplayName("create rejects an end date before the start date")
    void create_endBeforeStart_throwsBadRequest() {
        assertRejected(flightRequest()
                .serviceStartDate(LocalDate.of(2026, 12, 5)).serviceEndDate(LocalDate.of(2026, 12, 1)).build());
    }

    // ---- create: booking number collisions ----

    @Test
    @DisplayName("create generates a new number when the first one is already taken")
    void create_numberCollision_retriesThenSucceeds() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA", "PRN-BBBB");
        when(bookingRepository.existsByBookingNumber("PRN-AAAA")).thenReturn(true);
        when(bookingRepository.existsByBookingNumber("PRN-BBBB")).thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.create(flightRequest().build());

        assertThat(response.getBookingNumber()).isEqualTo("PRN-BBBB");
    }

    @Test
    @DisplayName("create gives up with IllegalStateException after three taken numbers")
    void create_numberCollisionThreeTimes_throwsIllegalState() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA", "PRN-BBBB", "PRN-CCCC");
        when(bookingRepository.existsByBookingNumber(anyString())).thenReturn(true);

        assertThatThrownBy(() -> bookingService.create(flightRequest().build()))
                .isInstanceOf(IllegalStateException.class);
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    // ---- get and list ----

    @Test
    @DisplayName("getById returns the caller's own booking")
    void getById_ownBooking_returnsResponse() {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(storedBooking(5L, BookingStatus.PENDING_PAYMENT)));

        BookingResponse response = bookingService.getById(5L);

        assertThat(response.getId()).isEqualTo(5L);
        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test
    @DisplayName("getById throws ResourceNotFoundException for another user's or a missing booking")
    void getById_otherUsersOrMissing_throwsResourceNotFound() {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getById(5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Booking not found with id: 5");
    }

    @Test
    @DisplayName("listForCurrentUser returns the caller's bookings in repository order (newest first)")
    void listForCurrentUser_returnsMappedListNewestFirst() {
        when(bookingRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of(
                storedBooking(2L, BookingStatus.CONFIRMED), storedBooking(1L, BookingStatus.PENDING_PAYMENT)));

        List<BookingResponse> result = bookingService.listForCurrentUser();

        assertThat(result).extracting(BookingResponse::getId).containsExactly(2L, 1L);
    }

    @Test
    @DisplayName("listForCurrentUser returns an empty list when the caller has no bookings")
    void listForCurrentUser_none_returnsEmptyList() {
        when(bookingRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of());

        assertThat(bookingService.listForCurrentUser()).isEmpty();
    }
}

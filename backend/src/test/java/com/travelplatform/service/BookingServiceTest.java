package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.dto.response.BookingResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.BookingMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.BookingEmailData;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.gateway.model.HotelSearchQuery;
import com.travelplatform.service.pricing.BookingPriceResolver;
import com.travelplatform.service.pricing.Quote;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
    @Mock
    private BookingPriceResolver bookingPriceResolver;
    @Mock
    private PackageCapacityService packageCapacityService;
    @Mock
    private HotelService hotelService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailService emailService;

    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        lenient().when(currentUserProvider.currentUserId()).thenReturn(USER_ID);
        bookingService = new BookingService(bookingRepository, bookingTransitioner, new BookingMapper(),
                currentUserProvider, bookingNumberGenerator, new BookingProperties(),
                Clock.fixed(NOW, ZoneOffset.UTC), bookingPriceResolver,
                packageCapacityService, hotelService, userRepository, emailService);
        // Unless a test says otherwise, the price is the one in the request.
        lenient().when(bookingPriceResolver.quote(any(CreateBookingRequest.class))).thenAnswer(inv -> {
            CreateBookingRequest request = inv.getArgument(0);
            return new Quote(request.getTotalAmount(), request.getCurrency());
        });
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
    @DisplayName("create saves a flight booking as PENDING_PAYMENT with owner, number and expiry 24 hours ahead")
    void create_flight_savesPendingPaymentWithExpiryAndNumber() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(flightRequest().build());

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getBookingNumber()).isEqualTo("PRN-AAAA");
        assertThat(saved.getExpiresAt()).isEqualTo(Instant.parse("2026-11-08T10:00:00Z"));
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("1500.00");
        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(response.getBookingNumber()).isEqualTo("PRN-AAAA");
    }

    // ---- create: the fare rules of a flight come from the server ----

    private Booking savedBooking() {
        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("create keeps the fare conditions that came with the price")
    void create_flight_keepsTheFareConditionsOfTheQuote() {
        stubSaveAndNumber();
        Map<String, Object> conditions = Map.of("refundAllowed", false);
        when(bookingPriceResolver.quote(any(CreateBookingRequest.class)))
                .thenReturn(new Quote(new BigDecimal("1500.00"), "TRY", conditions, Map.of()));

        bookingService.create(flightRequest().build());

        assertThat(savedBooking().getFareConditions()).isEqualTo(conditions);
    }

    @Test
    @DisplayName("create writes the terms of the quote over what the client sent")
    void create_termsOfTheQuoteReplaceTheClientsOnes() {
        stubSaveAndNumber();
        when(bookingPriceResolver.quote(any(CreateBookingRequest.class)))
                .thenReturn(new Quote(new BigDecimal("1500.00"), "TRY", null, Map.of("refundable", false)));

        bookingService.create(flightRequest()
                .snapshotDetails(Map.of("refundable", true, "route", "IST-LHR"))
                .build());

        assertThat(savedBooking().getSnapshotDetails())
                .containsEntry("refundable", false)
                .containsEntry("route", "IST-LHR");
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

    private CreateBookingRequest.CreateBookingRequestBuilder providerHotelRequest(java.util.Map<String, Object> snapshot) {
        return CreateBookingRequest.builder()
                .itemType(BookingItemType.HOTEL).externalOfferId("HOTEL-OFFER-9").travelerCount(1)
                .serviceStartDate(LocalDate.of(2026, 12, 1)).serviceEndDate(LocalDate.of(2026, 12, 5))
                .totalAmount(new BigDecimal("900.00")).currency("TRY").snapshotDetails(snapshot);
    }

    private static com.travelplatform.entity.Hotel storedHotel(long id) {
        com.travelplatform.entity.Hotel hotel = com.travelplatform.entity.Hotel.builder().build();
        hotel.setId(id);
        return hotel;
    }

    @Test
    @DisplayName("create stores the provider hotel locally and puts its id on the booking")
    void create_providerHotel_storesHotelAndSetsHotelId() {
        stubSaveAndNumber();
        when(hotelService.ensureStoredForBooking("LITEAPI", "lp123", "Millennium Golden Horn",
                new HotelSearchQuery("Istanbul", null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), 1, 2, "TRY")))
                .thenReturn(storedHotel(42L));

        BookingResponse response = bookingService.create(providerHotelRequest(java.util.Map.of(
                "source", "LITEAPI", "externalId", "lp123",
                "hotelName", "Millennium Golden Horn", "city", "Istanbul", "rooms", 2)).build());

        assertThat(response.getHotelId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("create keeps a given hotel id and does not store anything")
    void create_withHotelId_doesNotStoreHotel() {
        stubSaveAndNumber();

        bookingService.create(providerHotelRequest(java.util.Map.of(
                "source", "LITEAPI", "externalId", "lp123", "hotelName", "X")).hotelId(3L).build());

        verify(hotelService, never()).ensureStoredForBooking(anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("create still books when the snapshot has no hotel name, only without a hotel id")
    void create_incompleteSnapshot_bookingWithoutHotelId() {
        stubSaveAndNumber();

        BookingResponse response = bookingService.create(providerHotelRequest(java.util.Map.of(
                "source", "LITEAPI", "externalId", "lp123")).build());

        assertThat(response.getHotelId()).isNull();
        verify(hotelService, never()).ensureStoredForBooking(anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("create still books when the hotel cannot be stored")
    void create_hotelStoreFails_bookingWithoutHotelId() {
        stubSaveAndNumber();
        when(hotelService.ensureStoredForBooking(anyString(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("db down"));

        BookingResponse response = bookingService.create(providerHotelRequest(java.util.Map.of(
                "source", "LITEAPI", "externalId", "lp123", "hotelName", "X")).build());

        assertThat(response.getHotelId()).isNull();
    }

    @Test
    @DisplayName("create reads the hotel again when a parallel request stored it first")
    void create_hotelStoredInParallel_retriesOnce() {
        stubSaveAndNumber();
        when(hotelService.ensureStoredForBooking(anyString(), anyString(), anyString(), any()))
                .thenThrow(new DataIntegrityViolationException("uq_hotels_source_external_id"))
                .thenReturn(storedHotel(7L));

        BookingResponse response = bookingService.create(providerHotelRequest(java.util.Map.of(
                "source", "LITEAPI", "externalId", "lp123", "hotelName", "X")).build());

        assertThat(response.getHotelId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("create accepts a package booking with a package id")
    void create_packageWithPackageId_ok() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA");
        when(packageCapacityService.saveIfSeatsLeft(any(Booking.class), any(), any())).thenAnswer(inv -> inv.getArgument(0));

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

    @Test
    @DisplayName("create rejects a hotel stay with no night (check-out on the check-in day)")
    void create_hotelWithoutANight_throwsBadRequest() {
        assertRejected(flightRequest().itemType(BookingItemType.HOTEL)
                .serviceStartDate(LocalDate.of(2026, 12, 1)).serviceEndDate(LocalDate.of(2026, 12, 1)).build());
    }

    // ---- create: price ----

    @Test
    @DisplayName("create stores the price the server quoted, not the one the client sent")
    void create_usesQuotedPrice() {
        stubSaveAndNumber();
        CreateBookingRequest request = flightRequest().totalAmount(new BigDecimal("1.00")).currency("TRY").build();
        when(bookingPriceResolver.quote(request)).thenReturn(new Quote(new BigDecimal("2000.00"), "EUR"));

        BookingResponse response = bookingService.create(request);

        assertThat(response.getTotalAmount()).isEqualByComparingTo("2000.00");
        assertThat(response.getCurrency()).isEqualTo("EUR");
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

    @Test
    @DisplayName("create retries with a new number when the insert hits the unique constraint at the same moment")
    void create_numberTakenBetweenCheckAndInsert_retriesThenSucceeds() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA", "PRN-BBBB");
        // free at the check, taken when we look again after the failed insert
        when(bookingRepository.existsByBookingNumber("PRN-AAAA")).thenReturn(false, true);
        when(bookingRepository.existsByBookingNumber("PRN-BBBB")).thenReturn(false);
        when(bookingRepository.save(any(Booking.class)))
                .thenThrow(new DataIntegrityViolationException("unique violation"))
                .thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.create(flightRequest().build());

        assertThat(response.getBookingNumber()).isEqualTo("PRN-BBBB");
    }

    @Test
    @DisplayName("create rethrows an insert failure that is not a booking number collision")
    void create_insertFailsForAnotherReason_isRethrown() {
        when(bookingNumberGenerator.next()).thenReturn("PRN-AAAA");
        when(bookingRepository.existsByBookingNumber("PRN-AAAA")).thenReturn(false);
        when(bookingRepository.save(any(Booking.class))).thenThrow(new DataIntegrityViolationException("fk"));

        assertThatThrownBy(() -> bookingService.create(flightRequest().build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- dates use the service time zone (Europe/Istanbul), not UTC ----

    private BookingService serviceAt(String instant) {
        return new BookingService(bookingRepository, bookingTransitioner, new BookingMapper(),
                currentUserProvider, bookingNumberGenerator, new BookingProperties(),
                Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), bookingPriceResolver, packageCapacityService,
                hotelService, userRepository, emailService);
    }

    @Test
    @DisplayName("22:00 UTC on 7 Nov is already 8 Nov in Istanbul, so a service starting 7 Nov is in the past")
    void create_startDateIsYesterdayInIstanbul_throwsBadRequest() {
        BookingService lateEvening = serviceAt("2026-11-07T22:00:00Z");

        assertThatThrownBy(() -> lateEvening.create(flightRequest()
                .serviceStartDate(LocalDate.of(2026, 11, 7)).serviceEndDate(LocalDate.of(2026, 11, 9)).build()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("22:00 UTC on 7 Nov is 8 Nov in Istanbul, so a service starting 8 Nov is accepted")
    void create_startDateIsTodayInIstanbul_ok() {
        stubSaveAndNumber();
        BookingService lateEvening = serviceAt("2026-11-07T22:00:00Z");

        BookingResponse response = lateEvening.create(flightRequest()
                .serviceStartDate(LocalDate.of(2026, 11, 8)).serviceEndDate(LocalDate.of(2026, 11, 9)).build());

        assertThat(response.getServiceStartDate()).isEqualTo(LocalDate.of(2026, 11, 8));
    }

    @Test
    @DisplayName("completeFinished uses the Istanbul date, not the UTC date")
    void completeFinished_usesIstanbulDate() {
        when(bookingRepository.findIdsByStatusAndServiceEndDateBefore(
                BookingStatus.CONFIRMED, LocalDate.of(2026, 11, 8))).thenReturn(List.of(8L));

        int count = serviceAt("2026-11-07T22:00:00Z").completeFinished();

        assertThat(count).isEqualTo(1);
        verify(bookingTransitioner).apply(8L, BookingStatus.COMPLETED);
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
        when(bookingRepository.findByUserIdAndDeletedByUserAtIsNullOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of(
                storedBooking(2L, BookingStatus.CONFIRMED), storedBooking(1L, BookingStatus.PENDING_PAYMENT)));

        List<BookingResponse> result = bookingService.listForCurrentUser();

        assertThat(result).extracting(BookingResponse::getId).containsExactly(2L, 1L);
    }

    @Test
    @DisplayName("listForCurrentUser returns an empty list when the caller has no bookings")
    void listForCurrentUser_none_returnsEmptyList() {
        when(bookingRepository.findByUserIdAndDeletedByUserAtIsNullOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of());

        assertThat(bookingService.listForCurrentUser()).isEmpty();
    }

    // ---- cancel ----

    @Test
    @DisplayName("cancel moves the caller's own PENDING_PAYMENT booking to CANCELLED")
    void cancel_pendingPayment_ownBooking_transitionsToCancelled() {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(storedBooking(5L, BookingStatus.PENDING_PAYMENT)));
        when(bookingTransitioner.apply(5L, BookingStatus.CANCELLED))
                .thenReturn(storedBooking(5L, BookingStatus.CANCELLED));

        BookingResponse response = bookingService.cancel(5L);

        verify(bookingTransitioner).apply(5L, BookingStatus.CANCELLED);
        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    @DisplayName("cancel rejects a CONFIRMED booking with 409 until refunds exist, and changes nothing")
    void cancel_confirmed_throwsInvalidBookingState_andDoesNotTransition() {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(storedBooking(5L, BookingStatus.CONFIRMED)));

        assertThatThrownBy(() -> bookingService.cancel(5L)).isInstanceOf(InvalidBookingStateException.class);
        verify(bookingTransitioner, never()).apply(any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"COMPLETED", "EXPIRED", "CANCELLED"})
    @DisplayName("cancel rejects a booking that is already completed, expired or cancelled")
    void cancel_finalStatus_throwsInvalidBookingState(BookingStatus status) {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(storedBooking(5L, status)));

        assertThatThrownBy(() -> bookingService.cancel(5L)).isInstanceOf(InvalidBookingStateException.class);
        verify(bookingTransitioner, never()).apply(any(), any());
    }

    @Test
    @DisplayName("cancel throws ResourceNotFoundException for another user's booking and changes nothing")
    void cancel_otherUsersBooking_throwsResourceNotFound_andDoesNotTransition() {
        when(bookingRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.cancel(5L)).isInstanceOf(ResourceNotFoundException.class);
        verify(bookingTransitioner, never()).apply(any(), any());
    }

    // ---- confirm (internal, for the payment webhook) ----

    @Test
    @DisplayName("confirm asks the transitioner to move the booking to CONFIRMED and sends confirmation email")
    void confirm_pendingPayment_callsTransitionerWithConfirmed() {
        Booking confirmed = storedBooking(5L, BookingStatus.CONFIRMED);
        confirmed.setSnapshotDetails(Map.of("hotelName", "Grand Hotel"));
        User user = User.builder().email("ada@example.com").firstName("Ada").lastName("Lovelace").build();
        user.setId(USER_ID);
        when(bookingTransitioner.apply(5L, BookingStatus.CONFIRMED)).thenReturn(confirmed);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        bookingService.confirm(5L);

        verify(bookingTransitioner).apply(5L, BookingStatus.CONFIRMED);
        ArgumentCaptor<BookingEmailData> emailCaptor = ArgumentCaptor.forClass(BookingEmailData.class);
        verify(emailService).sendBookingConfirmation(emailCaptor.capture());
        BookingEmailData data = emailCaptor.getValue();
        assertThat(data.bookingId()).isEqualTo(5L);
        assertThat(data.bookingNumber()).isEqualTo("PRN-5");
        assertThat(data.userId()).isEqualTo(USER_ID);
        assertThat(data.recipientEmail().value()).isEqualTo("ada@example.com");
        assertThat(data.firstName()).isEqualTo("Ada");
        assertThat(data.itemTitle()).isEqualTo("Grand Hotel");
        assertThat(data.travelerCount()).isEqualTo(2);
        assertThat(data.totalAmount()).isEqualByComparingTo("1500.00");
        assertThat(data.currency()).isEqualTo("TRY");
    }

    @Test
    @DisplayName("confirm still succeeds when sending the confirmation email throws")
    void confirm_emailFailure_doesNotFailConfirmation() {
        Booking confirmed = storedBooking(5L, BookingStatus.CONFIRMED);
        User user = User.builder().email("ada@example.com").firstName("Ada").lastName("Lovelace").build();
        user.setId(USER_ID);
        when(bookingTransitioner.apply(5L, BookingStatus.CONFIRMED)).thenReturn(confirmed);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        doThrow(new RuntimeException("mail down")).when(emailService).sendBookingConfirmation(any());

        bookingService.confirm(5L);

        verify(bookingTransitioner).apply(5L, BookingStatus.CONFIRMED);
    }

    @Test
    @DisplayName("confirm lets InvalidBookingStateException through when the booking already expired")
    void confirm_expiredBooking_throwsInvalidBookingState() {
        when(bookingTransitioner.apply(5L, BookingStatus.CONFIRMED))
                .thenThrow(new InvalidBookingStateException("Cannot change booking from EXPIRED to CONFIRMED"));

        assertThatThrownBy(() -> bookingService.confirm(5L)).isInstanceOf(InvalidBookingStateException.class);
        verifyNoInteractions(emailService);
    }

    // ---- scheduled transitions ----

    @Test
    @DisplayName("expireOverdue moves every overdue PENDING_PAYMENT booking to EXPIRED and returns the count")
    void expireOverdue_transitionsEachOverdueId_returnsCount() {
        when(bookingRepository.findIdsByStatusAndExpiresAtLessThanEqual(BookingStatus.PENDING_PAYMENT, NOW))
                .thenReturn(List.of(1L, 2L, 3L));

        int count = bookingService.expireOverdue();

        assertThat(count).isEqualTo(3);
        verify(bookingTransitioner).apply(1L, BookingStatus.EXPIRED);
        verify(bookingTransitioner).apply(2L, BookingStatus.EXPIRED);
        verify(bookingTransitioner).apply(3L, BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("expireOverdue skips a booking that was changed concurrently and continues with the rest")
    void expireOverdue_oneOptimisticLockFailure_skipsAndContinues() {
        when(bookingRepository.findIdsByStatusAndExpiresAtLessThanEqual(BookingStatus.PENDING_PAYMENT, NOW))
                .thenReturn(List.of(1L, 2L, 3L));
        // lenient: id 1 is processed before the stubbed id 2, and strict stubs would flag that call
        lenient().when(bookingTransitioner.apply(2L, BookingStatus.EXPIRED))
                .thenThrow(new ObjectOptimisticLockingFailureException(Booking.class, 2L));

        int count = bookingService.expireOverdue();

        assertThat(count).isEqualTo(2);
        verify(bookingTransitioner).apply(1L, BookingStatus.EXPIRED);
        verify(bookingTransitioner).apply(3L, BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("expireOverdue skips a booking that was already confirmed by a payment and continues")
    void expireOverdue_oneInvalidState_skipsAndContinues() {
        when(bookingRepository.findIdsByStatusAndExpiresAtLessThanEqual(BookingStatus.PENDING_PAYMENT, NOW))
                .thenReturn(List.of(1L, 2L));
        when(bookingTransitioner.apply(1L, BookingStatus.EXPIRED))
                .thenThrow(new InvalidBookingStateException("Cannot change booking from CONFIRMED to EXPIRED"));

        int count = bookingService.expireOverdue();

        assertThat(count).isEqualTo(1);
        verify(bookingTransitioner).apply(2L, BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("completeFinished uses today's date from the clock and moves CONFIRMED bookings to COMPLETED")
    void completeFinished_usesTodayFromClock_andTransitionsToCompleted() {
        when(bookingRepository.findIdsByStatusAndServiceEndDateBefore(
                BookingStatus.CONFIRMED, LocalDate.of(2026, 11, 7))).thenReturn(List.of(8L, 9L));

        int count = bookingService.completeFinished();

        assertThat(count).isEqualTo(2);
        verify(bookingTransitioner).apply(8L, BookingStatus.COMPLETED);
        verify(bookingTransitioner).apply(9L, BookingStatus.COMPLETED);
    }

    @Test
    void create_flight_waitsOnlyAsLongAsTheFareIsHeld() {
        stubSaveAndNumber();
        when(bookingPriceResolver.quote(any())).thenReturn(new Quote(new BigDecimal("1500.00"), "TRY", null,
                Map.of(), NOW.plusSeconds(1800)));

        assertThat(bookingService.create(flightRequest().build()).getExpiresAt()).isEqualTo(NOW.plusSeconds(1800));
    }

    @Test
    void create_flight_keepsTheUsualWindowWhenTheHoldIsLongerOrAlreadyOver() {
        stubSaveAndNumber();
        for (Instant heldUntil : new Instant[] {NOW.plusSeconds(3 * 86400), NOW.minusSeconds(60)}) {
            when(bookingPriceResolver.quote(any())).thenReturn(new Quote(new BigDecimal("1500.00"), "TRY", null,
                    Map.of(), heldUntil));

            // the sample fares carry a time long gone, which must not expire a booking as it is made
            assertThat(bookingService.create(flightRequest().build()).getExpiresAt()).isEqualTo(NOW.plusSeconds(86400));
        }
    }
}

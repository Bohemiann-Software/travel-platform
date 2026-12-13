package com.travelplatform.service;

import com.travelplatform.dto.request.ItineraryItemRequest;
import com.travelplatform.dto.request.ReorderItemsRequest;
import com.travelplatform.dto.request.TripRequest;
import com.travelplatform.dto.response.ItineraryItemResponse;
import com.travelplatform.entity.ItineraryItem;
import com.travelplatform.entity.Trip;
import com.travelplatform.entity.TripDay;
import com.travelplatform.entity.User;
import com.travelplatform.entity.enums.ItineraryItemType;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.ItineraryMapper;
import com.travelplatform.repository.TripRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class TripServiceTest {

    private static final String OWNER_EMAIL = "traveler@example.com";

    private TripRepository tripRepository;
    private UserRepository userRepository;
    private JdbcTemplate jdbcTemplate;
    private TripService tripService;

    @BeforeEach
    void setUp() {
        tripRepository = mock(TripRepository.class);
        userRepository = mock(UserRepository.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        tripService = new TripService(
                tripRepository,
                userRepository,
                jdbcTemplate,
                new ItineraryMapper());
    }

    @Test
    void createTripCreatesOneDayForEveryDateIncludingStartAndEnd() {
        User owner = User.builder().email(OWNER_EMAIL).build();
        when(userRepository.findByEmail(OWNER_EMAIL)).thenReturn(Optional.of(owner));
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TripRequest request = tripRequest(
                LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 5));

        var response = tripService.createTrip(request, OWNER_EMAIL);

        assertThat(response.getDays()).hasSize(3);
        assertThat(response.getDays()).extracting(day -> day.getDayNumber())
                .containsExactly((short) 1, (short) 2, (short) 3);
        assertThat(response.getDays()).extracting(day -> day.getDayDate())
                .containsExactly(
                        LocalDate.of(2026, 12, 3),
                        LocalDate.of(2026, 12, 4),
                        LocalDate.of(2026, 12, 5));

        verify(tripRepository).save(any(Trip.class));
    }

    @Test
    void createTripRejectsEndDateBeforeStartDate() {
        TripRequest request = tripRequest(
                LocalDate.of(2026, 12, 5),
                LocalDate.of(2026, 12, 3));

        assertThatThrownBy(() -> tripService.createTrip(request, OWNER_EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be before");
    }

    @Test
    void getTripDoesNotExposeAnotherUsersTrip() {
        when(tripRepository.findByIdAndUser_Email(5L, OWNER_EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.getTrip(5L, OWNER_EMAIL))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Trip not found");
    }

    @Test
    void updateTripChangesTripDetails() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        when(tripRepository.save(trip)).thenReturn(trip);
        TripRequest request = tripRequest(trip.getStartDate(), trip.getEndDate());
        request.setTitle("Updated title");

        var response = tripService.updateTrip(1L, request, OWNER_EMAIL);

        assertThat(response.getTitle()).isEqualTo("Updated title");
    }

    @Test
    void updateTripRejectsChangingDatesWhenItemsExist() {
        Trip trip = tripWithOneDay();
        trip.getDays().get(0).getItems().add(item(trip.getDays().get(0), 10L, (short) 0));
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        TripRequest request = tripRequest(
                trip.getStartDate().minusDays(1),
                trip.getEndDate().plusDays(1));

        assertThatThrownBy(() -> tripService.updateTrip(1L, request, OWNER_EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("while itinerary items exist");
    }

    @Test
    void updateTripRegeneratesDaysWhenDateRangeChangesWithoutItems() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        when(tripRepository.save(trip)).thenReturn(trip);
        TripRequest request = tripRequest(
                trip.getStartDate().minusDays(1),
                trip.getEndDate().plusDays(1));

        var response = tripService.updateTrip(1L, request, OWNER_EMAIL);

        assertThat(response.getDays()).hasSize(3);
        assertThat(response.getDays()).extracting(day -> day.getDayDate())
                .containsExactly(
                        LocalDate.of(2026, 12, 2),
                        LocalDate.of(2026, 12, 3),
                        LocalDate.of(2026, 12, 4));
    }

    @Test
    void deleteTripDeletesOnlyTripFoundForOwner() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));

        tripService.deleteTrip(1L, OWNER_EMAIL);

        verify(tripRepository).delete(trip);
    }

    @Test
    void addUnlinkedItemDefaultsToActivityAndRequiresTitle() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));

        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setTitle("Visit the old town");

        ItineraryItemResponse response = tripService.addItem(1L, (short) 1, request, OWNER_EMAIL);

        assertThat(response.getItemType()).isEqualTo(ItineraryItemType.ACTIVITY);
        assertThat(response.getActivityId()).isNull();
        assertThat(response.getHotelId()).isNull();
        assertThat(response.getBookingId()).isNull();
        assertThat(response.getTitle()).isEqualTo("Visit the old town");
        assertThat(response.getPosition()).isZero();
    }

    @Test
    void addUnlinkedItemRejectsBlankTitle() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setTitle("  ");

        assertThatThrownBy(() -> tripService.addItem(1L, (short) 1, request, OWNER_EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("title is required");
    }

    @Test
    void addHotelItemSetsHotelTypeAndValidatesHotelReference() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM hotels WHERE id = ?", Long.class, 77L)).thenReturn(1L);
        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setHotelId(77L);

        ItineraryItemResponse response = tripService.addItem(1L, (short) 1, request, OWNER_EMAIL);

        assertThat(response.getItemType()).isEqualTo(ItineraryItemType.HOTEL);
        assertThat(response.getHotelId()).isEqualTo(77L);
        assertThat(response.getTitle()).isNull();
    }

    @Test
    void addActivityItemSetsActivityTypeAndValidatesActiveActivity() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activities WHERE id = ? AND active = TRUE",
                Long.class,
                88L)).thenReturn(1L);
        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setActivityId(88L);

        ItineraryItemResponse response = tripService.addItem(1L, (short) 1, request, OWNER_EMAIL);

        assertThat(response.getItemType()).isEqualTo(ItineraryItemType.ACTIVITY);
        assertThat(response.getActivityId()).isEqualTo(88L);
    }

    @Test
    void addActivityItemRejectsMismatchedExplicitType() {
        Trip trip = tripWithOneDay();
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setItemType(ItineraryItemType.HOTEL);
        request.setActivityId(88L);

        assertThatThrownBy(() -> tripService.addItem(1L, (short) 1, request, OWNER_EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must match");
    }

    @Test
    void updateItemChangesContentWithoutChangingItsPosition() {
        Trip trip = tripWithOneDay();
        TripDay day = trip.getDays().get(0);
        ItineraryItem existingItem = item(day, 10L, (short) 2);
        day.getItems().add(existingItem);
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        ItineraryItemRequest request = new ItineraryItemRequest();
        request.setItemType(ItineraryItemType.FLIGHT);
        request.setTitle("Flight to Rome");
        request.setNotes("Departure at 09:00");

        ItineraryItemResponse response = tripService.updateItem(
                1L, (short) 1, 10L, request, OWNER_EMAIL);

        assertThat(response.getItemType()).isEqualTo(ItineraryItemType.FLIGHT);
        assertThat(response.getTitle()).isEqualTo("Flight to Rome");
        assertThat(response.getNotes()).isEqualTo("Departure at 09:00");
        assertThat(response.getPosition()).isEqualTo((short) 2);
    }

    @Test
    void reorderItemsRequiresEveryItemExactlyOnce() {
        Trip trip = tripWithOneDay();
        TripDay day = trip.getDays().get(0);
        day.getItems().add(item(day, 10L, (short) 0));
        day.getItems().add(item(day, 11L, (short) 1));
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        ReorderItemsRequest request = new ReorderItemsRequest();
        request.setItemIds(List.of(10L, 10L));

        assertThatThrownBy(() -> tripService.reorderItems(1L, (short) 1, request, OWNER_EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("every item");
    }

    @Test
    void reorderItemsUpdatesPositionsInRequestedOrder() {
        Trip trip = tripWithOneDay();
        TripDay day = trip.getDays().get(0);
        day.getItems().add(item(day, 10L, (short) 0));
        day.getItems().add(item(day, 11L, (short) 1));
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));
        ReorderItemsRequest request = new ReorderItemsRequest();
        request.setItemIds(List.of(11L, 10L));

        List<ItineraryItemResponse> result = tripService.reorderItems(1L, (short) 1, request, OWNER_EMAIL);

        assertThat(result).extracting(ItineraryItemResponse::getId).containsExactly(11L, 10L);
        assertThat(result).extracting(ItineraryItemResponse::getPosition).containsExactly((short) 0, (short) 1);
    }

    @Test
    void removeItemClosesPositionGap() {
        Trip trip = tripWithOneDay();
        TripDay day = trip.getDays().get(0);
        day.getItems().add(item(day, 10L, (short) 0));
        ItineraryItem remainingItem = item(day, 11L, (short) 1);
        day.getItems().add(remainingItem);
        when(tripRepository.findByIdAndUser_Email(1L, OWNER_EMAIL)).thenReturn(Optional.of(trip));

        tripService.removeItem(1L, (short) 1, 10L, OWNER_EMAIL);

        assertThat(day.getItems()).containsExactly(remainingItem);
        assertThat(remainingItem.getPosition()).isZero();
    }

    private TripRequest tripRequest(LocalDate startDate, LocalDate endDate) {
        TripRequest request = new TripRequest();
        request.setTitle("Weekend trip");
        request.setDestination("Istanbul");
        request.setStartDate(startDate);
        request.setEndDate(endDate);
        return request;
    }

    private Trip tripWithOneDay() {
        User owner = User.builder().email(OWNER_EMAIL).build();
        Trip trip = Trip.builder()
                .id(1L)
                .user(owner)
                .title("Weekend trip")
                .destination("Istanbul")
                .startDate(LocalDate.of(2026, 12, 3))
                .endDate(LocalDate.of(2026, 12, 3))
                .days(new ArrayList<>())
                .build();
        TripDay day = TripDay.builder()
                .id(2L)
                .trip(trip)
                .dayNumber((short) 1)
                .dayDate(trip.getStartDate())
                .items(new ArrayList<>())
                .build();
        trip.getDays().add(day);
        return trip;
    }

    private ItineraryItem item(TripDay day, Long id, Short position) {
        return ItineraryItem.builder()
                .id(id)
                .tripDay(day)
                .itemType(ItineraryItemType.ACTIVITY)
                .title("Item " + id)
                .position(position)
                .build();
    }

}

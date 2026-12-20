package com.travelplatform.service;

import com.travelplatform.dto.request.ItineraryItemRequest;
import com.travelplatform.dto.request.ReorderItemsRequest;
import com.travelplatform.dto.request.TripRequest;
import com.travelplatform.dto.response.ItineraryItemResponse;
import com.travelplatform.dto.response.TripResponse;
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
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripService {

    private static final long MAX_DAY_NUMBER = Short.MAX_VALUE;

    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ItineraryMapper itineraryMapper;

    public List<TripResponse> getTrips(String ownerEmail) {
        return tripRepository.findAllByUser_EmailOrderByStartDateAscIdAsc(ownerEmail).stream()
                .map(itineraryMapper::toResponse)
                .toList();
    }

    public TripResponse getTrip(Long tripId, String ownerEmail) {
        return itineraryMapper.toResponse(getOwnedTrip(tripId, ownerEmail));
    }

    @Transactional
    public TripResponse createTrip(TripRequest request, String ownerEmail) {
        validateTripRequest(request);
        User owner = userRepository.findByEmail(ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Trip trip = Trip.builder()
                .user(owner)
                .title(request.getTitle().trim())
                .destination(request.getDestination().trim())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .days(new ArrayList<>())
                .build();
        createDays(trip);

        Trip savedTrip = tripRepository.save(trip);
        tripRepository.flush();
        return itineraryMapper.toResponse(savedTrip);
    }

    @Transactional
    public TripResponse updateTrip(Long tripId, TripRequest request, String ownerEmail) {
        validateTripRequest(request);
        Trip trip = getOwnedTrip(tripId, ownerEmail);
        boolean datesChanged = !trip.getStartDate().equals(request.getStartDate())
                || !trip.getEndDate().equals(request.getEndDate());

        if (datesChanged && trip.getDays().stream().anyMatch(day -> !day.getItems().isEmpty())) {
            throw new BadRequestException("Trip dates cannot change while itinerary items exist");
        }

        trip.setTitle(request.getTitle().trim());
        trip.setDestination(request.getDestination().trim());
        trip.setStartDate(request.getStartDate());
        trip.setEndDate(request.getEndDate());

        if (datesChanged) {
            trip.getDays().clear();
            tripRepository.flush();
            createDays(trip);
        }

        Trip savedTrip = tripRepository.save(trip);
        tripRepository.flush();
        return itineraryMapper.toResponse(savedTrip);
    }

    @Transactional
    public void deleteTrip(Long tripId, String ownerEmail) {
        tripRepository.delete(getOwnedTrip(tripId, ownerEmail));
    }

    @Transactional
    public ItineraryItemResponse addItem(
            Long tripId,
            Short dayNumber,
            ItineraryItemRequest request,
            String ownerEmail) {
        Trip trip = getOwnedTrip(tripId, ownerEmail);
        TripDay day = getDay(trip, dayNumber);
        if (request == null) {
            throw new BadRequestException("Itinerary item data is required");
        }
        BookingReference booking = request.getBookingId() == null
                ? null
                : getBookingReference(request.getBookingId());
        ItineraryItemType itemType = resolveItemType(request, booking);
        validateItemReferences(request, itemType, booking);

        if (day.getItems().size() > MAX_DAY_NUMBER) {
            throw new BadRequestException("A trip day cannot contain more than 32768 items");
        }

        ItineraryItem item = ItineraryItem.builder()
                .tripDay(day)
                .itemType(itemType)
                .bookingId(request.getBookingId())
                .hotelId(request.getHotelId())
                .activityId(request.getActivityId())
                .title(normalizeOptionalText(request.getTitle()))
                .startTime(request.getStartTime())
                .notes(request.getNotes())
                .bookingDraft(request.getBookingDraft())
                .position((short) day.getItems().size())
                .build();

        day.getItems().add(item);
        tripRepository.flush();
        return itineraryMapper.toResponse(item);
    }

    @Transactional
    public ItineraryItemResponse updateItem(
            Long tripId,
            Short dayNumber,
            Long itemId,
            ItineraryItemRequest request,
            String ownerEmail) {
        TripDay day = getDay(getOwnedTrip(tripId, ownerEmail), dayNumber);
        if (request == null) {
            throw new BadRequestException("Itinerary item data is required");
        }

        BookingReference booking = request.getBookingId() == null
                ? null
                : getBookingReference(request.getBookingId());
        ItineraryItemType itemType = resolveItemType(request, booking);
        validateItemReferences(request, itemType, booking);

        ItineraryItem item = day.getItems().stream()
                .filter(candidate -> itemId.equals(candidate.getId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Itinerary item not found"));
        item.setItemType(itemType);
        item.setBookingId(request.getBookingId());
        item.setHotelId(request.getHotelId());
        item.setActivityId(request.getActivityId());
        item.setTitle(normalizeOptionalText(request.getTitle()));
        item.setStartTime(request.getStartTime());
        item.setNotes(request.getNotes());
        if (request.getBookingDraft() != null) {
            item.setBookingDraft(request.getBookingDraft());
        }

        return itineraryMapper.toResponse(item);
    }

    @Transactional
    public List<ItineraryItemResponse> reorderItems(
            Long tripId,
            Short dayNumber,
            ReorderItemsRequest request,
            String ownerEmail) {
        TripDay day = getDay(getOwnedTrip(tripId, ownerEmail), dayNumber);
        if (request == null || request.getItemIds() == null || request.getItemIds().isEmpty()) {
            throw new BadRequestException("Reorder request must include item ids");
        }
        List<Long> requestedIds = request.getItemIds();
        if (requestedIds.size() > MAX_DAY_NUMBER + 1) {
            throw new BadRequestException("A trip day cannot contain more than 32768 items");
        }
        Set<Long> uniqueIds = new HashSet<>(requestedIds);
        Set<Long> currentIds = new HashSet<>();
        day.getItems().forEach(item -> currentIds.add(item.getId()));

        if (uniqueIds.size() != requestedIds.size() || !uniqueIds.equals(currentIds)) {
            throw new BadRequestException("Reorder request must contain every item on the day exactly once");
        }

        List<ItineraryItem> itemsById = new ArrayList<>(day.getItems());
        for (int position = 0; position < requestedIds.size(); position++) {
            Long itemId = requestedIds.get(position);
            ItineraryItem item = itemsById.stream()
                    .filter(candidate -> candidate.getId().equals(itemId))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("Invalid itinerary item order"));
            item.setPosition((short) position);
        }

        day.getItems().sort(Comparator.comparing(ItineraryItem::getPosition));
        return day.getItems().stream().map(itineraryMapper::toResponse).toList();
    }

    @Transactional
    public void removeItem(Long tripId, Short dayNumber, Long itemId, String ownerEmail) {
        TripDay day = getDay(getOwnedTrip(tripId, ownerEmail), dayNumber);
        ItineraryItem item = day.getItems().stream()
                .filter(candidate -> itemId.equals(candidate.getId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Itinerary item not found"));

        day.getItems().remove(item);
        day.getItems().sort(Comparator.comparing(ItineraryItem::getPosition));
        for (int position = 0; position < day.getItems().size(); position++) {
            day.getItems().get(position).setPosition((short) position);
        }
    }

    private Trip getOwnedTrip(Long tripId, String ownerEmail) {
        return tripRepository.findByIdAndUser_Email(tripId, ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found"));
    }

    private TripDay getDay(Trip trip, Short dayNumber) {
        return trip.getDays().stream()
                .filter(day -> day.getDayNumber().equals(dayNumber))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Trip day not found"));
    }

    private void validateTripRequest(TripRequest request) {
        if (request == null
                || request.getTitle() == null
                || request.getTitle().isBlank()
                || request.getTitle().length() > 255
                || request.getDestination() == null
                || request.getDestination().isBlank()
                || request.getDestination().length() > 255
                || request.getStartDate() == null
                || request.getEndDate() == null) {
            throw new BadRequestException("Trip title, destination, and dates are required");
        }
        if (request.getEndDate().isBefore(request.getStartDate())) {
            throw new BadRequestException("Trip end date cannot be before start date");
        }

        long inclusiveDays = ChronoUnit.DAYS.between(request.getStartDate(), request.getEndDate()) + 1;
        if (inclusiveDays > MAX_DAY_NUMBER) {
            throw new BadRequestException("Trip cannot exceed 32767 days");
        }
    }

    private void createDays(Trip trip) {
        long dayCount = ChronoUnit.DAYS.between(trip.getStartDate(), trip.getEndDate()) + 1;
        for (long offset = 0; offset < dayCount; offset++) {
            trip.getDays().add(TripDay.builder()
                    .trip(trip)
                    .dayNumber((short) (offset + 1))
                    .dayDate(trip.getStartDate().plusDays(offset))
                    .items(new ArrayList<>())
                    .build());
        }
    }

    private ItineraryItemType resolveItemType(
            ItineraryItemRequest request,
            BookingReference booking) {
        if (request == null) {
            throw new BadRequestException("Itinerary item data is required");
        }
        if (request.getHotelId() != null && request.getActivityId() != null) {
            throw new BadRequestException("An itinerary item cannot link both a hotel and an activity");
        }

        ItineraryItemType resolvedType;
        if (request.getHotelId() != null) {
            resolvedType = ItineraryItemType.HOTEL;
        } else if (request.getActivityId() != null) {
            resolvedType = ItineraryItemType.ACTIVITY;
        } else if (request.getBookingId() != null) {
            resolvedType = switch (booking.itemType()) {
                case "FLIGHT" -> ItineraryItemType.FLIGHT;
                case "HOTEL" -> ItineraryItemType.HOTEL;
                default -> throw new BadRequestException(
                        "Only flight and hotel bookings can be linked to an itinerary item");
            };
        } else {
            resolvedType = request.getItemType() == null
                    ? ItineraryItemType.ACTIVITY
                    : request.getItemType();
        }

        if (request.getItemType() != null && request.getItemType() != resolvedType) {
            throw new BadRequestException("Itinerary item type must match its linked resource");
        }
        return resolvedType;
    }

    private void validateItemReferences(
            ItineraryItemRequest request,
            ItineraryItemType itemType,
            BookingReference booking) {
        if (request.getActivityId() != null) {
            if (request.getBookingId() != null || itemType != ItineraryItemType.ACTIVITY) {
                throw new BadRequestException("An activity item can only link to an activity");
            }
            if (!catalogEntryExists("activities", request.getActivityId(), true)) {
                throw new ResourceNotFoundException(
                        "Activity not found with id: " + request.getActivityId());
            }
        }

        if (request.getHotelId() != null) {
            if (itemType != ItineraryItemType.HOTEL) {
                throw new BadRequestException("A hotel item must have type HOTEL");
            }
            if (!catalogEntryExists("hotels", request.getHotelId(), false)) {
                throw new ResourceNotFoundException("Hotel not found with id: " + request.getHotelId());
            }
        }

        if (request.getBookingId() != null) {
            if (!booking.itemType().equals(itemType.name())) {
                throw new BadRequestException("Booking type must match the itinerary item type");
            }
            if (request.getHotelId() != null
                    && (booking.hotelId() == null || !booking.hotelId().equals(request.getHotelId()))) {
                throw new BadRequestException("Booking and hotel references must match");
            }
        }

        boolean hasLinkedResource = request.getBookingId() != null
                || request.getHotelId() != null
                || request.getActivityId() != null;
        if (!hasLinkedResource && (request.getTitle() == null || request.getTitle().isBlank())) {
            throw new BadRequestException("A title is required for an unlinked itinerary item");
        }
        if (request.getTitle() != null && request.getTitle().length() > 255) {
            throw new BadRequestException("Itinerary item title cannot exceed 255 characters");
        }
    }

    private boolean catalogEntryExists(String tableName, Long id, boolean activeOnly) {
        String query = "SELECT COUNT(*) FROM " + tableName + " WHERE id = ?"
                + (activeOnly ? " AND active = TRUE" : "");
        Long count = jdbcTemplate.queryForObject(query, Long.class, id);
        return count != null && count > 0;
    }

    private BookingReference getBookingReference(Long bookingId) {
        List<BookingReference> bookings = jdbcTemplate.query(
                "SELECT item_type, hotel_id FROM bookings WHERE id = ?",
                (resultSet, rowNumber) -> mapBookingReference(resultSet),
                bookingId);
        if (bookings.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found with id: " + bookingId);
        }
        return bookings.get(0);
    }

    private BookingReference mapBookingReference(ResultSet resultSet) throws SQLException {
        long hotelId = resultSet.getLong("hotel_id");
        boolean hotelIdIsNull = resultSet.wasNull();
        String itemType = resultSet.getString("item_type");
        return new BookingReference(
                itemType,
                hotelIdIsNull ? null : hotelId);
    }

    private String normalizeOptionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record BookingReference(String itemType, Long hotelId) {
    }
}

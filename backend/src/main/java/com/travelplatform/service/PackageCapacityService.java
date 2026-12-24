package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.exception.InvalidBookingStateException;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.exception.SoldOutException;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.TravelPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The seats of a package departure. Nothing is counted down and stored: the seats taken are the travellers
 * of the bookings that still hold a place, so a cancelled or expired booking frees its seats by itself.
 */
@Service
@RequiredArgsConstructor
public class PackageCapacityService {

    private static final Set<BookingStatus> HOLDING_A_SEAT =
            Set.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED, BookingStatus.COMPLETED);

    private final TravelPackageRepository travelPackageRepository;
    private final BookingRepository bookingRepository;
    private final BookingProperties bookingProperties;
    private final Clock clock;

    /**
     * Saves a package booking only if its departure still has room. The package row stays locked until the
     * booking is committed, so two requests for the last seat are handled one after the other.
     */
    @Transactional
    public Booking saveIfSeatsLeft(Booking booking, Integer adultCount, Integer childCount) {
        TravelPackage travelPackage = travelPackageRepository.findByIdForUpdate(booking.getPackageId())
                .filter(TravelPackage::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Package not found with id: " + booking.getPackageId()));

        // under the package lock, so two requests at once cannot both get through
        requireNoWaitingBooking(booking);

        LocalDate date = booking.getServiceStartDate();
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(bookingProperties.getServiceZone())));
        if (!travelPackage.getStartingOptions().isEmpty()) {
            TravelPackage.StartingOption option = travelPackage.getStartingOptions().stream()
                    .filter(item -> item.getKey().equals(booking.getStartingOptionKey())
                            && item.getDepartureDate().equals(date) && date.isAfter(today))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("Choose a valid starting flight for this departure"));
            if (!booking.getServiceEndDate().equals(date.plusDays(travelPackage.getDurationDays() - 1L))) {
                throw new BadRequestException("The package end date does not match its duration");
            }
            int left = remaining(option.getCapacity(),
                    bookingRepository.countSeatsForStartingOption(travelPackage.getId(), option.getKey(), HOLDING_A_SEAT));
            if (booking.getTravelerCount() > left) {
                throw new SoldOutException("Not enough seats on " + date + ": " + left + " left");
            }
            booking.setTotalAmount(packageTotal(travelPackage, option.getPricePerPerson(), option.getDoublePriceTotal(),
                    booking.getTravelerCount(), adultCount, childCount));
            booking.setCurrency(travelPackage.getCurrency());
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("packageTitle", travelPackage.getTitle());
            snapshot.put("city", travelPackage.getDestination());
            snapshot.put("route", option.getOrigin() + " → " + option.getDestination());
            snapshot.put("flightName", option.getAirline());
            snapshot.put("flightNumbers", option.getFlightNumber());
            snapshot.put("flightDepartureAt", option.getDepartureAt());
            snapshot.put("flightArrivalAt", option.getArrivalAt());
            snapshot.put("flightSource", option.getSource());
            snapshot.put("flightOfferId", option.getOfferId());
            if (option.getReturnFlight() != null) {
                TravelPackage.ReturnFlight flight = option.getReturnFlight();
                snapshot.put("returnRoute", flight.getOrigin() + " → " + flight.getDestination());
                snapshot.put("returnFlightName", flight.getAirline());
                snapshot.put("returnFlightNumbers", flight.getFlightNumber());
                snapshot.put("returnFlightDepartureAt", flight.getDepartureAt());
                snapshot.put("returnFlightArrivalAt", flight.getArrivalAt());
                snapshot.put("returnFlightDurationMinutes", flight.getDurationMinutes());
                snapshot.put("returnFlightStops", flight.getStops());
            }
            snapshot.put("originCountryCode", AirportCountries.countryOf(option.getOrigin()).orElseThrow());
            if (adultCount != null) {
                snapshot.put("adultCount", adultCount);
                snapshot.put("childCount", childCount);
            }
            booking.setSnapshotDetails(snapshot);
            return bookingRepository.save(booking);
        }
        if (booking.getStartingOptionKey() != null) {
            throw new BadRequestException("This package does not have starting options");
        }
        int capacity = travelPackage.getDepartures().stream()
                .filter(departure -> departure.getDepartureDate().equals(date) && date.isAfter(today))
                .mapToInt(TravelPackage.PackageDeparture::getCapacity)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("This package has no departure on " + date));

        int left = remaining(capacity, takenSeats(travelPackage.getId()).get(date));
        if (booking.getTravelerCount() > left) {
            throw new SoldOutException("Not enough seats on " + date + ": " + left + " left");
        }
        booking.setTotalAmount(packageTotal(travelPackage, travelPackage.getPricePerPerson(), travelPackage.getDoublePriceTotal(),
                booking.getTravelerCount(), adultCount, childCount));
        booking.setCurrency(travelPackage.getCurrency());
        if (adultCount != null) {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("packageTitle", travelPackage.getTitle());
            snapshot.put("city", travelPackage.getDestination());
            snapshot.put("adultCount", adultCount);
            snapshot.put("childCount", childCount);
            booking.setSnapshotDetails(snapshot);
        } else if (booking.getSnapshotDetails() != null) {
            Map<String, Object> snapshot = new LinkedHashMap<>(booking.getSnapshotDetails());
            snapshot.remove("adultCount");
            snapshot.remove("childCount");
            booking.setSnapshotDetails(snapshot);
        }
        return bookingRepository.save(booking);
    }

    /** One unpaid booking per traveller and departure: it already holds its seats. */
    private void requireNoWaitingBooking(Booking booking) {
        Instant now = Instant.now(clock);
        boolean waiting = bookingRepository
                .findByUserIdAndPackageIdAndStatus(booking.getUserId(), booking.getPackageId(),
                        BookingStatus.PENDING_PAYMENT)
                .stream()
                .anyMatch(other -> other.getExpiresAt().isAfter(now)
                        && other.getServiceStartDate().equals(booking.getServiceStartDate())
                        && Objects.equals(other.getStartingOptionKey(), booking.getStartingOptionKey()));
        if (waiting) {
            throw new InvalidBookingStateException("You already have a booking for this departure waiting for "
                    + "payment. Pay or cancel it in My bookings.");
        }
    }

    private java.math.BigDecimal packageTotal(TravelPackage pkg, java.math.BigDecimal singlePrice,
            java.math.BigDecimal doublePrice, int travelers, Integer adults, Integer children) {
        java.math.BigDecimal amount;
        if (adults == null && children == null && doublePrice == null) {
            if (travelers > 17) {
                throw new BadRequestException("A package booking can have at most 15 children");
            }
            amount = pkg.effectivePrice(singlePrice).multiply(java.math.BigDecimal.valueOf(travelers));
        } else {
            if (adults == null || children == null || adults < 1 || adults > 2 || children < 0 || children > 15
                    || adults + children != travelers) {
                throw new BadRequestException("Choose one or two adults and a valid number of children");
            }
            java.math.BigDecimal total = adults == 1 ? pkg.effectivePrice(singlePrice)
                    : doublePrice == null ? pkg.effectivePrice(singlePrice).multiply(java.math.BigDecimal.valueOf(2))
                    : pkg.effectivePrice(doublePrice);
            amount = total.multiply(java.math.BigDecimal.valueOf(travelers))
                    .divide(java.math.BigDecimal.valueOf(adults), 2, java.math.RoundingMode.HALF_UP);
        }
        if (amount.signum() <= 0 || amount.compareTo(new java.math.BigDecimal("10000000000")) >= 0) {
            throw new BadRequestException("The package total is outside the supported price range");
        }
        return amount;
    }

    /** Fills in how many seats each departure of a package still has. */
    public void addRemainingSeats(Long packageId, List<PackageResponse.Departure> departures) {
        Map<LocalDate, Long> taken = takenSeats(packageId);
        departures.forEach(departure -> departure.setRemainingCapacity(
                remaining(departure.getCapacity(), taken.get(departure.getDepartureDate()))));
    }

    public void addStartingOptionSeats(List<PackageResponse> packages) {
        List<Long> ids = packages.stream().filter(item -> !item.getStartingOptions().isEmpty())
                .map(PackageResponse::getId).toList();
        if (ids.isEmpty()) return;
        Map<Long, Map<String, Long>> taken = bookingRepository.countSeatsByStartingOption(ids, HOLDING_A_SEAT)
                .stream().collect(Collectors.groupingBy(BookingRepository.StartingOptionSeats::getPackageId,
                        Collectors.toMap(BookingRepository.StartingOptionSeats::getOptionKey,
                                BookingRepository.StartingOptionSeats::getSeats)));
        packages.forEach(item -> item.getStartingOptions().forEach(option -> option.setRemainingCapacity(
                remaining(option.getCapacity(), taken.getOrDefault(item.getId(), Map.of()).get(option.getKey())))));
    }

    private Map<LocalDate, Long> takenSeats(Long packageId) {
        return bookingRepository.countSeatsByDeparture(packageId, HOLDING_A_SEAT).stream()
                .collect(Collectors.toMap(BookingRepository.DepartureSeats::getDepartureDate,
                        BookingRepository.DepartureSeats::getSeats));
    }

    /** Never below zero: an admin may lower the capacity under what is already booked. */
    private static int remaining(int capacity, Long taken) {
        return (int) Math.max(0, capacity - (taken == null ? 0 : taken));
    }
}

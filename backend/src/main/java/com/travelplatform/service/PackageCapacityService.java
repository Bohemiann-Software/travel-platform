package com.travelplatform.service;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.exception.SoldOutException;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.TravelPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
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
    public Booking saveIfSeatsLeft(Booking booking) {
        TravelPackage travelPackage = travelPackageRepository.findByIdForUpdate(booking.getPackageId())
                .filter(TravelPackage::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Package not found with id: " + booking.getPackageId()));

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
            booking.setTotalAmount(travelPackage.effectivePrice(option.getPricePerPerson())
                    .multiply(java.math.BigDecimal.valueOf(booking.getTravelerCount())));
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
            snapshot.put("originCountryCode", AirportCountries.countryOf(option.getOrigin()).orElseThrow());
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
        return bookingRepository.save(booking);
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

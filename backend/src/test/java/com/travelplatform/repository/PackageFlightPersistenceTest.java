package com.travelplatform.repository;

import com.travelplatform.entity.TravelPackage;
import com.travelplatform.entity.PackageCostSnapshot;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.Hotel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class PackageFlightPersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("package flights persist and reload in itinerary order")
    void flights_preserveOrder() {
        TravelPackage travelPackage = TravelPackage.builder()
                .title("Rome itinerary")
                .destination("Rome")
                .durationDays((short) 4)
                .pricePerPerson(new BigDecimal("120.00"))
                .currency("EUR")
                .componentCosts(new PackageCostSnapshot(
                        List.of(new PackageCostSnapshot.FlightCost("MOCK", "ist-fco-offer",
                                new BigDecimal("120.00"), "EUR")),
                        List.of(new PackageCostSnapshot.HotelCost(7L,
                                new PackageCostSnapshot.HotelQuote(new BigDecimal("200.00"), "EUR",
                                        LocalDate.of(2030, 1, 15), LocalDate.of(2030, 1, 18), 1), null))))
                .flights(new ArrayList<>(List.of(
                        new TravelPackage.PackageFlight(
                                null, "MOCK", "ist-fco-offer", "IST", "FCO", "ITA Airways",
                                "AZ123", "2030-01-15T08:30:00", "2030-01-15T10:45:00", 135, 0, 0),
                        new TravelPackage.PackageFlight(42L, "FCO", "IST", null))))
                .build();
        entityManager.persist(travelPackage);
        entityManager.flush();
        Long packageId = travelPackage.getId();

        entityManager.clear();
        TravelPackage reloaded = entityManager.find(TravelPackage.class, packageId);

        assertThat(reloaded.getFlights())
                .extracting(TravelPackage.PackageFlight::getOrigin)
                .containsExactly("IST", "FCO");
        assertThat(reloaded.getFlights())
                .extracting(TravelPackage.PackageFlight::getFlightId)
                .containsExactly(null, 42L);
        assertThat(reloaded.getFlights().get(0).getOfferId()).isEqualTo("ist-fco-offer");
        assertThat(reloaded.getFlights().get(0).getFlightNumber()).isEqualTo("AZ123");
        assertThat(reloaded.getFlights().get(0).getDepartureAt()).isEqualTo("2030-01-15T08:30:00");
        assertThat(reloaded.getComponentCosts().flights().get(0).offerId()).isEqualTo("ist-fco-offer");
        assertThat(reloaded.getComponentCosts().hotels().get(0).single().checkIn())
                .isEqualTo(LocalDate.of(2030, 1, 15));
    }

    @Test
    @DisplayName("shared package item display order persists for every item type")
    void itineraryItems_preserveSharedDisplayOrder() {
        Hotel hotel = Hotel.builder()
                .source("LOCAL")
                .externalId("itinerary-order-hotel")
                .name("Rome Stay")
                .city("Rome")
                .country("Italy")
                .build();
        hotel.setCreatedAt(LocalDateTime.now());
        hotel.setUpdatedAt(LocalDateTime.now());
        entityManager.persist(hotel);

        Activity activity = new Activity();
        activity.setName("Colosseum tour");
        activity.setCity("Rome");
        activity.setDurationMinutes(90);
        activity.setPrice(new BigDecimal("35.00"));
        activity.setCurrency("EUR");
        entityManager.persist(activity);
        entityManager.flush();

        TravelPackage travelPackage = TravelPackage.builder()
                .title("Rome itinerary")
                .destination("Rome")
                .durationDays((short) 4)
                .pricePerPerson(new BigDecimal("120.00"))
                .currency("EUR")
                .flights(new ArrayList<>(List.of(
                        new TravelPackage.PackageFlight(null, "IST", "FCO", "ITA Airways", 2))))
                .hotels(new LinkedHashSet<>(List.of(
                        new TravelPackage.PackageHotel(hotel.getId(), (short) 2, 0))))
                .activities(new LinkedHashSet<>(List.of(
                        new TravelPackage.PackageActivity(activity.getId(), (short) 2, 1))))
                .build();
        entityManager.persist(travelPackage);
        entityManager.flush();
        Long packageId = travelPackage.getId();

        entityManager.clear();
        TravelPackage reloaded = entityManager.find(TravelPackage.class, packageId);

        assertThat(reloaded.getHotels())
                .extracting(TravelPackage.PackageHotel::getDisplayOrder)
                .containsExactly(0);
        assertThat(reloaded.getActivities())
                .extracting(TravelPackage.PackageActivity::getDisplayOrder)
                .containsExactly(1);
        assertThat(reloaded.getFlights())
                .extracting(TravelPackage.PackageFlight::getDisplayOrder)
                .containsExactly(2);
    }
}

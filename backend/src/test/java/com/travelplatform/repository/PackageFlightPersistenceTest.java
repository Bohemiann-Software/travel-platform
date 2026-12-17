package com.travelplatform.repository;

import com.travelplatform.entity.TravelPackage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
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
                .flights(new ArrayList<>(List.of(
                        new TravelPackage.PackageFlight(null, "IST", "FCO", "ITA Airways"),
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
    }
}

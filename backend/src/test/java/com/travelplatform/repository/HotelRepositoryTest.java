package com.travelplatform.repository;

import com.travelplatform.config.JpaConfig;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@Import(JpaConfig.class)
class HotelRepositoryTest {

    @Autowired
    private HotelRepository hotelRepository;

    @Autowired
    private AmenityRepository amenityRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("duplicate (source, external_id) is rejected even under the H2 test profile")
    void rejectsDuplicateSourceAndExternalId() {
        hotelRepository.saveAndFlush(Hotel.builder()
                .source("LITEAPI")
                .externalId("lp123")
                .name("Hotel One")
                .city("Istanbul")
                .country("TR")
                .build());

        assertThatThrownBy(() -> hotelRepository.saveAndFlush(Hotel.builder()
                .source("LITEAPI")
                .externalId("lp123")
                .name("Hotel Duplicate")
                .city("Istanbul")
                .country("TR")
                .build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("amenities stay lazy on plain lookups and load eagerly via findWithAmenitiesById")
    void amenitiesAreLazyByDefaultAndEagerWithEntityGraph() {
        Amenity wifi = amenityRepository.saveAndFlush(
                Amenity.builder().code("WIFI").name("Wi-Fi").build());
        Hotel saved = hotelRepository.saveAndFlush(Hotel.builder()
                .source("LITEAPI")
                .externalId("lp456")
                .name("Bosphorus Hotel")
                .city("Istanbul")
                .country("TR")
                .amenities(new HashSet<>(Set.of(wifi)))
                .build());

        entityManager.clear();
        PersistenceUtil util = Persistence.getPersistenceUtil();

        Hotel lazyHotel = hotelRepository.findBySourceAndExternalId("LITEAPI", "lp456").orElseThrow();
        assertThat(util.isLoaded(lazyHotel, "amenities")).isFalse();

        entityManager.clear();

        Hotel eagerHotel = hotelRepository.findWithAmenitiesById(saved.getId()).orElseThrow();
        assertThat(util.isLoaded(eagerHotel, "amenities")).isTrue();
        assertThat(eagerHotel.getAmenities())
                .containsExactly(Amenity.builder().code("WIFI").name("Wi-Fi").build());
    }

    @Test
    @DisplayName("equals and hashCode use natural keys and ignore null-key transients")
    void naturalKeyEqualityWorksAcrossInstances() {
        Amenity wifiA = Amenity.builder().code("WIFI").name("Wi-Fi").build();
        Amenity wifiB = Amenity.builder().code("WIFI").name("Wi-Fi").build();
        Amenity emptyA = new Amenity();
        Amenity emptyB = new Amenity();

        assertThat(wifiA).isEqualTo(wifiB).hasSameHashCodeAs(wifiB);
        assertThat(emptyA).isNotEqualTo(emptyB);

        Hotel hotelA = Hotel.builder().source("MOCK").externalId("h1").build();
        Hotel hotelB = Hotel.builder().source("MOCK").externalId("h1").build();
        Hotel emptyHotelA = new Hotel();
        Hotel emptyHotelB = new Hotel();

        assertThat(hotelA).isEqualTo(hotelB).hasSameHashCodeAs(hotelB);
        assertThat(emptyHotelA).isNotEqualTo(emptyHotelB);
    }
}

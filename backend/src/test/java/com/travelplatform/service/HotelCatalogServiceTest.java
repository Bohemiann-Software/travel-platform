package com.travelplatform.service;

import com.travelplatform.config.JpaConfig;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.service.HotelCatalogService.Entry;
import com.travelplatform.service.gateway.model.HotelOffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@Import({JpaConfig.class, HotelCatalogService.class})
class HotelCatalogServiceTest {

    @Autowired private HotelCatalogService catalog;
    @Autowired private HotelRepository hotels;
    @Autowired private AmenityRepository amenities;
    @Autowired private TestEntityManager em;

    @BeforeEach
    void seedAmenities() {
        for (String code : List.of("POOL", "WIFI")) {
            if (amenities.findByCode(code).isEmpty()) {
                amenities.save(Amenity.builder().code(code).name(code).build());
            }
        }
    }

    private static HotelOffer offer(String id, String name, String city, Integer stars) {
        return new HotelOffer("LITEAPI", id, name, city, "TR", "Main street 1", stars == null ? null : stars.shortValue(),
                8.1, 12, "https://img.example/big.jpg", "https://img.example/small.jpg", Set.of(), null);
    }

    private Hotel reload(String id) {
        em.flush();
        em.clear();
        return hotels.findWithAmenitiesBySourceAndExternalId("LITEAPI", id).orElseThrow();
    }

    @Test
    @DisplayName("a new hotel is stored with every feature the recommendations compare")
    void storesTheFeatures() {
        catalog.storeAll(List.of(new Entry(offer("a", "Harbour Inn", "Izmir", 4), Set.of("pool", "UNKNOWN"), (short) 2)));

        Hotel stored = reload("a");
        assertThat(stored.getCity()).isEqualTo("Izmir");
        assertThat(stored.getStars()).isEqualTo((short) 4);
        assertThat(stored.getPriceLevel()).isEqualTo((short) 2);
        assertThat(stored.getThumbnailUrl()).isEqualTo("https://img.example/small.jpg");
        assertThat(stored.getAmenities()).extracting(Amenity::getCode).containsExactly("POOL");
    }

    @Test
    @DisplayName("a hotel stored from a booking gets its missing facts, and keeps the ones it has")
    void completesASparseHotel() {
        hotels.save(Hotel.builder().source("LITEAPI").externalId("b").name("Booked name").city("İzmir").country("").build());
        em.flush();
        em.clear();

        catalog.store(new Entry(offer("b", "Provider name", "Izmir", 5), Set.of("WIFI"), (short) 3));

        Hotel stored = reload("b");
        assertThat(stored.getName()).isEqualTo("Booked name");
        assertThat(stored.getCity()).isEqualTo("İzmir");
        assertThat(stored.getCountry()).isEqualTo("TR");
        assertThat(stored.getStars()).isEqualTo((short) 5);
        assertThat(stored.getPriceLevel()).isEqualTo((short) 3);
        assertThat(stored.getAmenities()).extracting(Amenity::getCode).containsExactly("WIFI");
        assertThat(hotels.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("a newer price level replaces the old one, and no comparison leaves it alone")
    void refreshesThePriceLevel() {
        HotelOffer offer = offer("c", "Inn", "Izmir", 3);
        catalog.store(new Entry(offer, Set.of("WIFI"), (short) 1));
        catalog.store(new Entry(offer, Set.of("POOL"), (short) 4));
        catalog.store(new Entry(offer, Set.of(), null));

        Hotel stored = reload("c");
        assertThat(stored.getPriceLevel()).isEqualTo((short) 4);
        assertThat(stored.getAmenities()).extracting(Amenity::getCode).containsExactly("WIFI");
    }

    @Test
    @DisplayName("the same page twice, or a hotel twice on a page, gives one row; long texts and bad stars do not fail it")
    void repeatedAndOversizedValues() {
        List<Entry> page = List.of(
                new Entry(offer("d", "N".repeat(300), "Izmir", 9), Set.of(), null),
                new Entry(offer("d", "Again", "Izmir", 9), Set.of(), null),
                new Entry(offer("e", "Other", null, null), Set.of(), null));
        catalog.storeAll(page);
        em.flush();
        em.clear();
        catalog.storeAll(page);

        assertThat(reload("d").getName()).hasSize(200);
        assertThat(reload("d").getStars()).isNull();
        assertThat(reload("e").getCity()).isEmpty();
        assertThat(hotels.count()).isEqualTo(2);
    }
}

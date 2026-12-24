package com.travelplatform.service.recommendation;

import com.travelplatform.config.BookingProperties;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.User;
import com.travelplatform.entity.UserPreference;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.UserPreferenceRepository;
import com.travelplatform.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.travelplatform.entity.BookingStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recommendations;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "app.currency=TRY"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "me@example.org")
@Transactional
class RecommendationIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private RecommendationService service;
    @Autowired private HotelRepository hotels;
    @Autowired private UserRepository users;
    @Autowired private BookingRepository bookings;
    @Autowired private UserPreferenceRepository preferences;
    @Autowired private AmenityRepository amenities;
    @Autowired private EntityManager em;
    @Autowired private JdbcClient db;
    @Autowired private Clock clock;
    @Autowired private BookingProperties bookingProperties;

    @Test
    @WithAnonymousUser
    void requiresAnAuthenticatedAccountEvenForEmptyCatalogs() {
        assertThatThrownBy(service::recommendHotels).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        assertThatThrownBy(service::recommendPackages).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @Test
    void emptyCatalogsReturnEmptyLists() {
        account("me");
        assertThat(service.recommendHotels()).isEmpty();
        assertThat(service.recommendPackages()).isEmpty();
    }

    @Test
    void popularityCountsOnlySuccessfulBookingsAndKeepsHotelAndPackageIdsSeparate() {
        account("me");
        long other = account("other");
        long first = hotel("Paris", 5);
        long popular = hotel("Rome", 2);
        book(other, CONFIRMED, popular, null, null);
        book(other, COMPLETED, popular, null, null);
        book(other, COMPLETED, first, null, null);
        book(other, CANCELLED, first, null, null);
        book(other, EXPIRED, first, null, null);
        book(other, PENDING_PAYMENT, first, null, null);
        book(other, COMPLETED, null, first, null);
        reload();

        assertThat(service.recommendHotels()).containsExactly(
                new Recommendation(popular, 2, false), new Recommendation(first, 1, false));
    }

    @Test
    void personalizesFromOwnHistoryAndExcludesOnlyPreviouslyBookedHotels() {
        long me = account("me");
        long stayed = hotel("Rome", 4);
        long similar = hotel("Rome", 4);
        long other = hotel("Paris", 5);
        book(me, CONFIRMED, stayed, null, null);
        book(me, CANCELLED, similar, null, null);
        book(account("other"), COMPLETED, other, null, null);
        reload();
        var ranked = service.recommendHotels();
        assertThat(ranked).extracting(Recommendation::id).containsExactly(similar, other);
        assertThat(ranked).allMatch(Recommendation::personalised);
        assertThat(ranked.get(0).score()).isEqualTo(1);
    }

    @Test
    void externalHotelHistoryUsesProviderAndExternalIdOrJustTheSnapshotCity() {
        long me = account("me");
        long stored = hotel("Rome", 4);
        long another = hotel("Rome", 4);
        long paris = hotel("Paris", 4);
        book(me, COMPLETED, null, null, Map.of("source", "LOCAL", "externalId", hotels.findById(stored)
                .orElseThrow().getExternalId()));
        book(me, CONFIRMED, null, null, Map.of("source", "OTHER", "externalId", hotels.findById(another)
                .orElseThrow().getExternalId(), "city", "Paris"));
        reload();
        var ranked = service.recommendHotels();
        assertThat(ranked).extracting(Recommendation::id).containsExactlyInAnyOrder(another, paris);
        assertThat(ranked.get(0).score()).isEqualTo(ranked.get(1).score());
        assertThat(ranked).allMatch(Recommendation::personalised);
    }

    @Test
    void savedAmenitiesWorkWithoutHistoryAndClearingThemRestoresPopularity() {
        long me = account("me");
        var pool = pool();
        long popular = hotel("Rome", 5);
        long match = hotel("Paris", 3, pool);
        book(account("other"), COMPLETED, popular, null, null);
        var preference = new UserPreference(me);
        preference.replace(null, null, Set.of(), Set.of(pool), Instant.now());
        preferences.save(preference);
        reload();
        assertThat(service.recommendHotels(1)).singleElement().satisfies(r -> {
            assertThat(r.id()).isEqualTo(match);
            assertThat(r.personalised()).isTrue();
        });
        preferences.findById(me).orElseThrow().replace(null, null, Set.of(), Set.of(), Instant.now());
        reload();
        assertThat(service.recommendHotels(1)).containsExactly(new Recommendation(popular, 1, false));
    }

    private void createPackageTables() {
        // Minimal D-04 fixtures in this test's private H2 database until its migration is merged.
        db.sql("""
                CREATE TABLE IF NOT EXISTS packages (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                  title VARCHAR(160), destination VARCHAR(120), duration_days SMALLINT,
                  price_per_person NUMERIC(10,2), currency CHAR(3), active BOOLEAN,
                  created_at TIMESTAMP, updated_at TIMESTAMP)
                """).update();
        db.sql("""
                CREATE TABLE IF NOT EXISTS package_hotels (package_id BIGINT, hotel_id BIGINT, nights SMALLINT)
                """).update();
        db.sql("""
                CREATE TABLE IF NOT EXISTS package_departures (
                  package_id BIGINT, departure_date DATE, capacity INTEGER, PRIMARY KEY (package_id, departure_date))
                """).update();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneId.of(bookingProperties.getServiceZone())));
    }

    @Test
    void onlyActivePackagesWithFutureDeparturesAreRecommended() {
        createPackageTables();
        account("me");
        long available = trip("Available", true);
        long expired = trip("Past", true);
        long sameDay = trip("Today", true);
        long noDates = trip("Undated", true);
        trip("Inactive", false);
        db.sql("DELETE FROM package_departures WHERE package_id = ?").param(noDates).update();
        db.sql("UPDATE package_departures SET departure_date = ? WHERE package_id = ?")
                .params(today().minusDays(1), expired).update();
        db.sql("UPDATE package_departures SET departure_date = ? WHERE package_id = ?")
                .params(today(), sameDay).update();
        db.sql("INSERT INTO package_departures(package_id,departure_date,capacity) VALUES (?,?,10)")
                .params(available, today().plusDays(5)).update();
        assertThat(service.recommendPackages()).extracting(Recommendation::id).containsExactly(available);
    }

    @Test
    void soldOutPackagesAreNotRecommendedUntilASeatIsFree() {
        createPackageTables();
        account("me");
        long other = account("other");
        long open = trip("Open", true);
        long full = trip("Full", true);
        long secondDate = trip("Second date", true);
        LocalDate tomorrow = today().plusDays(1);
        db.sql("UPDATE package_departures SET capacity = 1").update();
        db.sql("INSERT INTO package_departures(package_id,departure_date,capacity) VALUES (?,?,1)")
                .params(secondDate, today().plusDays(5)).update();
        bookSeat(other, full, tomorrow, null, PENDING_PAYMENT);
        bookSeat(other, secondDate, tomorrow, null, CONFIRMED);
        bookSeat(other, open, tomorrow, null, CANCELLED);
        reload();
        assertThat(service.recommendPackages()).extracting(Recommendation::id)
                .containsExactlyInAnyOrder(open, secondDate);

        db.sql("UPDATE bookings SET status = 'EXPIRED' WHERE package_id = ?").param(full).update();
        assertThat(service.recommendPackages()).extracting(Recommendation::id)
                .containsExactlyInAnyOrder(open, full, secondDate);
    }

    @Test
    void aPackageWithStartingFlightsIsSoldOutWhenEveryFlightIs() {
        createPackageTables();
        account("me");
        long other = account("other");
        long trip = trip("Two flights", true);
        LocalDate tomorrow = today().plusDays(1);
        for (String key : List.of("a", "b")) {
            db.sql("""
                    INSERT INTO package_starting_options (package_id,option_key,departure_date,capacity,price_per_person,
                      offer_source,offer_id,origin,destination,departure_at)
                    VALUES (?,?,?,1,300,'MOCK',?,'IST','FCO','2027-01-01T10:00')
                    """).params(trip, key, tomorrow, key).update();
        }
        bookSeat(other, trip, tomorrow, "a", CONFIRMED);
        reload();
        assertThat(service.recommendPackages()).extracting(Recommendation::id).containsExactly(trip);

        bookSeat(other, trip, tomorrow, "b", CONFIRMED);
        reload();
        assertThat(service.recommendPackages()).isEmpty();
    }

    private void bookSeat(long userId, long packageId, LocalDate date, String optionKey, BookingStatus status) {
        bookings.save(Booking.builder().bookingNumber(UUID.randomUUID().toString().substring(0, 12))
                .userId(userId).status(status).packageId(packageId).startingOptionKey(optionKey)
                .itemType(BookingItemType.PACKAGE).travelerCount((short) 1).serviceStartDate(date)
                .serviceEndDate(date.plusDays(2)).totalAmount(BigDecimal.TEN).currency("TRY")
                .expiresAt(Instant.parse("2026-10-01T00:00:00Z")).build());
    }

    @Test
    void soldOutPackagesAreNotRecommended() {
        createPackageTables();
        account("me");
        long other = account("other");
        long free = trip("Free", true);
        long full = trip("Full", true);
        for (int seat = 0; seat < 10; seat++) {
            bookings.save(Booking.builder().bookingNumber(UUID.randomUUID().toString().substring(0, 12))
                    .userId(other).status(BookingStatus.CONFIRMED).packageId(full).itemType(BookingItemType.PACKAGE)
                    .travelerCount((short) 1).serviceStartDate(today().plusDays(1)).serviceEndDate(today().plusDays(3))
                    .totalAmount(BigDecimal.TEN).currency("EUR").expiresAt(Instant.parse("2026-10-01T00:00:00Z")).build());
        }
        reload();
        assertThat(service.recommendPackages()).extracting(Recommendation::id).containsExactly(free);
    }

    @Test
    void onlySystemCurrencyPricesInfluenceBudgetButCardsKeepTheOriginalPrice() {
        createPackageTables();
        long me = account("me");
        long legacy = trip("Legacy", true);
        long local = trip("Local", true);
        db.sql("UPDATE packages SET currency = 'EUR', price_per_person = 10 WHERE id = ?")
                .param(legacy).update();
        var preference = new UserPreference(me);
        preference.replace((short) 1, null, Set.of(), Set.of(), Instant.now());
        preferences.save(preference);
        reload();

        var cards = service.packageCards(5);
        assertThat(cards).hasSize(2);
        assertThat(cards.get(0).id()).isEqualTo(local);
        assertThat(cards.get(1).id()).isEqualTo(legacy);
        assertThat(cards.get(1).personalised()).isFalse();
        assertThat(cards.get(1).score()).isNull();
        assertThat(cards.get(1).currency()).isEqualTo("EUR");
        assertThat(cards.get(1).pricePerPerson()).isEqualByComparingTo("10");
    }

    @Test
    void discountsCountForTheCardPriceAndForTheBudgetLevel() {
        createPackageTables();
        long me = account("me");
        long full = trip("Full price", true);
        long reduced = trip("Reduced", true);
        db.sql("UPDATE packages SET price_per_person = 333.33, discount_percent = 50 WHERE id = ?")
                .param(reduced).update();
        var preference = new UserPreference(me);
        preference.replace((short) 1, null, Set.of(), Set.of(), Instant.now());
        preferences.save(preference);
        reload();

        var cards = service.packageCards(5);
        assertThat(cards.get(0).id()).isEqualTo(reduced);
        assertThat(cards.get(0).pricePerPerson()).isEqualByComparingTo("166.67");
        assertThat(cards.get(1).id()).isEqualTo(full);
        assertThat(cards.get(1).pricePerPerson()).isEqualByComparingTo("300");
    }

    @Test
    void packageCatalogSupportsPopularityAmenitiesAndBookingHistory() {
        createPackageTables();
        long me = account("me");
        long other = account("other");
        long hotel = hotel("Paris", 4, pool());
        long secondHotel = hotel("Rome", 4);
        long popular = trip("Rome", true);
        long poolTrip = trip("Paris", true);
        long inactive = trip("Oslo", false);
        db.sql("""
                INSERT INTO package_hotels(package_id,hotel_id,nights,display_order)
                VALUES (?,?,1,0),(?,?,1,1)
                """).params(poolTrip, secondHotel, poolTrip, hotel).update();
        book(other, COMPLETED, null, popular, null);
        book(other, CONFIRMED, null, inactive, null);
        book(other, CANCELLED, null, poolTrip, null);
        reload();
        assertThat(service.recommendPackages()).containsExactly(
                new Recommendation(popular, 1, false), new Recommendation(poolTrip, 0, false));
        // Only amenities overlap. The two package destinations are otherwise equally good matches.
        long stay = hotel("Berlin", 4, pool());
        book(me, CONFIRMED, stay, null, null);
        reload();
        assertThat(service.recommendPackages(1)).extracting(Recommendation::id).containsExactly(poolTrip);
        // Remove the hotel signal so the next hotel ranking must come from the package alone.
        db.sql("UPDATE bookings SET status = 'CANCELLED' WHERE user_id = ? AND hotel_id = ?").params(me, stay).update();
        // No future departure: the past trip still influences hotel suggestions.
        db.sql("DELETE FROM package_departures WHERE package_id = ?").param(poolTrip).update();
        book(me, CONFIRMED, null, poolTrip, null);
        reload();
        assertThat(service.recommendPackages()).extracting(Recommendation::id).containsExactly(popular);
        assertThat(service.recommendHotels()).extracting(Recommendation::id).containsExactly(hotel, stay, secondHotel);
    }

    @Test
    void packageCardsReflectPreferenceChangesAndOmitInactiveTrips() throws Exception {
        createPackageTables();
        long me = account("me");
        long popular = trip("Rome", true);
        long match = trip("Paris", true);
        trip("Oslo", false);
        book(account("other"), COMPLETED, null, popular, null);
        reload();
        mvc.perform(get("/api/v1/recommendations/packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(popular))
                .andExpect(jsonPath("$.data[0].title").value("Rome"))
                .andExpect(jsonPath("$.data[0].destination").value("Rome"))
                .andExpect(jsonPath("$.data[0].durationDays").value(3))
                .andExpect(jsonPath("$.data[0].pricePerPerson").value(300))
                .andExpect(jsonPath("$.data[0].currency").value("TRY"))
                .andExpect(jsonPath("$.data[0].personalised").value(false))
                .andExpect(jsonPath("$.data[0].score").doesNotExist());

        var preference = new UserPreference(me);
        preference.replace(null, null, Set.of("Paris"), Set.of(), Instant.now());
        preferences.save(preference);
        reload();
        mvc.perform(get("/api/v1/recommendations/packages").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(match))
                .andExpect(jsonPath("$.data[0].personalised").value(true))
                .andExpect(jsonPath("$.data[0].score").isNumber());
    }

    private long account(String name) {
        return users.save(User.builder().email(name + "@example.org").passwordHash("x")
                .firstName(name).lastName("Test").build()).getId();
    }

    private Amenity pool() {
        return amenities.findByCode("POOL").orElseGet(() ->
                amenities.save(Amenity.builder().code("POOL").name("Pool").build()));
    }

    private long hotel(String city, int stars, Amenity... features) {
        return hotels.save(Hotel.builder().source("LOCAL").externalId(UUID.randomUUID().toString())
                .city(city).name(city).country("Test").stars((short) stars).amenities(Set.of(features)).build()).getId();
    }

    private long trip(String city, boolean active) {
        db.sql("""
                INSERT INTO packages (title,destination,duration_days,price_per_person,currency,active,created_at,updated_at)
                VALUES (?,?,3,300,'TRY',?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """).params(city, city, active).update();
        long id = db.sql("SELECT id FROM packages WHERE title = ?").param(city).query(Long.class).single();
        db.sql("INSERT INTO package_departures(package_id,departure_date,capacity) VALUES (?,?,10)")
                .params(id, today().plusDays(1)).update();
        return id;
    }

    private void book(long userId, BookingStatus status, Long hotelId, Long packageId, Map<String, Object> snapshot) {
        bookings.save(Booking.builder().bookingNumber(UUID.randomUUID().toString().substring(0, 12))
                .userId(userId).status(status).hotelId(hotelId).packageId(packageId).snapshotDetails(snapshot)
                .itemType(packageId == null ? BookingItemType.HOTEL : BookingItemType.PACKAGE)
                .travelerCount((short) 1).serviceStartDate(LocalDate.of(2026, 11, 1))
                .serviceEndDate(LocalDate.of(2026, 11, 4)).totalAmount(BigDecimal.TEN).currency("EUR")
                .expiresAt(Instant.parse("2026-10-01T00:00:00Z")).build());
    }

    private void reload() {
        em.flush();
        em.clear();
    }
}

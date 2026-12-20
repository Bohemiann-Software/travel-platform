package com.travelplatform;

import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.entity.User;
import com.travelplatform.repository.TravelPackageRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.BookingService;
import com.travelplatform.service.BookingTransitioner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A package booking takes seats on one departure date (real app, real tokens, H2). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PackageCapacityIntegrationTest {

    private static final LocalDate FIRST = LocalDate.now().plusDays(30);
    private static final LocalDate SECOND = LocalDate.now().plusDays(60);
    private static final int SEATS = 10;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TravelPackageRepository packageRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private BookingService bookingService;
    @Autowired
    private BookingTransitioner bookingTransitioner;

    private String token;
    private long packageId;
    private final List<Long> savedPackages = new ArrayList<>();

    @BeforeEach
    void setUp() {
        token = tokenForNewUser();
        packageId = savePackage(true, SEATS);
    }

    /** The H2 database is shared with other tests, which list all packages. */
    @AfterEach
    void removeOwnPackages() {
        packageRepository.deleteAllById(savedPackages);
    }

    @Test
    void packageCoverIsPersistedAndReturnedToTravellers() throws Exception {
        TravelPackage travelPackage = packageRepository.findById(packageId).orElseThrow();
        travelPackage.setCoverImageUrl("/uploads/package-cover.jpg");
        packageRepository.saveAndFlush(travelPackage);

        mockMvc.perform(get("/api/v1/packages/" + packageId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverImageUrl").value("/uploads/package-cover.jpg"));
    }

    @Test
    @DisplayName("a booking takes seats on its own departure date only")
    void booking_takesSeatsOfItsDateOnly() throws Exception {
        book(FIRST, 8).andExpect(status().isCreated());

        assertRemaining(FIRST, 2);
        assertRemaining(SECOND, SEATS);
    }

    @Test
    @DisplayName("more travellers than the seats left are refused with 409 and take nothing")
    void tooManyTravellers_areRefused() throws Exception {
        book(FIRST, 8).andExpect(status().isCreated());

        book(FIRST, 3).andExpect(status().isConflict());

        assertRemaining(FIRST, 2);
    }

    @Test
    @DisplayName("the last seats can be taken, after that the date is sold out")
    void soldOutDate_refusesEveryone() throws Exception {
        book(FIRST, SEATS).andExpect(status().isCreated());

        book(FIRST, 1).andExpect(status().isConflict());

        assertRemaining(FIRST, 0);
    }

    @Test
    @DisplayName("a paid booking keeps its seats")
    void confirmedBooking_keepsItsSeats() throws Exception {
        bookingService.confirm(idOf(book(FIRST, 4)));

        assertRemaining(FIRST, 6);
    }

    @Test
    @DisplayName("cancelling gives the seats back")
    void cancelledBooking_freesItsSeats() throws Exception {
        long id = idOf(book(FIRST, SEATS));

        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        assertRemaining(FIRST, SEATS);
        book(FIRST, SEATS).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("an expired booking gives the seats back")
    void expiredBooking_freesItsSeats() throws Exception {
        long id = idOf(book(FIRST, 4));

        bookingTransitioner.apply(id, BookingStatus.EXPIRED);

        assertRemaining(FIRST, SEATS);
    }

    @Test
    @DisplayName("a date the package does not depart on is refused with 400")
    void unknownDepartureDate_isRefused() throws Exception {
        book(FIRST.plusDays(1), 1).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("an unknown or unpublished package is refused with 404")
    void unknownOrUnpublishedPackage_isRefused() throws Exception {
        packageId = 999_999;
        book(FIRST, 1).andExpect(status().isNotFound());

        packageId = savePackage(false, SEATS);
        book(FIRST, 1).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("the price is the package price per person, whatever the client sends")
    void price_comesFromThePackage() throws Exception {
        book(FIRST, 3)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(1500.00))
                .andExpect(jsonPath("$.data.currency").value("EUR"));
    }

    @RepeatedTest(5)
    @DisplayName("two people asking for the last seat at once: only one gets it")
    void lastSeat_goesToOnePersonOnly() throws Exception {
        packageId = savePackage(true, 1);
        String other = tokenForNewUser();
        CountDownLatch start = new CountDownLatch(1);

        CompletableFuture<Integer> one = bookAfter(start, token);
        CompletableFuture<Integer> two = bookAfter(start, other);
        start.countDown();

        assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(201, 409);
    }

    private CompletableFuture<Integer> bookAfter(CountDownLatch start, String userToken) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                start.await();
                return book(userToken, FIRST, 1).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private ResultActions book(LocalDate departure, int travellers) throws Exception {
        return book(token, departure, travellers);
    }

    private ResultActions book(String userToken, LocalDate departure, int travellers) throws Exception {
        String body = """
                {
                  "itemType": "PACKAGE",
                  "packageId": %d,
                  "travelerCount": %d,
                  "serviceStartDate": "%s",
                  "serviceEndDate": "%s",
                  "totalAmount": 1.00,
                  "currency": "TRY"
                }
                """.formatted(packageId, travellers, departure, departure.plusDays(4));
        return mockMvc.perform(post("/api/v1/bookings")
                .header(HttpHeaders.AUTHORIZATION, bearer(userToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long idOf(ResultActions created) throws Exception {
        String json = created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.data.id")).longValue();
    }

    private void assertRemaining(LocalDate departure, int seats) throws Exception {
        mockMvc.perform(get("/api/v1/packages/" + packageId).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departures[?(@.departureDate == '%s')].remainingCapacity"
                        .formatted(departure)).value(seats));
    }

    private long savePackage(boolean active, int seats) {
        LinkedHashSet<TravelPackage.PackageDeparture> departures = new LinkedHashSet<>();
        departures.add(new TravelPackage.PackageDeparture(FIRST, seats));
        departures.add(new TravelPackage.PackageDeparture(SECOND, seats));
        long id = packageRepository.save(TravelPackage.builder()
                .title("Cappadocia " + UUID.randomUUID())
                .destination("Nevsehir")
                .durationDays((short) 5)
                .pricePerPerson(new BigDecimal("500.00"))
                .currency("EUR")
                .active(active)
                .departures(departures)
                .build()).getId();
        savedPackages.add(id);
        return id;
    }

    private String tokenForNewUser() {
        String email = UUID.randomUUID() + "@example.com";
        userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName("Test").lastName("User")
                .build());
        return jwtUtils.generateToken(email, List.of("ROLE_USER"));
    }

    private static String bearer(String userToken) {
        return "Bearer " + userToken;
    }
}

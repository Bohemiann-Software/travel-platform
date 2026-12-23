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
import org.springframework.security.test.context.support.WithMockUser;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
    void packagePricesAdultsAndChildrenOnTheServerAndCountsAllSeats() throws Exception {
        TravelPackage travelPackage = packageRepository.findById(packageId).orElseThrow();
        travelPackage.setDoublePriceTotal(new BigDecimal("801.01"));
        packageRepository.saveAndFlush(travelPackage);
        String body = """
                {"itemType":"PACKAGE","packageId":%d,"travelerCount":3,"adultCount":2,"childCount":1,
                 "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":1,"currency":"EUR"}
                """.formatted(packageId, FIRST, FIRST.plusDays(4));
        mockMvc.perform(post("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body.replace("\"childCount\":1", "\"childCount\":0")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(1201.52))
                .andExpect(jsonPath("$.data.snapshotDetails.adultCount").value(2))
                .andExpect(jsonPath("$.data.snapshotDetails.childCount").value(1));
        assertRemaining(FIRST, SEATS - 3);
    }

    @Test
    void packageBookingLimitsChildrenToFifteen() throws Exception {
        packageId = savePackage(true, 20);
        String body = """
                {"itemType":"PACKAGE","packageId":%d,"travelerCount":17,"adultCount":1,"childCount":16,
                 "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":1,"currency":"EUR"}
                """.formatted(packageId, FIRST, FIRST.plusDays(4));
        mockMvc.perform(post("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("\"travelerCount\":17", "\"travelerCount\":16").replace("\"childCount\":16", "\"childCount\":15")))
                .andExpect(status().isCreated());
    }

    @Test
    void legacyPackageBookingLimitsTotalTravelersToSeventeen() throws Exception {
        packageId = savePackage(true, 20);
        book(FIRST, 18).andExpect(status().isBadRequest());
        book(FIRST, 17).andExpect(status().isCreated());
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

    @Test
    void startingOptionsHaveIndependentPricesSeatsAndServerSnapshots() throws Exception {
        String us = UUID.randomUUID().toString();
        String tr = UUID.randomUUID().toString();
        packageId = savePackageWithStartingOptions(us, tr);

        bookOption(us, FIRST, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(1800.00))
                .andExpect(jsonPath("$.data.currency").value("EUR"))
                .andExpect(jsonPath("$.data.snapshotDetails.route").value("JFK → IST"))
                .andExpect(jsonPath("$.data.snapshotDetails.originCountryCode").value("US"));
        bookOption(us, FIRST, 1).andExpect(status().isConflict());
        bookOption(tr, FIRST, 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(400.00))
                .andExpect(jsonPath("$.data.snapshotDetails.route").value("IST → FCO"));
        bookOption(tr, SECOND, 1).andExpect(status().isBadRequest());
        book(FIRST, 1).andExpect(status().isBadRequest());
        bookOption(UUID.randomUUID().toString(), FIRST, 1).andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/packages/" + packageId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startingOptions[?(@.key == '%s')].remainingCapacity".formatted(us)).value(0))
                .andExpect(jsonPath("$.data.startingOptions[?(@.key == '%s')].remainingCapacity".formatted(tr)).value(2));
    }

    @Test
    void cancellingStartingOptionBookingReleasesOnlyItsSeats() throws Exception {
        String us = UUID.randomUUID().toString();
        String tr = UUID.randomUUID().toString();
        packageId = savePackageWithStartingOptions(us, tr);
        long id = idOf(bookOption(us, FIRST, 2));
        bookOption(tr, FIRST, 1).andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        bookOption(us, FIRST, 2).andExpect(status().isCreated());
        bookOption(tr, FIRST, 3).andExpect(status().isConflict());
    }

    @Test
    void simultaneousBookingsCannotOversellAStartingOption() throws Exception {
        String us = UUID.randomUUID().toString();
        packageId = savePackageWithStartingOptions(us, UUID.randomUUID().toString());
        String other = tokenForNewUser();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> first = bookOptionAfter(start, token, us);
        CompletableFuture<Integer> second = bookOptionAfter(start, other, us);
        start.countDown();
        assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    @WithMockUser(username = "starting-admin@example.com", roles = "ADMIN")
    void adminCanCreateAndEditStartingOptionsButCannotRemoveBookedOnes() throws Exception {
        userRepository.save(User.builder().email("starting-admin@example.com").passwordHash("!")
                .firstName("Admin").lastName("User").build());
        String flight = """
                {"source":"duffel","offerId":"offer-1","origin":"JFK","destination":"IST",
                 "airline":"Airline","flightNumber":"US1","departureAt":"%sT08:00:00"}
                """.formatted(FIRST);
        String returnFlight = """
                {"source":"duffel","offerId":"return-1","origin":"IST","destination":"JFK",
                 "airline":"Airline","flightNumber":"US2","departureAt":"%sT08:00:00"}
                """.formatted(FIRST.plusDays(4));
        String body = """
                {"title":"Starting points","destination":"Istanbul","durationDays":5,
                 "pricePerPerson":800,"currency":"EUR",
                 "componentCosts":{"flights":[{"source":"duffel","offerId":"offer-1","amount":250,"currency":"EUR"}],"hotels":[{"hotelId":7,"single":{"amount":100,"currency":"EUR","checkIn":"2030-01-15","checkOut":"2030-01-18","rooms":1}}]},
                 "departures":[{"departureDate":"%s","capacity":99}],
                 "startingOptions":[{"departureDate":"%s","capacity":2,"pricePerPerson":900,"doublePriceTotal":1500,"flight":%s,"returnFlight":%s}]}
                """.formatted(FIRST, FIRST, flight, returnFlight);
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace(
                                "\"flights\":[{\"source\":\"duffel\",\"offerId\":\"offer-1\",\"amount\":250,\"currency\":\"EUR\"}]",
                                "\"flights\":[null]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace(",\"returnFlight\":" + returnFlight, "")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace(FIRST.plusDays(4).toString(), FIRST.plusDays(3).toString())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("\"destination\":\"JFK\"", "\"destination\":\"SVO\"")))
                .andExpect(status().isBadRequest());
        String response = mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startingOptions[0].countryCode").value("US"))
                .andExpect(jsonPath("$.data.componentCosts").doesNotExist())
                .andExpect(jsonPath("$.data.startingOptions[0].returnFlight.destination").value("JFK"))
                .andExpect(jsonPath("$.data.startingOptions[0].doublePriceTotal").value(1500))
                .andExpect(jsonPath("$.data.pricePerPerson").value(900))
                .andExpect(jsonPath("$.data.departures[0].capacity").value(2))
                .andReturn().getResponse().getContentAsString();
        packageId = ((Number) JsonPath.read(response, "$.data.id")).longValue();
        savedPackages.add(packageId);
        mockMvc.perform(get("/api/v1/packages/" + packageId + "/component-costs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.flights[0].amount").value(250))
                .andExpect(jsonPath("$.data.hotels[0].single.checkIn").value("2030-01-15"));
        mockMvc.perform(get("/api/v1/packages/" + packageId + "/component-costs").with(user("traveler").roles("USER")))
                .andExpect(status().isForbidden());
        String key = JsonPath.read(response, "$.data.startingOptions[0].key");
        String update = """
                {"title":"Updated","destination":"Istanbul","durationDays":5,
                 "pricePerPerson":950,"currency":"EUR",
                 "componentCosts":{"flights":[{"source":"duffel","offerId":"offer-1","amount":260,"currency":"EUR"}],"hotels":[]},
                 "departures":[{"departureDate":"%s","capacity":3}],
                 "startingOptions":[{"key":"%s","departureDate":"%s","capacity":3,
                  "pricePerPerson":950,"doublePriceTotal":1500,"flight":%s,"returnFlight":%s}]}
                """.formatted(FIRST, key, FIRST, flight, returnFlight);
        mockMvc.perform(put("/api/v1/packages/" + packageId).contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startingOptions[0].key").value(key))
                .andExpect(jsonPath("$.data.startingOptions[0].pricePerPerson").value(950));
        mockMvc.perform(get("/api/v1/packages/" + packageId + "/component-costs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.flights[0].amount").value(260));
        bookOption(key, FIRST, 2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(1500))
                .andExpect(jsonPath("$.data.snapshotDetails.returnRoute").value("IST → JFK"))
                .andExpect(jsonPath("$.data.snapshotDetails.returnFlightNumbers").value("US2"));

        String removeOptions = """
                {"title":"Updated","destination":"Istanbul","durationDays":5,"pricePerPerson":950,
                 "currency":"EUR","departures":[{"departureDate":"%s","capacity":3}],"startingOptions":[]}
                """.formatted(FIRST);
        mockMvc.perform(put("/api/v1/packages/" + packageId).contentType(MediaType.APPLICATION_JSON).content(removeOptions))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/packages/" + packageId).contentType(MediaType.APPLICATION_JSON)
                        .content(update.replace("offer-1", "other-flight")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/packages/" + packageId).contentType(MediaType.APPLICATION_JSON)
                        .content(update.replace("return-1", "other-return")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "timezone-admin@example.com", roles = "ADMIN")
    void returnFlightLocalTimeIsNotComparedWithAnotherAirportsTimeZone() throws Exception {
        userRepository.save(User.builder().email("timezone-admin@example.com").passwordHash("!")
                .firstName("Admin").lastName("User").build());
        String body = """
                {"title":"Starting points","destination":"New York","durationDays":1,
                 "pricePerPerson":900,"currency":"EUR",
                 "departures":[{"departureDate":"%s","capacity":2}],
                 "startingOptions":[{"departureDate":"%s","capacity":2,"pricePerPerson":900,
                   "flight":{"source":"duffel","offerId":"out","origin":"IST","destination":"JFK",
                     "departureAt":"%sT23:30:00"},
                   "returnFlight":{"source":"duffel","offerId":"back","origin":"JFK","destination":"IST",
                     "departureAt":"%sT20:00:00"}}]}
                """.formatted(FIRST, FIRST, FIRST, FIRST);
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("T20:00:00", "T25:00:00")))
                .andExpect(status().isBadRequest());
        String response = mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        savedPackages.add(((Number) JsonPath.read(response, "$.data.id")).longValue());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCannotAttachAnUnknownAirportOrWrongDate() throws Exception {
        String body = """
                {"title":"Starting points","destination":"Istanbul","durationDays":5,
                 "pricePerPerson":900,"currency":"EUR",
                 "departures":[{"departureDate":"%s","capacity":2}],
                 "startingOptions":[{"departureDate":"%s","capacity":2,"pricePerPerson":900,
                   "flight":{"source":"duffel","offerId":"offer-1","origin":"JFK",
                     "destination":"IST","departureAt":"%sT08:00:00"}}]}
                """.formatted(FIRST, FIRST, SECOND);
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/packages").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace(SECOND.toString(), FIRST.toString()).replace("JFK", "ZZZ")))
                .andExpect(status().isBadRequest());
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

    private CompletableFuture<Integer> bookOptionAfter(CountDownLatch start, String userToken, String key) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                start.await();
                return bookOption(userToken, key, FIRST, 2).andReturn().getResponse().getStatus();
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

    private ResultActions bookOption(String key, LocalDate departure, int travellers) throws Exception {
        return bookOption(token, key, departure, travellers);
    }

    private ResultActions bookOption(String userToken, String key, LocalDate departure, int travellers) throws Exception {
        String body = """
                {
                  "itemType": "PACKAGE", "packageId": %d, "startingOptionKey": "%s",
                  "travelerCount": %d, "adultCount": %d, "childCount": %d, "serviceStartDate": "%s", "serviceEndDate": "%s",
                  "totalAmount": 1.00, "currency": "TRY",
                  "snapshotDetails": {"route": "forged"}
                }
                """.formatted(packageId, key, travellers, Math.min(2, travellers), Math.max(0, travellers - 2), departure, departure.plusDays(4));
        return mockMvc.perform(post("/api/v1/bookings")
                .header(HttpHeaders.AUTHORIZATION, bearer(userToken))
                .contentType(MediaType.APPLICATION_JSON).content(body));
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

    private long savePackageWithStartingOptions(String us, String tr) {
        LinkedHashSet<TravelPackage.PackageDeparture> departures = new LinkedHashSet<>();
        departures.add(new TravelPackage.PackageDeparture(FIRST, 5));
        LinkedHashSet<TravelPackage.StartingOption> options = new LinkedHashSet<>();
        options.add(new TravelPackage.StartingOption(us, FIRST, 2, new BigDecimal("900.00"),
                "duffel", "us-offer", "JFK", "IST", "Airline", "US1",
                FIRST + "T08:00:00", FIRST + "T18:00:00", 600, 0));
        options.add(new TravelPackage.StartingOption(tr, FIRST, 3, new BigDecimal("400.00"),
                "duffel", "tr-offer", "IST", "FCO", "Airline", "TR1",
                FIRST + "T10:00:00", FIRST + "T12:00:00", 120, 0));
        long id = packageRepository.save(TravelPackage.builder()
                .title("Options " + UUID.randomUUID()).destination("Rome").durationDays((short) 5)
                .pricePerPerson(new BigDecimal("400.00")).currency("EUR").active(true)
                .departures(departures).startingOptions(options).build()).getId();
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

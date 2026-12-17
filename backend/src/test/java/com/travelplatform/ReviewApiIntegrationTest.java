package com.travelplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.Booking;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.entity.User;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.TravelPackageRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reviews and ratings through the real HTTP stack: security, validation, the rules of glossary 4.5,
 * admin deletion and the average (FR-40, FR-55 to FR-57; scenarios SC-10 and SC-12).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ReviewApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private HotelRepository hotelRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private TravelPackageRepository travelPackageRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private record Account(Long id, String token) {
    }

    private Account account(String first, String last, String role) {
        String email = UUID.randomUUID() + "@example.com";
        User user = userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName(first).lastName(last).build());
        return new Account(user.getId(), jwtUtils.generateToken(email, List.of(role)));
    }

    private Account traveler(String first, String last) {
        return account(first, last, "ROLE_USER");
    }

    private Hotel hotel() {
        return hotelRepository.save(Hotel.builder()
                .source("MOCK").externalId(UUID.randomUUID().toString()).name("Bosphorus Palace")
                .city("Istanbul").country("Turkey").build());
    }

    private Booking booking(Account owner, BookingItemType type, BookingStatus status, Long hotelId, Long packageId) {
        return bookingRepository.save(Booking.builder()
                .bookingNumber(UUID.randomUUID().toString().substring(0, 12))
                .userId(owner.id()).itemType(type).hotelId(hotelId).packageId(packageId).status(status)
                .travelerCount((short) 2)
                .serviceStartDate(LocalDate.of(2026, 11, 1)).serviceEndDate(LocalDate.of(2026, 11, 4))
                .totalAmount(new BigDecimal("300.00")).currency("EUR")
                .expiresAt(Instant.parse("2026-10-01T00:00:00Z"))
                .build());
    }

    private static MockHttpServletRequestBuilder as(Account who, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + who.token());
    }

    private static MockHttpServletRequestBuilder write(long bookingId, Object rating, String comment) {
        String ratingJson = rating instanceof String ? "\"" + rating + "\"" : String.valueOf(rating);
        return post("/api/v1/reviews").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookingId\":" + bookingId + ",\"rating\":" + ratingJson
                        + ",\"comment\":\"" + comment + "\"}");
    }

    private long createReview(Account who, Booking booking, int rating, String comment) throws Exception {
        MvcResult result = mockMvc.perform(as(who, write(booking.getId(), rating, comment)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.path("data").path("id").asLong();
    }

    @Test
    @DisplayName("reading reviews is public and an empty hotel has no average")
    void list_isPublic_andEmptyHasNoAverage() throws Exception {
        Hotel hotel = hotel();

        mockMvc.perform(get("/api/v1/reviews").param("hotelId", hotel.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0))
                .andExpect(jsonPath("$.data.rating.count").value(0))
                .andExpect(jsonPath("$.data.rating.average").doesNotExist());
    }

    @Test
    @DisplayName("listing needs exactly one target")
    void list_withoutTarget_isBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/reviews")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/reviews").param("hotelId", "1").param("packageId", "2"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("writing needs a login")
    void create_withoutLogin_isUnauthorized() throws Exception {
        mockMvc.perform(write(1, 5, "Nice")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reviews/eligibility").param("hotelId", "1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a completed booking is reviewed, shown with the author's name and counted in the average")
    void create_thenList_showsReviewAndAverage() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Account ali = traveler("Ali", "Demir");

        createReview(elif, booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null),
                4, "Lovely stay");
        createReview(ali, booking(ali, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null),
                5, "Perfect");

        MvcResult result = mockMvc.perform(get("/api/v1/reviews").param("hotelId", hotel.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.rating.count").value(2))
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        assertThat(data.path("rating").path("average").asDouble()).isEqualTo(4.5);
        List<String> names = data.path("content").findValuesAsText("authorName");
        assertThat(names).containsExactlyInAnyOrder("Elif K.", "Ali D.");
        // no e-mail address or user id is ever returned
        assertThat(result.getResponse().getContentAsString()).doesNotContain("@example.com").doesNotContain("userId");
    }

    @Test
    @DisplayName("a package booking is reviewed through the package")
    void create_packageBooking_isListedUnderThePackage() throws Exception {
        Account elif = traveler("Elif", "Kaya");
        createReview(elif, booking(elif, BookingItemType.PACKAGE, BookingStatus.COMPLETED, null, 77L), 3, "Okay");

        mockMvc.perform(get("/api/v1/reviews").param("packageId", "77"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.rating.average").value(3.0));
    }

    @Test
    @DisplayName("package details include activity catalog data and the published review average")
    void packageDetail_includesActivityAndPublishedRating() throws Exception {
        Account elif = traveler("Elif", "Kaya");
        Activity activity = new Activity();
        activity.setName("Bosphorus Cruise");
        activity.setCity("Istanbul");
        activity.setDescription("A guided cruise");
        activity.setDurationMinutes(90);
        activity.setPrice(new BigDecimal("35.00"));
        activity.setCurrency("EUR");
        Activity savedActivity = activityRepository.saveAndFlush(activity);

        TravelPackage travelPackage = TravelPackage.builder()
                .title("Istanbul Escape")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .active(true)
                .departures(new LinkedHashSet<>(List.of(
                        new TravelPackage.PackageDeparture(LocalDate.now().plusDays(10), 20))))
                .activities(new LinkedHashSet<>(List.of(
                        new TravelPackage.PackageActivity(savedActivity.getId(), (short) 2))))
                .build();
        TravelPackage savedPackage = travelPackageRepository.saveAndFlush(travelPackage);
        createReview(elif, booking(elif, BookingItemType.PACKAGE, BookingStatus.COMPLETED,
                null, savedPackage.getId()), 4, "Great trip");

        mockMvc.perform(get("/api/v1/packages/{id}", savedPackage.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ourRating.average").value(4.0))
                .andExpect(jsonPath("$.data.ourRating.count").value(1))
                .andExpect(jsonPath("$.data.activities[0].activityId").value(savedActivity.getId()))
                .andExpect(jsonPath("$.data.activities[0].name").value("Bosphorus Cruise"))
                .andExpect(jsonPath("$.data.activities[0].city").value("Istanbul"))
                .andExpect(jsonPath("$.data.activities[0].dayNumber").value(2));

        mockMvc.perform(get("/api/v1/packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].ourRating.average").value(4.0))
                .andExpect(jsonPath("$.data[0].activities[0].name").value("Bosphorus Cruise"));
    }

    @Test
    @DisplayName("the review rules are enforced: not completed, flight, someone else's booking")
    void create_breakingTheRules_isRefused() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Account ali = traveler("Ali", "Demir");

        Booking confirmed = booking(elif, BookingItemType.HOTEL, BookingStatus.CONFIRMED, hotel.getId(), null);
        mockMvc.perform(as(elif, write(confirmed.getId(), 4, "Not yet")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        Booking flight = booking(elif, BookingItemType.FLIGHT, BookingStatus.COMPLETED, null, null);
        mockMvc.perform(as(elif, write(flight.getId(), 4, "Flight")))
                .andExpect(status().isBadRequest());

        Booking completed = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);
        mockMvc.perform(as(ali, write(completed.getId(), 4, "Not mine")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("the rating must be 1 to 5 and the comment must not be empty")
    void create_invalidInput_isBadRequest() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Booking completed = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);

        mockMvc.perform(as(elif, write(completed.getId(), 6, "Too high"))).andExpect(status().isBadRequest());
        mockMvc.perform(as(elif, write(completed.getId(), 0, "Too low"))).andExpect(status().isBadRequest());
        mockMvc.perform(as(elif, write(completed.getId(), 4, "   "))).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a second review of the same booking or the same hotel is refused (SC-12)")
    void create_twice_isRefused() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Booking first = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);
        createReview(elif, first, 4, "First");

        mockMvc.perform(as(elif, write(first.getId(), 5, "Same booking"))).andExpect(status().isConflict());

        Booking second = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);
        mockMvc.perform(as(elif, write(second.getId(), 5, "Same hotel, new booking")))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("only an admin can delete; the review leaves the page and the average, and cannot be rewritten (SC-10)")
    void delete_isAdminOnly_andKeepsTheAuthorFromReviewingAgain() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Account ali = traveler("Ali", "Demir");
        Account admin = account("Selin", "Admin", "ROLE_ADMIN");
        long badReview = createReview(elif,
                booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null), 1, "Rude");
        createReview(ali, booking(ali, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null),
                5, "Great");

        mockMvc.perform(delete("/api/v1/reviews/{id}", badReview)).andExpect(status().isUnauthorized());
        mockMvc.perform(as(elif, delete("/api/v1/reviews/{id}", badReview))).andExpect(status().isForbidden());

        mockMvc.perform(as(admin, delete("/api/v1/reviews/{id}", badReview)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETED"));

        mockMvc.perform(get("/api/v1/reviews").param("hotelId", hotel.getId().toString()))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.rating.count").value(1))
                .andExpect(jsonPath("$.data.rating.average").value(5.0));

        mockMvc.perform(as(admin, delete("/api/v1/reviews/{id}", badReview))).andExpect(status().isNotFound());

        // the deleted review still counts: a new completed booking does not allow a new review
        Booking again = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);
        mockMvc.perform(as(elif, write(again.getId(), 5, "Second try"))).andExpect(status().isConflict());
        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotel.getId().toString())))
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.reason").value("ALREADY_REVIEWED"));
    }

    @Test
    @DisplayName("the author edits their own review: the page and the average follow, and nobody else can")
    void update_isForTheAuthorOnly_andChangesTheAverage() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Account ali = traveler("Ali", "Demir");
        long review = createReview(elif,
                booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null), 2, "Noisy");
        String edit = "{\"rating\":4,\"comment\":\"Quieter than I thought\"}";

        mockMvc.perform(put("/api/v1/reviews/{id}", review).contentType(MediaType.APPLICATION_JSON).content(edit))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(as(ali, put("/api/v1/reviews/{id}", review)
                        .contentType(MediaType.APPLICATION_JSON).content(edit)))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(elif, put("/api/v1/reviews/{id}", review)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":9,\"comment\":\"x\"}")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(elif, put("/api/v1/reviews/{id}", review)
                        .contentType(MediaType.APPLICATION_JSON).content(edit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rating").value(4))
                .andExpect(jsonPath("$.data.comment").value("Quieter than I thought"));

        mockMvc.perform(get("/api/v1/reviews").param("hotelId", hotel.getId().toString()))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.rating.average").value(4.0));
        // the page finds the author's own review through the eligibility answer
        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotel.getId().toString())))
                .andExpect(jsonPath("$.data.reason").value("ALREADY_REVIEWED"))
                .andExpect(jsonPath("$.data.myReview.id").value(review))
                .andExpect(jsonPath("$.data.myReview.comment").value("Quieter than I thought"));
        mockMvc.perform(as(ali, get("/api/v1/reviews/eligibility").param("hotelId", hotel.getId().toString())))
                .andExpect(jsonPath("$.data.myReview").doesNotExist());
    }

    @Test
    @DisplayName("a review that an admin deleted cannot be edited")
    void update_deletedReview_isRefused() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        Account admin = account("Selin", "Admin", "ROLE_ADMIN");
        long review = createReview(elif,
                booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null), 1, "Rude");
        mockMvc.perform(as(admin, delete("/api/v1/reviews/{id}", review))).andExpect(status().isOk());

        mockMvc.perform(as(elif, put("/api/v1/reviews/{id}", review).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Sorry\"}")))
                .andExpect(status().isConflict());
        // and it does not show up as the author's review to edit
        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotel.getId().toString())))
                .andExpect(jsonPath("$.data.reason").value("ALREADY_REVIEWED"))
                .andExpect(jsonPath("$.data.myReview").doesNotExist());
    }

    @Test
    @DisplayName("eligibility tells the page whether to show the review form")
    void eligibility_followsTheBookings() throws Exception {
        Hotel hotel = hotel();
        Account elif = traveler("Elif", "Kaya");
        String hotelId = hotel.getId().toString();

        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotelId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.reason").value("NO_COMPLETED_BOOKING"));

        Booking completed = booking(elif, BookingItemType.HOTEL, BookingStatus.COMPLETED, hotel.getId(), null);
        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotelId)))
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.bookingId").value(completed.getId()));

        createReview(elif, completed, 4, "Done");
        mockMvc.perform(as(elif, get("/api/v1/reviews/eligibility").param("hotelId", hotelId)))
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.reason").value("ALREADY_REVIEWED"));
    }
}

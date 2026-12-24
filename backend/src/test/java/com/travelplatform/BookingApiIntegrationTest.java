package com.travelplatform;

import com.travelplatform.service.pricing.BookingPriceResolver;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real app (security chain, JWT filter, controller, service, H2) with real tokens.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingApiIntegrationTest {

    // the offers here are made up, so no provider could price them
    @MockBean
    private BookingPriceResolver bookingPriceResolver;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private String token;

    @BeforeEach
    void signIn() {
        TrustedPrices.stub(bookingPriceResolver);
        token = tokenForNewUser();
    }

    private String tokenForNewUser() {
        String email = UUID.randomUUID() + "@example.com";
        userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName("Test").lastName("User")
                .build());
        return jwtUtils.generateToken(email, List.of("ROLE_USER"));
    }

    private static MockHttpServletRequestBuilder as(String userToken, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken);
    }

    private String flightBody() {
        LocalDate start = LocalDate.now().plusDays(10);
        return """
                {
                  "itemType": "FLIGHT",
                  "externalOfferId": "OFFER-1",
                  "travelerCount": 2,
                  "serviceStartDate": "%s",
                  "serviceEndDate": "%s",
                  "totalAmount": 1500.00,
                  "currency": "TRY"
                }
                """.formatted(start, start.plusDays(4));
    }

    private MockHttpServletRequestBuilder createRequest() {
        return post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(flightBody());
    }

    private long createBooking(String userToken) throws Exception {
        MvcResult result = mockMvc.perform(as(userToken, createRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("a booking can be created, read, listed and cancelled; cancelling twice and unknown ids give 409 and 404")
    void bookingLifecycle_createGetListCancel() throws Exception {
        long id = createBooking(token);

        mockMvc.perform(as(token, get("/api/v1/bookings/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));

        mockMvc.perform(as(token, get("/api/v1/bookings")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == %d)]".formatted(id)).exists());

        mockMvc.perform(as(token, post("/api/v1/bookings/" + id + "/cancel")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(as(token, post("/api/v1/bookings/" + id + "/cancel")))
                .andExpect(status().isConflict());

        mockMvc.perform(as(token, get("/api/v1/bookings/999999")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a real provider offer id, much longer than 255 characters, is stored and returned unchanged")
    void longOfferId_isStoredAndReturned() throws Exception {
        String offerId = "G".repeat(1000);

        MvcResult result = mockMvc.perform(as(token, post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(flightBody().replace("OFFER-1", offerId))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();

        mockMvc.perform(as(token, get("/api/v1/bookings/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.externalOfferId").value(offerId));
    }

    @Test
    @DisplayName("a confirmed booking with no payment to refund cannot be cancelled (409) and stays CONFIRMED")
    void confirmedBooking_cancel_returns409() throws Exception {
        long id = createBooking(token);
        bookingService.confirm(id);

        mockMvc.perform(as(token, post("/api/v1/bookings/" + id + "/cancel")))
                .andExpect(status().isConflict());

        mockMvc.perform(as(token, get("/api/v1/bookings/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("a user cannot read, list or cancel another user's booking")
    void bookingOfAnotherUser_isInvisible() throws Exception {
        long id = createBooking(token);
        String stranger = tokenForNewUser();

        mockMvc.perform(as(stranger, get("/api/v1/bookings/" + id)))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, post("/api/v1/bookings/" + id + "/cancel")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, get("/api/v1/bookings")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @DisplayName("without a token the bookings route answers 401")
    void bookingsRoute_noToken_isUnauthorized() throws Exception {
        mockMvc.perform(createRequest()).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a valid token of a user that does not exist answers 401")
    void bookingsRoute_tokenOfUnknownUser_isUnauthorized() throws Exception {
        String ghost = jwtUtils.generateToken("ghost@example.com", List.of("ROLE_USER"));

        MvcResult result = mockMvc.perform(as(ghost, get("/api/v1/bookings"))).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
    }
}

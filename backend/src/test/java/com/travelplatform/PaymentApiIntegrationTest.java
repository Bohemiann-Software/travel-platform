package com.travelplatform;

import com.travelplatform.service.pricing.BookingPriceResolver;
import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.BookingAvailabilityChecker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real app (security chain, JWT filter, controllers, services, H2) with the mock payment gateway.
 * No call goes to iyzico.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentApiIntegrationTest {

    // the offers here are made up, so no provider could price them
    @MockBean
    private BookingPriceResolver bookingPriceResolver;

    /** The test books a made-up offer id; the provider re-check is not what these tests are about (a mock answers "still available"). */
    @MockBean
    private BookingAvailabilityChecker availabilityChecker;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PaymentRepository paymentRepository;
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
                .email(email).passwordHash("!").firstName("Test").lastName("User").build());
        return jwtUtils.generateToken(email, List.of("ROLE_USER"));
    }

    private static MockHttpServletRequestBuilder as(String userToken, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken);
    }

    private long createBooking(String userToken) throws Exception {
        LocalDate start = LocalDate.now().plusDays(10);
        String body = """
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
        MvcResult result = mockMvc.perform(as(userToken, post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private long startPayment(String userToken, long bookingId) throws Exception {
        MvcResult result = mockMvc.perform(as(userToken, post("/api/v1/bookings/" + bookingId + "/payments")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.paymentPageUrl").isNotEmpty())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.paymentId")).longValue();
    }

    private String tokenOf(long paymentId) {
        return paymentRepository.findById(paymentId).orElseThrow().getToken();
    }

    /** The gateway's browser redirect: no Authorization header, only the token. */
    private MockHttpServletRequestBuilder callback(String checkoutToken) {
        return post("/api/v1/payments/iyzico/callback").param("token", checkoutToken);
    }

    private void assertBookingStatus(String userToken, long bookingId, String expected) throws Exception {
        mockMvc.perform(as(userToken, get("/api/v1/bookings/" + bookingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(expected));
    }

    @Test
    @DisplayName("pay a booking: start, callback with the token, then the booking is CONFIRMED and the payment SUCCEEDED")
    void payment_endToEnd_confirmsBooking() throws Exception {
        long bookingId = createBooking(token);
        long paymentId = startPayment(token, bookingId);

        mockMvc.perform(callback(tokenOf(paymentId)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("status=success")))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("bookingNumber=PRN-")));

        assertBookingStatus(token, bookingId, "CONFIRMED");
        mockMvc.perform(as(token, get("/api/v1/payments/" + paymentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.amount").value(1500.00))
                .andExpect(jsonPath("$.data.currency").value("TRY"));
    }

    @Test
    @DisplayName("starting a payment without a token is refused with 401")
    void start_withoutToken_returns401() throws Exception {
        long bookingId = createBooking(token);

        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/payments"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("another user's booking cannot be paid and another user's payment cannot be read: both 404")
    void otherUsersBookingAndPayment_return404() throws Exception {
        long bookingId = createBooking(token);
        long paymentId = startPayment(token, bookingId);
        String stranger = tokenForNewUser();

        mockMvc.perform(as(stranger, post("/api/v1/bookings/" + bookingId + "/payments")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, get("/api/v1/payments/" + paymentId)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a second callback with the same token answers success again and changes nothing")
    void callback_sameTokenTwice_isHarmless() throws Exception {
        long bookingId = createBooking(token);
        long paymentId = startPayment(token, bookingId);
        String checkoutToken = tokenOf(paymentId);

        mockMvc.perform(callback(checkoutToken)).andExpect(status().isSeeOther());
        mockMvc.perform(callback(checkoutToken))
                .andExpect(status().isSeeOther())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("status=success")));

        assertBookingStatus(token, bookingId, "CONFIRMED");
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("a payment that arrives after the booking was cancelled is recorded and refunded, the booking stays CANCELLED")
    void callback_afterCancel_keepsBookingCancelled() throws Exception {
        long bookingId = createBooking(token);
        long paymentId = startPayment(token, bookingId);
        mockMvc.perform(as(token, post("/api/v1/bookings/" + bookingId + "/cancel"))).andExpect(status().isOk());

        mockMvc.perform(callback(tokenOf(paymentId)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("status=failed")));

        assertBookingStatus(token, bookingId, "CANCELLED");
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    @DisplayName("a cancelled booking cannot be paid: 409, and no payment is created")
    void start_cancelledBooking_returns409() throws Exception {
        long bookingId = createBooking(token);
        mockMvc.perform(as(token, post("/api/v1/bookings/" + bookingId + "/cancel"))).andExpect(status().isOk());

        mockMvc.perform(as(token, post("/api/v1/bookings/" + bookingId + "/payments")))
                .andExpect(status().isConflict());

        assertThat(paymentRepository.findByBookingId(bookingId)).isEmpty();
    }

    @Test
    @DisplayName("a callback with an unknown token redirects with status=failed and touches nothing")
    void callback_unknownToken_redirectsFailed() throws Exception {
        mockMvc.perform(callback("not-a-real-token"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("status=failed")));
    }
}

package com.travelplatform;

import com.travelplatform.service.pricing.BookingPriceResolver;
import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.User;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.gateway.IyzicoSignature;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.ZoneId;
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
 * iyzico's webhook through the real app, with the mock gateway answering the "what happened to this checkout"
 * question. The secret key below is made up: it only has to match on both sides of the signature.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "payment.iyzico.secret-key=webhook-test-secret")
class PaymentWebhookIntegrationTest {

    // the offers here are made up, so no provider could price them
    @MockBean
    private BookingPriceResolver bookingPriceResolver;

    private static final String SECRET = "webhook-test-secret";
    private static final String WEBHOOK = "/api/v1/payments/iyzico/webhook";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private JwtUtils jwtUtils;

    /** The tests book a made-up offer id; the provider re-check before payment is not what they are about. */
    @MockBean
    private BookingAvailabilityChecker availabilityChecker;

    private String token;

    @BeforeEach
    void signIn() {
        TrustedPrices.stub(bookingPriceResolver);
        String email = UUID.randomUUID() + "@example.com";
        userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName("Test").lastName("User").build());
        token = jwtUtils.generateToken(email, List.of("ROLE_USER"));
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private long createBooking() throws Exception {
        LocalDate start = LocalDate.now(ZoneId.of("Europe/Istanbul")).plusDays(20);
        MvcResult result = mockMvc.perform(as(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itemType":"FLIGHT","externalOfferId":"OFFER-1","travelerCount":2,
                                 "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":1500.00,"currency":"TRY"}
                                """.formatted(start, start.plusDays(4)))))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private long startPayment(long bookingId) throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/v1/bookings/" + bookingId + "/payments")))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.paymentId")).longValue();
    }

    private Payment payment(long paymentId) {
        return paymentRepository.findById(paymentId).orElseThrow();
    }

    private void assertBookingStatus(long bookingId, String expected) throws Exception {
        mockMvc.perform(as(get("/api/v1/bookings/" + bookingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(expected));
    }

    private static String body(String checkoutToken, String status) {
        return """
                {"iyziEventTime":1766000000000,"iyziEventType":"CHECKOUT_FORM_AUTH","paymentId":"98765",
                 "token":"%s","paymentConversationId":"PRN-2HT6","status":"%s","iyziReferenceCode":"ref-1"}
                """.formatted(checkoutToken, status);
    }

    private static String sign(String checkoutToken, String status) {
        return IyzicoSignature.webhookSignature(SECRET, "CHECKOUT_FORM_AUTH", "98765", checkoutToken,
                "PRN-2HT6", status);
    }

    private MockHttpServletRequestBuilder webhook(String json, String signature) {
        MockHttpServletRequestBuilder request = post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content(json);
        return signature == null ? request : request.header("X-IYZ-SIGNATURE-V3", signature);
    }

    @Test
    @DisplayName("a signed webhook settles the payment and confirms the booking, with no JWT and no browser callback")
    void signedWebhook_confirmsTheBooking() throws Exception {
        long bookingId = createBooking();
        long paymentId = startPayment(bookingId);
        String checkoutToken = payment(paymentId).getToken();

        mockMvc.perform(webhook(body(checkoutToken, "SUCCESS"), sign(checkoutToken, "SUCCESS")))
                .andExpect(status().isOk());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertBookingStatus(bookingId, "CONFIRMED");
    }

    @Test
    @DisplayName("the same webhook twice, and the browser callback after it, change nothing more")
    void webhookRepeatedAndThenCallback_isHarmless() throws Exception {
        long bookingId = createBooking();
        long paymentId = startPayment(bookingId);
        String checkoutToken = payment(paymentId).getToken();
        String json = body(checkoutToken, "SUCCESS");
        String signature = sign(checkoutToken, "SUCCESS");

        mockMvc.perform(webhook(json, signature)).andExpect(status().isOk());
        mockMvc.perform(webhook(json, signature)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/payments/iyzico/callback").param("token", checkoutToken))
                .andExpect(status().isSeeOther())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("status=success")));

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(paymentRepository.findByBookingId(bookingId)).hasSize(1);
        assertBookingStatus(bookingId, "CONFIRMED");
    }

    @Test
    @DisplayName("a webhook with a wrong signature is refused with 401 and changes nothing")
    void wrongSignature_isRefused() throws Exception {
        long bookingId = createBooking();
        long paymentId = startPayment(bookingId);
        String checkoutToken = payment(paymentId).getToken();

        mockMvc.perform(webhook(body(checkoutToken, "SUCCESS"), "0".repeat(64)))
                .andExpect(status().isUnauthorized());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertBookingStatus(bookingId, "PENDING_PAYMENT");
    }

    @Test
    @DisplayName("a webhook without the signature header is refused with 401")
    void missingSignature_isRefused() throws Exception {
        long paymentId = startPayment(createBooking());
        String checkoutToken = payment(paymentId).getToken();

        mockMvc.perform(webhook(body(checkoutToken, "SUCCESS"), null)).andExpect(status().isUnauthorized());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @DisplayName("a body changed after it was signed is refused")
    void tamperedBody_isRefused() throws Exception {
        long paymentId = startPayment(createBooking());
        String checkoutToken = payment(paymentId).getToken();
        String signedForFailure = sign(checkoutToken, "FAILURE");

        mockMvc.perform(webhook(body(checkoutToken, "SUCCESS"), signedForFailure)).andExpect(status().isUnauthorized());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @DisplayName("a correctly signed webhook for a checkout we do not know answers 200 and touches nothing")
    void unknownToken_answers200() throws Exception {
        mockMvc.perform(webhook(body("not-ours", "SUCCESS"), sign("not-ours", "SUCCESS")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("a webhook without a token is a 400")
    void missingToken_isBadRequest() throws Exception {
        mockMvc.perform(webhook("{\"iyziEventType\":\"CHECKOUT_FORM_AUTH\",\"status\":\"SUCCESS\"}", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a signed webhook for a booking that was cancelled meanwhile refunds the payment")
    void webhookForCancelledBooking_refunds() throws Exception {
        long bookingId = createBooking();
        long paymentId = startPayment(bookingId);
        mockMvc.perform(as(post("/api/v1/bookings/" + bookingId + "/cancel"))).andExpect(status().isOk());
        String checkoutToken = payment(paymentId).getToken();

        mockMvc.perform(webhook(body(checkoutToken, "SUCCESS"), sign(checkoutToken, "SUCCESS")))
                .andExpect(status().isOk());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertBookingStatus(bookingId, "CANCELLED");
    }
}

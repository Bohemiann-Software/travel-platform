package com.travelplatform;

import com.travelplatform.service.pricing.BookingPriceResolver;
import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.Payment;
import com.travelplatform.entity.PaymentStatus;
import com.travelplatform.entity.RoleType;
import com.travelplatform.entity.User;
import com.travelplatform.entity.Booking;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.PaymentRepository;
import com.travelplatform.repository.RoleRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.service.email.BookingEmailData;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.BookingAvailabilityChecker;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cancelling a paid booking through the real app (security, controllers, services, H2) with the mock gateway:
 * the money goes back when the cancellation rules allow it, and the booking stays untouched when they do not.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RefundApiIntegrationTest {

    // the offers here are made up, so no provider could price them
    @MockBean
    private BookingPriceResolver bookingPriceResolver;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JwtUtils jwtUtils;
    @MockBean
    private EmailService emailService;

    /** The tests book a made-up offer id; the provider re-check before payment is not what they are about. */
    @MockBean
    private BookingAvailabilityChecker availabilityChecker;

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

    private String adminToken() {
        String email = UUID.randomUUID() + "@example.com";
        User staff = User.builder().email(email).passwordHash("!").firstName("Staff").lastName("Admin").build();
        staff.getRoles().add(roleRepository.findByName(RoleType.ROLE_ADMIN).orElseThrow());
        userRepository.saveAndFlush(staff);
        return jwtUtils.generateToken(email, List.of("ROLE_ADMIN"));
    }

    private static MockHttpServletRequestBuilder as(String userToken, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken);
    }

    private long createBooking(String body) throws Exception {
        MvcResult result = mockMvc.perform(as(token, post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private long createFlight(int startsInDays) throws Exception {
        LocalDate start = LocalDate.now(ZoneId.of("Europe/Istanbul")).plusDays(startsInDays);
        return createBooking("""
                {"itemType":"FLIGHT","externalOfferId":"OFFER-1","travelerCount":2,
                 "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":1500.00,"currency":"TRY"}
                """.formatted(start, start.plusDays(4)));
    }

    private long createHotel(String snapshotJson) throws Exception {
        LocalDate start = LocalDate.now(ZoneId.of("Europe/Istanbul")).plusDays(30);
        return createBooking("""
                {"itemType":"HOTEL","externalOfferId":"OFFER-H1","travelerCount":2,
                 "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":900.00,"currency":"TRY",
                 "snapshotDetails":%s}
                """.formatted(start, start.plusDays(3), snapshotJson));
    }

    /** Pays the booking through the mock gateway and returns the payment id. */
    private long pay(long bookingId) throws Exception {
        MvcResult started = mockMvc.perform(as(token, post("/api/v1/bookings/" + bookingId + "/payments")))
                .andExpect(status().isCreated())
                .andReturn();
        long paymentId = ((Number) JsonPath.read(started.getResponse().getContentAsString(), "$.data.paymentId"))
                .longValue();
        String checkoutToken = paymentRepository.findById(paymentId).orElseThrow().getToken();
        mockMvc.perform(post("/api/v1/payments/iyzico/callback").param("token", checkoutToken))
                .andExpect(status().isSeeOther());
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        return paymentId;
    }

    private Payment payment(long paymentId) {
        return paymentRepository.findById(paymentId).orElseThrow();
    }

    private void cancel(String userToken, long bookingId, int expectedStatus) throws Exception {
        mockMvc.perform(as(userToken, post("/api/v1/bookings/" + bookingId + "/cancel")))
                .andExpect(status().is(expectedStatus));
    }

    private void assertBookingStatus(long bookingId, String expected) throws Exception {
        mockMvc.perform(as(token, get("/api/v1/bookings/" + bookingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(expected));
    }

    private void asAdmin(long bookingId, String action, int expectedStatus) throws Exception {
        mockMvc.perform(as(adminToken(), post("/api/v1/admin/bookings/" + bookingId + "/" + action)))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    @DisplayName("an admin cancels a paid booking the traveler no longer can, and the whole price goes back")
    void adminCancel_refundsInFull() throws Exception {
        long bookingId = createHotel("{\"refundable\":false}");
        long paymentId = pay(bookingId);
        cancel(token, bookingId, 409);

        asAdmin(bookingId, "cancel", 204);

        assertBookingStatus(bookingId, "CANCELLED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment(paymentId).getRefundAmount()).isEqualByComparingTo("900.00");
        asAdmin(bookingId, "cancel", 409);
    }

    @Test
    @DisplayName("an admin cancels an unpaid booking, and there is nothing to refund")
    void adminCancel_unpaid() throws Exception {
        long bookingId = createFlight(10);

        asAdmin(bookingId, "cancel", 204);

        assertBookingStatus(bookingId, "CANCELLED");
        assertThat(paymentRepository.findByBookingId(bookingId)).isEmpty();
    }

    @Test
    @DisplayName("an admin can complete a confirmed booking only")
    void adminComplete_onlyConfirmed() throws Exception {
        long bookingId = createFlight(10);
        asAdmin(bookingId, "complete", 409);
        assertBookingStatus(bookingId, "PENDING_PAYMENT");
        pay(bookingId);

        asAdmin(bookingId, "complete", 204);

        assertBookingStatus(bookingId, "COMPLETED");
        asAdmin(bookingId, "cancel", 409);
    }

    @Test
    @DisplayName("cancelling a paid booking cancels it and refunds the payment in full")
    void cancelPaidBooking_refundsThePayment() throws Exception {
        long bookingId = createFlight(10);
        long paymentId = pay(bookingId);

        mockMvc.perform(as(token, post("/api/v1/bookings/" + bookingId + "/cancel")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledAt").isNotEmpty());

        Payment refunded = payment(paymentId);
        assertThat(refunded.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refunded.getGatewayRefundId()).isNotBlank();
        assertThat(refunded.getRefundedAt()).isNotNull();
        mockMvc.perform(as(token, get("/api/v1/payments/" + paymentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"));
    }

    @Test
    @DisplayName("cancelling the same paid booking twice refunds once: the second call is a 409")
    void cancelTwice_refundsOnce() throws Exception {
        long bookingId = createFlight(10);
        long paymentId = pay(bookingId);
        cancel(token, bookingId, 200);
        String refundId = payment(paymentId).getGatewayRefundId();

        cancel(token, bookingId, 409);

        assertThat(payment(paymentId).getGatewayRefundId()).isEqualTo(refundId);
        assertBookingStatus(bookingId, "CANCELLED");
    }

    @Test
    @DisplayName("a booking that starts today cannot be cancelled once paid: 409, nothing changes")
    void cancelPaidBooking_startingToday_isRefused() throws Exception {
        long bookingId = createFlight(0);
        long paymentId = pay(bookingId);

        cancel(token, bookingId, 409);

        assertBookingStatus(bookingId, "CONFIRMED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("a non-refundable hotel room cannot be cancelled once paid")
    void cancelPaidBooking_nonRefundableRoom_isRefused() throws Exception {
        long bookingId = createHotel("{\"refundable\":false,\"freeCancellationUntil\":null}");
        long paymentId = pay(bookingId);

        cancel(token, bookingId, 409);

        assertBookingStatus(bookingId, "CONFIRMED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("a refundable hotel room is refunded before its free cancellation deadline and refused after it")
    void cancelPaidBooking_hotelDeadline() throws Exception {
        long inTime = createHotel("{\"refundable\":true,\"freeCancellationUntil\":\""
                + Instant.now().plusSeconds(5 * 24 * 3600) + "\"}");
        long inTimePayment = pay(inTime);
        long tooLate = createHotel("{\"refundable\":true,\"freeCancellationUntil\":\""
                + Instant.now().minusSeconds(3600) + "\"}");
        long tooLatePayment = pay(tooLate);

        cancel(token, inTime, 200);
        cancel(token, tooLate, 409);

        assertThat(payment(inTimePayment).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment(tooLatePayment).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertBookingStatus(tooLate, "CONFIRMED");
    }

    @Test
    @DisplayName("another user cannot cancel a paid booking: 404, the payment is untouched")
    void cancelPaidBooking_byStranger_returns404() throws Exception {
        long bookingId = createFlight(10);
        long paymentId = pay(bookingId);

        cancel(tokenForNewUser(), bookingId, 404);

        assertBookingStatus(bookingId, "CONFIRMED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("an unpaid booking is still cancelled as before, with no payment to refund")
    void cancelUnpaidBooking_stillWorks() throws Exception {
        long bookingId = createFlight(10);

        cancel(token, bookingId, 200);

        assertBookingStatus(bookingId, "CANCELLED");
    }

    @Test
    @DisplayName("admin retry gives a REFUND_FAILED payment its money back: 202 and REFUNDED")
    void adminRetry_refundsAFailedRefund() throws Exception {
        long paymentId = pay(createFlight(10));
        Payment failed = payment(paymentId);
        failed.setStatus(PaymentStatus.REFUND_FAILED);
        paymentRepository.saveAndFlush(failed);

        mockMvc.perform(as(adminToken(), post("/api/v1/admin/refunds/" + paymentId + "/retry")))
                .andExpect(status().isAccepted());

        Payment retried = payment(paymentId);
        assertThat(retried.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(retried.getGatewayRefundId()).isNotBlank();
    }

    @Test
    @DisplayName("admin retry of a payment that did not fail is a 409, of an unknown one a 404, of a traveler a 403")
    void adminRetry_rejectsTheWrongCases() throws Exception {
        long paymentId = pay(createFlight(10));
        String admin = adminToken();

        mockMvc.perform(as(admin, post("/api/v1/admin/refunds/" + paymentId + "/retry")))
                .andExpect(status().isConflict());
        mockMvc.perform(as(admin, post("/api/v1/admin/refunds/999999999/retry")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(token, post("/api/v1/admin/refunds/" + paymentId + "/retry")))
                .andExpect(status().isForbidden());

        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    /** What the server stores from the provider when a flight is booked; set here the same way. */
    private void setFareRules(long bookingId, Boolean refundAllowed, BigDecimal penalty) {
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        Map<String, Object> conditions = new HashMap<>();
        conditions.put("refundAllowed", refundAllowed);
        conditions.put("refundPenalty", penalty);
        booking.setFareConditions(conditions);
        bookingRepository.saveAndFlush(booking);
    }

    @Test
    @DisplayName("a flight fare that does not allow refunds cannot be cancelled once paid")
    void cancelPaidFlight_refundNotAllowed_isRefused() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, false, null);
        long paymentId = pay(bookingId);

        cancel(token, bookingId, 409);

        assertBookingStatus(bookingId, "CONFIRMED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("a flight fare penalty is kept: the traveler gets the payment minus the penalty")
    void cancelPaidFlight_withPenalty_refundsTheRest() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("200.00"));
        long paymentId = pay(bookingId);

        cancel(token, bookingId, 200);

        Payment refunded = payment(paymentId);
        assertThat(refunded.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refunded.getRefundAmount()).isEqualByComparingTo("1300.00");
        assertBookingStatus(bookingId, "CANCELLED");
    }

    @Test
    @DisplayName("a penalty as large as the payment: the booking is cancelled, nothing is refunded")
    void cancelPaidFlight_penaltyEatsEverything_cancelsWithoutRefund() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("1500.00"));
        long paymentId = pay(bookingId);

        cancel(token, bookingId, 200);

        assertBookingStatus(bookingId, "CANCELLED");
        Payment untouched = payment(paymentId);
        assertThat(untouched.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(untouched.getRefundAmount()).isNull();
    }

    // ---- what the cancel dialog asks before the traveler confirms: GET /bookings/{id}/cancellation-preview ----

    private org.springframework.test.web.servlet.ResultActions preview(String userToken, long bookingId)
            throws Exception {
        return mockMvc.perform(as(userToken, get("/api/v1/bookings/" + bookingId + "/cancellation-preview")));
    }

    @Test
    @DisplayName("preview of a paid, refundable booking: cancellable, the whole payment comes back")
    void preview_paidBooking_showsTheFullRefund() throws Exception {
        long bookingId = createFlight(10);
        long paymentId = pay(bookingId);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(true))
                .andExpect(jsonPath("$.data.paid").value(true))
                .andExpect(jsonPath("$.data.refundAmount").value(1500.00))
                .andExpect(jsonPath("$.data.currency").value("TRY"));

        // looking changes nothing
        assertBookingStatus(bookingId, "CONFIRMED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("preview of a flight with a penalty shows the amount after the penalty")
    void preview_flightWithPenalty_showsTheReducedRefund() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("200.00"));
        pay(bookingId);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(true))
                .andExpect(jsonPath("$.data.refundAmount").value(1300.00));
    }

    @Test
    @DisplayName("preview when the penalty eats the payment: cancellable, refund 0")
    void preview_penaltyEatsEverything_showsNoRefund() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("1500.00"));
        pay(bookingId);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(true))
                .andExpect(jsonPath("$.data.refundAmount").value(0));
    }

    @Test
    @DisplayName("preview of a booking that cannot be cancelled says so, with no refund")
    void preview_nonRefundableRoom_isNotCancellable() throws Exception {
        long bookingId = createHotel("{\"refundable\":false,\"freeCancellationUntil\":null}");
        pay(bookingId);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(false))
                .andExpect(jsonPath("$.data.paid").value(true))
                .andExpect(jsonPath("$.data.refundAmount").value(0));
    }

    @Test
    @DisplayName("preview of an unpaid booking: cancellable, nothing paid, nothing to refund")
    void preview_unpaidBooking_isCancellableWithoutRefund() throws Exception {
        long bookingId = createFlight(10);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(true))
                .andExpect(jsonPath("$.data.paid").value(false))
                .andExpect(jsonPath("$.data.refundAmount").value(0));
    }

    @Test
    @DisplayName("preview of a booking that is already cancelled: not cancellable")
    void preview_cancelledBooking_isNotCancellable() throws Exception {
        long bookingId = createFlight(10);
        cancel(token, bookingId, 200);

        preview(token, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancellable").value(false));
    }

    @Test
    @DisplayName("preview of someone else's booking is a 404, and without a token a 401")
    void preview_strangerOrAnonymous_isRefused() throws Exception {
        long bookingId = createFlight(10);

        preview(tokenForNewUser(), bookingId).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/cancellation-preview"))
                .andExpect(status().isUnauthorized());
    }

    // ---- the CANCELLATION email (FR-53) ----

    private BookingEmailData cancellationEmail(boolean expectedRefundRequested) {
        ArgumentCaptor<BookingEmailData> data = ArgumentCaptor.forClass(BookingEmailData.class);
        verify(emailService).sendCancellation(data.capture(), eq(expectedRefundRequested));
        return data.getValue();
    }

    @Test
    @DisplayName("cancelling a paid booking sends the cancellation email saying a refund was requested")
    void cancelPaid_sendsCancellationEmailWithRefund() throws Exception {
        long bookingId = createFlight(10);
        pay(bookingId);
        cancel(token, bookingId, 200);

        BookingEmailData email = cancellationEmail(true);
        assertThat(email.bookingId()).isEqualTo(bookingId);
        assertThat(email.firstName()).isEqualTo("Test");
        assertThat(email.totalAmount()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("with a penalty the email names the amount that comes back, not the price paid")
    void cancelPaid_withPenalty_emailNamesTheRefundAmount() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("200.00"));
        pay(bookingId);
        cancel(token, bookingId, 200);

        assertThat(cancellationEmail(true).totalAmount()).isEqualByComparingTo("1300.00");
    }

    @Test
    @DisplayName("cancelling an unpaid booking sends the cancellation email without a refund")
    void cancelUnpaid_sendsCancellationEmailWithoutRefund() throws Exception {
        long bookingId = createFlight(10);
        cancel(token, bookingId, 200);

        cancellationEmail(false);
    }

    @Test
    @DisplayName("a penalty as large as the payment: the email says no refund")
    void cancelPaid_penaltyEatsEverything_emailWithoutRefund() throws Exception {
        long bookingId = createFlight(30);
        setFareRules(bookingId, true, new BigDecimal("1500.00"));
        pay(bookingId);
        cancel(token, bookingId, 200);

        cancellationEmail(false);
    }

    @Test
    @DisplayName("a refused cancellation sends no email")
    void cancelRefused_sendsNoEmail() throws Exception {
        long bookingId = createFlight(0);
        pay(bookingId);
        cancel(token, bookingId, 409);

        verify(emailService, never()).sendCancellation(any(), anyBoolean());
    }

    @Test
    @DisplayName("a mail failure does not undo the cancellation or the refund")
    void emailFailure_doesNotUndoTheCancellation() throws Exception {
        long bookingId = createFlight(10);
        long paymentId = pay(bookingId);
        doThrow(new RuntimeException("mail server down")).when(emailService).sendCancellation(any(), anyBoolean());

        cancel(token, bookingId, 200);

        assertBookingStatus(bookingId, "CANCELLED");
        assertThat(payment(paymentId).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }
}

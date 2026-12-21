package com.travelplatform.service.gateway;

import java.util.List;
import com.travelplatform.service.gateway.model.BasketItem;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.PaymentProperties;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import com.travelplatform.service.gateway.model.RefundRequest;
import com.travelplatform.service.gateway.model.RefundResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Talks to a stubbed HTTP server, never to iyzico. The keys below are made up. */
class IyzicoPaymentGatewayTest {

    private static final String BASE_URL = "https://sandbox-api.iyzipay.com";
    private static final String API_KEY = "sandbox-test-key";
    private static final String SECRET_KEY = "sandbox-test-secret";
    private static final String INITIALIZE_PATH = "/payment/iyzipos/checkoutform/initialize/auth/ecom";
    private static final String RETRIEVE_PATH = "/payment/iyzipos/checkoutform/auth/ecom/detail";
    private static final String REFUND_PATH = "/payment/refund";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<String> sentBody = new AtomicReference<>();

    private MockRestServiceServer server;
    private IyzicoPaymentGateway gateway;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        properties.getIyzico().setApiKey(API_KEY);
        properties.getIyzico().setSecretKey(SECRET_KEY);
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new IyzicoPaymentGateway(builder.build(), properties, objectMapper);
    }

    private CheckoutRequest request() {
        BuyerInfo buyer = new BuyerInfo("7", "Ada", "Lovelace", "74300864791", "ada@example.com",
                "+905350000000", "Demo address 1", "Istanbul", "Turkey");
        return new CheckoutRequest("PRN-ABC234", "TRY",
                "https://example.test/api/v1/payments/iyzico/callback", "BOOKING-1",
                List.of(new BasketItem("BOOKING-1", "Booking PRN-ABC234", new BigDecimal("1500.00"))), buyer);
    }

    /** Checks the iyzico headers against the exact bytes that were sent, and keeps the body. */
    private RequestMatcher signedFor(String path) {
        return outgoing -> {
            String body = ((MockClientHttpRequest) outgoing).getBodyAsString();
            sentBody.set(body);
            String randomKey = outgoing.getHeaders().getFirst("x-iyzi-rnd");
            assertThat(randomKey).isNotBlank();
            assertThat(outgoing.getHeaders().getFirst("Authorization"))
                    .isEqualTo(IyzicoSignature.authorizationHeader(API_KEY, SECRET_KEY, randomKey, path, body));
            assertThat(outgoing.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        };
    }

    private void respond(String path, String json) {
        server.expect(requestTo(BASE_URL + path))
                .andExpect(method(HttpMethod.POST))
                .andExpect(signedFor(path))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private String initializeResponse(String signature) {
        return """
                {"status":"success","conversationId":"PRN-ABC234","token":"tok-1",
                 "paymentPageUrl":"https://sandbox-cpp.iyzipay.com?token=tok-1","signature":"%s"}
                """.formatted(signature);
    }

    private String validInitializeSignature() {
        return IyzicoSignature.initializeResponseSignature(SECRET_KEY, "PRN-ABC234", "tok-1");
    }

    private String retrieveResponse(String paymentStatus, int fraudStatus, String signature) {
        return """
                {"status":"success","paymentStatus":"%s","paymentId":"12345","currency":"TRY",
                 "basketId":"BOOKING-1","conversationId":"PRN-ABC234","paidPrice":10.50,"price":10.50,
                 "fraudStatus":%d,"token":"tok-1",
                 "itemTransactions":[{"itemId":"BOOKING-1","paymentTransactionId":"777"}],"signature":"%s"}
                """.formatted(paymentStatus, fraudStatus, signature);
    }

    private String validRetrieveSignature(String paymentStatus) {
        return IyzicoSignature.retrieveResponseSignature(SECRET_KEY, paymentStatus, "12345", "TRY",
                "BOOKING-1", "PRN-ABC234", "10.5", "10.5", "tok-1");
    }

    @Test
    @DisplayName("the gateway is called IYZICO")
    void name_isIyzico() {
        assertThat(gateway.name()).isEqualTo("IYZICO");
    }

    @Test
    @DisplayName("initialize sends a signed request and returns the token and the payment page")
    void initialize_returnsTheSession() throws Exception {
        respond(INITIALIZE_PATH, initializeResponse(validInitializeSignature()));

        CheckoutSession session = gateway.initialize(request());

        assertThat(session.token()).isEqualTo("tok-1");
        assertThat(session.paymentPageUrl()).isEqualTo("https://sandbox-cpp.iyzipay.com?token=tok-1");
        server.verify();

        JsonNode body = objectMapper.readTree(sentBody.get());
        assertThat(body.path("locale").asText()).isEqualTo("tr");
        assertThat(body.path("conversationId").asText()).isEqualTo("PRN-ABC234");
        assertThat(body.path("basketId").asText()).isEqualTo("BOOKING-1");
        assertThat(new BigDecimal(body.path("price").asText())).isEqualByComparingTo("1500");
        assertThat(new BigDecimal(body.path("paidPrice").asText())).isEqualByComparingTo("1500");
        assertThat(body.path("currency").asText()).isEqualTo("TRY");
        assertThat(body.path("callbackUrl").asText())
                .isEqualTo("https://example.test/api/v1/payments/iyzico/callback");
        assertThat(body.path("buyer").path("identityNumber").asText()).isEqualTo("74300864791");
        assertThat(body.path("buyer").path("gsmNumber").asText()).isEqualTo("+905350000000");
        assertThat(body.path("buyer").path("registrationAddress").asText()).isEqualTo("Demo address 1");
        for (String address : new String[]{"shippingAddress", "billingAddress"}) {
            assertThat(body.path(address).path("contactName").asText()).isEqualTo("Ada Lovelace");
            assertThat(body.path(address).path("address").asText()).isEqualTo("Demo address 1");
            assertThat(body.path(address).path("city").asText()).isEqualTo("Istanbul");
            assertThat(body.path(address).path("country").asText()).isEqualTo("Turkey");
        }
        assertThat(body.path("basketItems")).hasSize(1);
        JsonNode item = body.path("basketItems").get(0);
        assertThat(item.path("id").asText()).isEqualTo("BOOKING-1");
        assertThat(item.path("name").asText()).isEqualTo("Booking PRN-ABC234");
        assertThat(item.path("category1").asText()).isNotBlank();
        assertThat(item.path("itemType").asText()).isEqualTo("VIRTUAL");
        assertThat(new BigDecimal(item.path("price").asText())).isEqualByComparingTo("1500");
    }

    @Test
    @DisplayName("Turkish characters are sent as UTF-8, the same bytes that were signed")
    void initialize_turkishCharacters_areSignedAsSent() throws Exception {
        BuyerInfo buyer = new BuyerInfo("7", "Anıl", "Şahinoğlu", "74300864791", "anil@example.com",
                "+905350000000", "Çiçek Sokağı 1", "İstanbul", "Türkiye");
        respond(INITIALIZE_PATH, initializeResponse(validInitializeSignature()));

        gateway.initialize(new CheckoutRequest("PRN-ABC234", "TRY",
                "https://example.test/callback", "BOOKING-1",
                List.of(new BasketItem("BOOKING-1", "Booking PRN-ABC234", new BigDecimal("1500.00"))), buyer));

        server.verify();
        assertThat(objectMapper.readTree(sentBody.get()).path("buyer").path("name").asText()).isEqualTo("Anıl");
    }

    @Test
    @DisplayName("initialize throws when iyzico answers with a failure")
    void initialize_failureResponse_throws() {
        respond(INITIALIZE_PATH, """
                {"status":"failure","errorCode":"1001","errorMessage":"api key not found"}
                """);

        assertThatThrownBy(() -> gateway.initialize(request())).isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("initialize throws when the response signature is wrong")
    void initialize_wrongSignature_throws() {
        respond(INITIALIZE_PATH, initializeResponse("deadbeef"));

        assertThatThrownBy(() -> gateway.initialize(request())).isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("initialize throws on an HTTP error")
    void initialize_serverError_throws() {
        server.expect(requestTo(BASE_URL + INITIALIZE_PATH)).andRespond(withServerError());

        assertThatThrownBy(() -> gateway.initialize(request())).isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("retrieve of a successful payment returns its verified details")
    void retrieve_success() throws Exception {
        respond(RETRIEVE_PATH, retrieveResponse("SUCCESS", 1, validRetrieveSignature("SUCCESS")));

        CheckoutResult result = gateway.retrieve("tok-1", "PRN-ABC234");

        assertThat(result.success()).isTrue();
        assertThat(result.paymentId()).isEqualTo("12345");
        assertThat(result.conversationId()).isEqualTo("PRN-ABC234");
        assertThat(result.paidPrice()).isEqualByComparingTo("10.50");
        assertThat(result.currency()).isEqualTo("TRY");
        assertThat(result.fraudStatus()).isEqualTo(1);
        assertThat(result.transactionIdsByItem()).containsEntry("BOOKING-1", "777");
        server.verify();

        JsonNode body = objectMapper.readTree(sentBody.get());
        assertThat(body.path("locale").asText()).isEqualTo("tr");
        assertThat(body.path("conversationId").asText()).isEqualTo("PRN-ABC234");
        assertThat(body.path("token").asText()).isEqualTo("tok-1");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("retrieve passes the fraud status through, the service decides what it means")
    void retrieve_fraudStatus(int fraudStatus) {
        respond(RETRIEVE_PATH, retrieveResponse("SUCCESS", fraudStatus, validRetrieveSignature("SUCCESS")));

        assertThat(gateway.retrieve("tok-1", "PRN-ABC234").fraudStatus()).isEqualTo(fraudStatus);
    }

    @Test
    @DisplayName("retrieve throws when a successful payment has a wrong signature")
    void retrieve_wrongSignature_throws() {
        respond(RETRIEVE_PATH, retrieveResponse("SUCCESS", 1, "deadbeef"));

        assertThatThrownBy(() -> gateway.retrieve("tok-1", "PRN-ABC234"))
                .isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("retrieve of a declined card is an unsuccessful result, not an exception")
    void retrieve_declinedCard() {
        respond(RETRIEVE_PATH, """
                {"status":"failure","paymentStatus":"FAILURE","conversationId":"PRN-ABC234",
                 "errorCode":"10051","errorMessage":"Insufficient funds"}
                """);

        CheckoutResult result = gateway.retrieve("tok-1", "PRN-ABC234");

        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo("10051");
        assertThat(result.errorMessage()).isEqualTo("Insufficient funds");
    }

    @Test
    @DisplayName("retrieve throws when iyzico fails without saying anything about the payment")
    void retrieve_errorWithoutPaymentStatus_throws() {
        // for example a bad key or an expired token: we do not know the outcome, so it must not become FAILED
        respond(RETRIEVE_PATH, """
                {"status":"failure","errorCode":"1001","errorMessage":"api key not found"}
                """);

        assertThatThrownBy(() -> gateway.retrieve("tok-1", "PRN-ABC234"))
                .isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("retrieve throws on an HTTP error")
    void retrieve_serverError_throws() {
        server.expect(requestTo(BASE_URL + RETRIEVE_PATH)).andRespond(withServerError());

        assertThatThrownBy(() -> gateway.retrieve("tok-1", "PRN-ABC234"))
                .isInstanceOf(PaymentGatewayException.class);
    }

    private RefundRequest refundRequest() {
        return new RefundRequest("PRN-ABC234", "777", new BigDecimal("1500.00"), "TRY");
    }

    @Test
    @DisplayName("refund sends a signed request for the paid item and returns the refund id")
    void refund_success_returnsTheRefundId() throws Exception {
        respond(REFUND_PATH, """
                {"status":"success","conversationId":"PRN-ABC234","paymentId":"12345","paymentTransactionId":"777",
                 "price":1500.0,"currency":"TRY","hostReference":"host-ref-1"}
                """);

        RefundResult result = gateway.refund(refundRequest());

        assertThat(result.success()).isTrue();
        assertThat(result.refundId()).isEqualTo("host-ref-1");
        server.verify();
        JsonNode body = objectMapper.readTree(sentBody.get());
        assertThat(body.path("locale").asText()).isEqualTo("tr");
        assertThat(body.path("conversationId").asText()).isEqualTo("PRN-ABC234");
        assertThat(body.path("paymentTransactionId").asText()).isEqualTo("777");
        assertThat(new BigDecimal(body.path("price").asText())).isEqualByComparingTo("1500");
        assertThat(body.path("currency").asText()).isEqualTo("TRY");
        assertThat(body.path("ip").asText()).isNotBlank();
    }

    @Test
    @DisplayName("refund without a host reference uses the transaction id as the refund id")
    void refund_withoutHostReference_usesTransactionId() {
        respond(REFUND_PATH, """
                {"status":"success","conversationId":"PRN-ABC234","paymentTransactionId":"777","price":1500.0}
                """);

        assertThat(gateway.refund(refundRequest()).refundId()).isEqualTo("777");
    }

    @Test
    @DisplayName("a refund that iyzico refuses is a result with the error, not an exception")
    void refund_refused_returnsFailureWithError() {
        respond(REFUND_PATH, """
                {"status":"failure","errorCode":"5001","errorMessage":"refund amount is too high"}
                """);

        RefundResult result = gateway.refund(refundRequest());

        assertThat(result.success()).isFalse();
        assertThat(result.refundId()).isNull();
        assertThat(result.errorCode()).isEqualTo("5001");
        assertThat(result.errorMessage()).isEqualTo("refund amount is too high");
    }

    @Test
    @DisplayName("a success answer about another booking or item is not trusted: it throws")
    void refund_answerAboutSomethingElse_throws() {
        respond(REFUND_PATH, """
                {"status":"success","conversationId":"PRN-OTHER1","paymentTransactionId":"777","price":1500.0}
                """);

        assertThatThrownBy(() -> gateway.refund(refundRequest())).isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("refund throws when iyzico cannot be reached")
    void refund_serverError_throws() {
        server.expect(requestTo(BASE_URL + REFUND_PATH)).andRespond(withServerError());

        assertThatThrownBy(() -> gateway.refund(refundRequest())).isInstanceOf(PaymentGatewayException.class);
    }
}

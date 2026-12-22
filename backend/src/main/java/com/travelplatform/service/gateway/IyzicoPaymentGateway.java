package com.travelplatform.service.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.PaymentProperties;
import com.travelplatform.service.gateway.model.BuyerInfo;
import com.travelplatform.service.gateway.model.CheckoutRequest;
import com.travelplatform.service.gateway.model.CheckoutResult;
import com.travelplatform.service.gateway.model.CheckoutSession;
import com.travelplatform.service.gateway.model.RefundRequest;
import com.travelplatform.service.gateway.model.RefundResult;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * iyzico Checkout Form over plain HTTP. Requests are signed with {@link IyzicoSignature}, and a response is
 * only trusted as successful when its own signature matches. Card data never passes through here.
 */
public class IyzicoPaymentGateway implements PaymentGateway {

    private static final String INITIALIZE_PATH = "/payment/iyzipos/checkoutform/initialize/auth/ecom";
    private static final String RETRIEVE_PATH = "/payment/iyzipos/checkoutform/auth/ecom/detail";
    private static final String REFUND_PATH = "/payment/refund";
    private static final String LOCALE = "tr";
    /** iyzico asks for the caller's IP on a refund. Ours is a server, so a fixed documentation address is sent. */
    private static final String REFUND_IP = "85.34.78.112";

    private final RestClient restClient;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;

    public IyzicoPaymentGateway(RestClient restClient, PaymentProperties properties, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "IYZICO";
    }

    @Override
    public CheckoutSession initialize(CheckoutRequest request) {
        JsonNode response = post(INITIALIZE_PATH, initializeBody(request));

        if (!"success".equalsIgnoreCase(text(response, "status"))) {
            throw new PaymentGatewayException("iyzico initialize failed: " + describeError(response));
        }
        String token = text(response, "token");
        String paymentPageUrl = text(response, "paymentPageUrl");
        if (token == null || paymentPageUrl == null) {
            throw new PaymentGatewayException("iyzico initialize answered without a token or payment page");
        }
        String expected = IyzicoSignature.initializeResponseSignature(
                properties.getIyzico().getSecretKey(), request.conversationId(), token);
        if (!IyzicoSignature.matches(expected, text(response, "signature"))) {
            throw new PaymentGatewayException("iyzico initialize response signature does not match");
        }
        return new CheckoutSession(token, paymentPageUrl);
    }

    @Override
    public CheckoutResult retrieve(String token, String conversationId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("locale", LOCALE);
        body.put("conversationId", conversationId);
        body.put("token", token);
        JsonNode response = post(RETRIEVE_PATH, body);

        String paymentStatus = text(response, "paymentStatus");
        if (paymentStatus == null) {
            // A bad key, an unknown or expired token...: we do not know how the payment went.
            throw new PaymentGatewayException("iyzico retrieve failed: " + describeError(response));
        }
        boolean success = "SUCCESS".equalsIgnoreCase(paymentStatus);
        if (success) {
            // Money moved only if the answer is really from iyzico.
            verifySuccessfulResult(response, token);
        }
        JsonNode fraudStatus = response.path("fraudStatus");
        return new CheckoutResult(success,
                text(response, "paymentId"),
                text(response, "conversationId"),
                response.path("paidPrice").isNumber() ? response.path("paidPrice").decimalValue() : null,
                text(response, "currency"),
                fraudStatus.isNumber() ? fraudStatus.intValue() : null,
                transactionIds(response),
                text(response, "errorCode"),
                text(response, "errorMessage"));
    }

    private static Map<String, String> transactionIds(JsonNode response) {
        Map<String, String> ids = new LinkedHashMap<>();
        for (JsonNode item : response.path("itemTransactions")) {
            String itemId = text(item, "itemId");
            String transactionId = text(item, "paymentTransactionId");
            if (itemId != null && transactionId != null) {
                ids.put(itemId, transactionId);
            }
        }
        return ids;
    }

    private void verifySuccessfulResult(JsonNode response, String token) {
        if (!"success".equalsIgnoreCase(text(response, "status"))) {
            throw new PaymentGatewayException("iyzico reports a paid checkout with a failed status: "
                    + describeError(response));
        }
        String expected = IyzicoSignature.retrieveResponseSignature(
                properties.getIyzico().getSecretKey(),
                signed(response, "paymentStatus"), signed(response, "paymentId"), signed(response, "currency"),
                signed(response, "basketId"), signed(response, "conversationId"),
                signed(response, "paidPrice"), signed(response, "price"), token);
        if (!IyzicoSignature.matches(expected, text(response, "signature"))) {
            throw new PaymentGatewayException("iyzico retrieve response signature does not match");
        }
    }

    /** A field as it enters the signature text. Numbers are written without exponent notation. */
    private String signed(JsonNode response, String field) {
        JsonNode node = response.path(field);
        if (node.isNumber()) {
            return node.decimalValue().toPlainString();
        }
        return node.asText("");
    }

    private JsonNode post(String path, Map<String, Object> body) {
        try {
            // Sign and send the very same bytes: UTF-8, so that Turkish characters match the signature.
            String json = objectMapper.writeValueAsString(body);
            String randomKey = UUID.randomUUID().toString();
            String authorization = IyzicoSignature.authorizationHeader(properties.getIyzico().getApiKey(),
                    properties.getIyzico().getSecretKey(), randomKey, path, json);

            String answer = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", authorization)
                    .header("x-iyzi-rnd", randomKey)
                    .body(json.getBytes(StandardCharsets.UTF_8))
                    .retrieve()
                    .body(String.class);
            if (answer == null || answer.isBlank()) {
                throw new PaymentGatewayException("iyzico answered with an empty body");
            }
            return objectMapper.reader()
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                    .readTree(answer);
        } catch (RestClientException cause) {
            throw new PaymentGatewayException("iyzico could not be reached", cause);
        } catch (JsonProcessingException cause) {
            throw new PaymentGatewayException("iyzico answered with unreadable JSON", cause);
        }
    }

    private Map<String, Object> initializeBody(CheckoutRequest request) {
        BuyerInfo buyer = request.buyer();
        String price = request.price().toPlainString();

        Map<String, Object> buyerBody = new LinkedHashMap<>();
        buyerBody.put("id", buyer.id());
        buyerBody.put("name", buyer.name());
        buyerBody.put("surname", buyer.surname());
        buyerBody.put("identityNumber", buyer.identityNumber());
        buyerBody.put("email", buyer.email());
        buyerBody.put("gsmNumber", buyer.gsmNumber());
        buyerBody.put("registrationAddress", buyer.address());
        buyerBody.put("city", buyer.city());
        buyerBody.put("country", buyer.country());

        Map<String, Object> address = new LinkedHashMap<>();
        address.put("contactName", buyer.name() + " " + buyer.surname());
        address.put("address", buyer.address());
        address.put("city", buyer.city());
        address.put("country", buyer.country());

        List<Map<String, Object>> items = request.items().stream().map(line -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", line.id());
            item.put("name", line.name());
            item.put("category1", "Travel");
            item.put("itemType", "VIRTUAL");
            item.put("price", line.price().toPlainString());
            return item;
        }).toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("locale", LOCALE);
        body.put("conversationId", request.conversationId());
        body.put("price", price);
        body.put("paidPrice", price);
        body.put("currency", request.currency());
        body.put("basketId", request.basketId());
        body.put("callbackUrl", request.callbackUrl());
        body.put("buyer", buyerBody);
        body.put("shippingAddress", address);
        body.put("billingAddress", address);
        body.put("basketItems", items);
        return body;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            return null;
        }
        return value.asText();
    }

    private static String describeError(JsonNode response) {
        return text(response, "errorCode") + " " + text(response, "errorMessage");
    }

    @Override
    public RefundResult refund(RefundRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("locale", LOCALE);
        body.put("conversationId", request.conversationId());
        body.put("paymentTransactionId", request.paymentTransactionId());
        body.put("price", request.amount().toPlainString());
        body.put("currency", request.currency());
        body.put("ip", REFUND_IP);
        JsonNode response = post(REFUND_PATH, body);

        if (!"success".equalsIgnoreCase(text(response, "status"))) {
            return new RefundResult(false, null, text(response, "errorCode"), text(response, "errorMessage"));
        }
        // The refund answer carries no signature, so it is only believed when it is about what we asked for.
        if (!request.conversationId().equals(text(response, "conversationId"))
                || !request.paymentTransactionId().equals(text(response, "paymentTransactionId"))) {
            throw new PaymentGatewayException("iyzico refund answer is about another booking or item");
        }
        String hostReference = text(response, "hostReference");
        return new RefundResult(true, hostReference != null ? hostReference : request.paymentTransactionId(),
                null, null);
    }
}

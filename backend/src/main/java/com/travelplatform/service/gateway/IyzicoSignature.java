package com.travelplatform.service.gateway;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;


public final class IyzicoSignature {

    private IyzicoSignature() {
    }

    public static String authorizationHeader(String apiKey, String secretKey, String randomKey,
                                             String uriPath, String body) {
        String signature = hmacHex(secretKey, randomKey + uriPath + body);
        String raw = "apiKey:" + apiKey + "&randomKey:" + randomKey + "&signature:" + signature;
        return "IYZWSv2 " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static String webhookSignature(String secretKey, String eventType, String paymentId,
                                          String token, String conversationId, String status) {
        return hmacHex(secretKey, secretKey + eventType + paymentId + token + conversationId + status);
    }

    public static String initializeResponseSignature(String secretKey, String conversationId, String token) {
        return hmacHex(secretKey, conversationId + ":" + token);
    }

    public static String retrieveResponseSignature(String secretKey, String paymentStatus, String paymentId,
                                                   String currency, String basketId, String conversationId,
                                                   String paidPrice, String price, String token) {
        String data = String.join(":", paymentStatus, paymentId, currency, basketId, conversationId,
                normalizePrice(paidPrice), normalizePrice(price), token);
        return hmacHex(secretKey, data);
    }


    public static boolean matches(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.toLowerCase().getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }


    public static String normalizePrice(String price) {
        if (price == null || !price.contains(".")) {
            return price;
        }
        String trimmed = price.replaceAll("0+$", "");
        return trimmed.endsWith(".") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static String hmacHex(String secretKey, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }
}

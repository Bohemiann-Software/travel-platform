package com.travelplatform.controller;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.dto.request.IyzicoWebhookRequest;
import com.travelplatform.dto.request.StartPaymentsRequest;
import com.travelplatform.dto.response.ApiResponse;
import com.travelplatform.dto.response.PaymentResponse;
import com.travelplatform.dto.response.PaymentStartResponse;
import com.travelplatform.service.PaymentService;
import com.travelplatform.service.PaymentService.CallbackOutcome;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/**
 * REST controller for payments.
 * Thin controller: delegates all logic to PaymentService. The iyzico callback is the one endpoint that
 * answers with a redirect instead of the ApiResponse envelope, because the traveler's browser calls it.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Pay a booking through the hosted checkout page and read the payment")
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentProperties paymentProperties;

    @PostMapping("/bookings/{bookingId}/payments")
    @Operation(summary = "Start a payment",
            description = "Opens the gateway's checkout page for a booking waiting for payment; send the traveler to paymentPageUrl")
    public ResponseEntity<ApiResponse<PaymentStartResponse>> start(@PathVariable Long bookingId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(paymentService.start(bookingId)));
    }

    @PostMapping("/payments")
    @Operation(summary = "Pay several bookings at once",
            description = "Opens one checkout page for bookings waiting for payment, for example a flight and a stay")
    public ResponseEntity<ApiResponse<PaymentStartResponse>> startTogether(
            @Valid @RequestBody StartPaymentsRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(paymentService.start(request.bookingIds())));
    }

    @GetMapping("/payments/{id}")
    @Operation(summary = "Get a payment", description = "Returns one of the caller's payments")
    public ResponseEntity<ApiResponse<PaymentResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getById(id)));
    }

    /** No JWT: iyzico's servers call this. The V3 signature is what proves the call is theirs. */
    @PostMapping("/payments/iyzico/webhook")
    @Operation(summary = "iyzico webhook",
            description = "Called by iyzico when a checkout changes; settles the payment even if the traveler never came back")
    public ResponseEntity<Void> webhook(@Valid @RequestBody IyzicoWebhookRequest body,
                                        @RequestHeader(name = "X-IYZ-SIGNATURE-V3", required = false) String signature) {
        if (!paymentService.isAuthenticWebhook(body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        paymentService.handleWebhook(body.token());
        return ResponseEntity.ok().build();
    }

    /** No JWT: the gateway sends the traveler's browser here. The token is the only thing it carries. */
    @PostMapping("/payments/iyzico/callback")
    @Operation(summary = "iyzico callback",
            description = "Called by the traveler's browser after paying; redirects to the frontend result page")
    public ResponseEntity<Void> callback(@RequestParam(name = "token", required = false) String token) {
        CallbackOutcome outcome = paymentService.handleCallback(token);

        UriComponentsBuilder target = UriComponentsBuilder.fromUriString(paymentProperties.getFrontendReturnUrl());
        if (outcome.bookingNumber() != null) {
            target.queryParam("bookingNumber", outcome.bookingNumber());
        }
        URI location = target.queryParam("status", outcome.result()).build().toUri();
        return ResponseEntity.status(HttpStatus.SEE_OTHER).header(HttpHeaders.LOCATION, location.toString()).build();
    }
}

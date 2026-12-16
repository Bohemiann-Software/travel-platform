package com.travelplatform.exception;

import com.travelplatform.service.gateway.PaymentGatewayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerPaymentTest {

    private static final String INTERNAL_DETAIL = "iyzico said: secret-internal-detail-123";

    @RestController
    static class ThrowingController {
        @GetMapping("/boom")
        String boom() {
            throw new PaymentGatewayException(INTERNAL_DETAIL);
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("a gateway failure answers 502 with an error envelope")
    void gatewayFailure_is502() throws Exception {
        mockMvc.perform(get("/boom"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("the gateway's own message is not shown to the traveler")
    void gatewayFailure_hidesTheInternalMessage() throws Exception {
        mockMvc.perform(get("/boom"))
                .andExpect(content().string(not(containsString("secret-internal-detail-123"))));
    }
}

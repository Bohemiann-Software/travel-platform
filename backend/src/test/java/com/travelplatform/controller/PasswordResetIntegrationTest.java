package com.travelplatform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.request.ForgotPasswordRequest;
import com.travelplatform.dto.request.LoginRequest;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.request.ResetPasswordRequest;
import com.travelplatform.repository.PasswordResetTokenRepository;
import com.travelplatform.service.email.EmailService;
import com.travelplatform.service.email.PasswordResetEmailData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @MockBean
    private EmailService emailService;

    @Test
    @DisplayName("forgot-password returns 200 for unknown email without sending mail")
    void forgotPassword_unknownEmail_returns200Silently() throws Exception {
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("nobody@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verifyNoInteractions(emailService);
        assertThat(tokenRepository.count()).isZero();
    }

    @Test
    @DisplayName("full password reset flow updates password, allows new login, and rejects token reuse")
    void forgotAndResetPassword_endToEnd() throws Exception {
        RegisterRequest register = RegisterRequest.builder()
                .email("reset.flow@example.com")
                .password("OldPassword123!")
                .firstName("Reset")
                .lastName("User")
                .build();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("reset.flow@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<PasswordResetEmailData> dataCaptor = ArgumentCaptor.forClass(PasswordResetEmailData.class);
        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordReset(dataCaptor.capture(), rawTokenCaptor.capture());
        String rawToken = rawTokenCaptor.getValue();

        // Weak password returns 400 with validation field error without consuming token
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(rawToken, "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.newPassword").exists());

        // Valid reset updates password
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(rawToken, "NewPassword123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Old password fails login; new password succeeds
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("reset.flow@example.com", "OldPassword123!"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("reset.flow@example.com", "NewPassword123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        // Reusing the same reset token is rejected
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(rawToken, "AnotherPass123!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}

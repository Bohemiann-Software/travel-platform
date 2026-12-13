package com.travelplatform.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.request.UpdateProfileRequest;
import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JwtSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Protected endpoint returns 401 when Authorization header is missing")
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Protected endpoint returns 401 when Bearer token is invalid")
    void protectedEndpoint_withInvalidToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Protected endpoint returns 200 when valid Bearer token from register is provided")
    void protectedEndpoint_withValidToken_returns200() throws Exception {
        RegisterRequest registerRequest = RegisterRequest.builder()
                .email("jwt.test@travelplatform.com")
                .password("Password123!")
                .firstName("Jwt")
                .lastName("Tester")
                .build();

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String token = root.path("data").path("token").asText();

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns 401 without token")
    void authMe_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns 401 with invalid token")
    void authMe_withInvalidToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns 200 and user profile with valid token")
    void authMe_withValidToken_returns200() throws Exception {
        RegisterRequest registerRequest = RegisterRequest.builder()
                .email("me.test@travelplatform.com")
                .password("Password123!")
                .firstName("Me")
                .lastName("Tester")
                .build();

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String token = root.path("data").path("token").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("me.test@travelplatform.com"))
                .andExpect(jsonPath("$.data.firstName").value("Me"))
                .andExpect(jsonPath("$.data.lastName").value("Tester"))
                .andExpect(jsonPath("$.data.roles[0]").value("ROLE_USER"));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns 401 when user is deactivated")
    void authMe_deactivatedUser_returns401() throws Exception {
        RegisterRequest registerRequest = RegisterRequest.builder()
                .email("deactivated.me@travelplatform.com")
                .password("Password123!")
                .firstName("Inactive")
                .lastName("User")
                .build();

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String token = root.path("data").path("token").asText();

        User user = userRepository.findByEmail("deactivated.me@travelplatform.com").orElseThrow();
        user.setActive(false);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET/PUT /api/v1/users/me persists buyer fields and keeps /users private fields omitted")
    void usersMe_partialAndFullUpdate_persistsAndProtectsPrivacy() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());

        RegisterRequest registerRequest = RegisterRequest.builder()
                .email("profile.buyer@travelplatform.com")
                .password("Password123!")
                .firstName("Buyer")
                .lastName("Tester")
                .build();

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.paymentProfileComplete").value(false))
                .andReturn();

        String token = objectMapper.readTree(registerResult.getResponse().getContentAsString())
                .path("data").path("token").asText();

        UpdateProfileRequest partial = UpdateProfileRequest.builder()
                .firstName("Buyer")
                .lastName("Tester")
                .city("Istanbul")
                .build();

        mockMvc.perform(put("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(partial)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.city").value("Istanbul"))
                .andExpect(jsonPath("$.data.paymentProfileComplete").value(false));

        UpdateProfileRequest complete = UpdateProfileRequest.builder()
                .firstName("Buyer")
                .lastName("Tester")
                .phoneNumber("+905350000000")
                .identityNumber("74300864791")
                .address("Nidakule Goztepe, Merdivenkoy Mah.")
                .city("Istanbul")
                .country("Turkey")
                .build();

        mockMvc.perform(put("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(complete)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+905350000000"))
                .andExpect(jsonPath("$.data.identityNumber").value("74300864791"))
                .andExpect(jsonPath("$.data.address").value("Nidakule Goztepe, Merdivenkoy Mah."))
                .andExpect(jsonPath("$.data.city").value("Istanbul"))
                .andExpect(jsonPath("$.data.country").value("Turkey"))
                .andExpect(jsonPath("$.data.paymentProfileComplete").value(true));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.identityNumber").value("74300864791"))
                .andExpect(jsonPath("$.data.paymentProfileComplete").value(true));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].identityNumber").doesNotExist())
                .andExpect(jsonPath("$.data[0].address").doesNotExist());
    }
}

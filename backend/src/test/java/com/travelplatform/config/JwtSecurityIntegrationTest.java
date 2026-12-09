package com.travelplatform.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.TravelPackageRepository;
import java.math.BigDecimal;
import java.util.List;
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
import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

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
    private JwtUtils jwtUtils;

    @Autowired
    private TravelPackageRepository travelPackageRepository;

    @Autowired
    private HotelRepository hotelRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    @DisplayName("Package search is publicly accessible and loads persisted packages")
    void packageSearch_withoutToken_returnsPersistedPackages() throws Exception {
        TravelPackage savedPackage = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Istanbul Weekend")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .active(true)
                .build());
        travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Rome Break")
                .destination("Rome")
                .durationDays((short) 4)
                .pricePerPerson(new BigDecimal("599.00"))
                .currency("EUR")
                .active(true)
                .build());
        travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Archived Istanbul Package")
                .destination("Istanbul")
                .durationDays((short) 2)
                .pricePerPerson(new BigDecimal("199.00"))
                .currency("EUR")
                .active(false)
                .build());
        TravelPackage loadedPackage = travelPackageRepository.findById(savedPackage.getId()).orElseThrow();
        assertThat(loadedPackage.getDestination()).isEqualTo("Istanbul");
        assertThat(loadedPackage.isActive()).isTrue();
        assertThat(loadedPackage.getCreatedAt()).isNotNull();
        assertThat(loadedPackage.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT destination FROM packages WHERE id = ?", String.class, savedPackage.getId()))
                .isEqualTo("Istanbul");
        assertThat(travelPackageRepository.findByActiveTrueOrderByTitleAsc())
                .extracting(TravelPackage::getTitle)
                .containsExactly("Istanbul Weekend", "Rome Break");

        mockMvc.perform(get("/api/v1/packages")
                        .param("destination", "ISTANBUL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Istanbul Weekend"));

        mockMvc.perform(get("/api/v1/packages")
                        .param("keyword", "WEEKEND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Istanbul Weekend"));
    }

    @Test
    @DisplayName("Only an administrator can create a package")
    void packageCreate_requiresAdminRole() throws Exception {
        Hotel hotel = hotelRepository.saveAndFlush(Hotel.builder()
                .source("LOCAL")
                .externalId("package-integration-hotel")
                .name("Istanbul Grand Hotel")
                .city("Istanbul")
                .country("Turkey")
                .build());
        jdbcTemplate.execute("CREATE TABLE activities (id BIGINT PRIMARY KEY)");
        jdbcTemplate.update("INSERT INTO activities (id) VALUES (2)");

        String body = """
                {
                  "title": "Istanbul Weekend",
                  "destination": "Istanbul",
                  "durationDays": 3,
                  "pricePerPerson": 499.00,
                  "currency": "EUR",
                  "hotels": [{"hotelId": %d, "nights": 2}],
                  "activities": [{"activityId": 2, "dayNumber": 2}]
                }
                """.formatted(hotel.getId());

        mockMvc.perform(post("/api/v1/packages")
                        .header("Authorization", "Bearer " + jwtUtils.generateToken(
                                "traveler@example.com", List.of("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        String adminToken = jwtUtils.generateToken("admin@example.com", List.of("ROLE_ADMIN"));
        mockMvc.perform(post("/api/v1/packages")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("\"EUR\"", "\"USD\"")))
                .andExpect(status().isBadRequest());

        MvcResult createResult = mockMvc.perform(post("/api/v1/packages")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Istanbul Weekend"))
                .andExpect(jsonPath("$.data.hotels[0].hotelId").value(hotel.getId()))
                .andExpect(jsonPath("$.data.activities[0].activityId").value(2))
                .andReturn();

        long packageId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data")
                .path("id")
                .asLong();

        mockMvc.perform(get("/api/v1/packages/{id}", packageId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hotels[0].name").value("Istanbul Grand Hotel"))
                .andExpect(jsonPath("$.data.hotels[0].nights").value(2))
                .andExpect(jsonPath("$.data.activities[0].dayNumber").value(2));

        String updatedBody = body.replace("Istanbul Weekend", "Istanbul Escape");
        mockMvc.perform(put("/api/v1/packages/{id}", packageId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Istanbul Escape"));

        mockMvc.perform(delete("/api/v1/packages/{id}", packageId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/packages/{id}", packageId))
                .andExpect(status().isNotFound());
    }
}

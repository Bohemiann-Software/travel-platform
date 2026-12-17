package com.travelplatform.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.request.RegisterRequest;
import com.travelplatform.dto.request.UpdateProfileRequest;
import com.travelplatform.entity.Activity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.entity.User;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.TravelPackageRepository;
import com.travelplatform.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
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
    private ActivityRepository activityRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private TravelPackageRepository travelPackageRepository;

    @Autowired
    private HotelRepository hotelRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    @DisplayName("Package search is publicly accessible and loads persisted packages")
    void packageSearch_withoutToken_returnsPersistedPackages() throws Exception {
        TravelPackage savedPackage = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Istanbul Weekend")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(LocalDate.now().plusDays(10), 20)))
                .build());
        travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Rome Break")
                .destination("Rome")
                .durationDays((short) 4)
                .pricePerPerson(new BigDecimal("599.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(LocalDate.now().plusDays(20), 30)))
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
        Activity activity = new Activity();
        activity.setName("Istanbul Museum");
        activity.setCity("Istanbul");
        activity.setDurationMinutes(60);
        activity.setPrice(new BigDecimal("25.00"));
        activity.setCurrency("EUR");
        activity.setActive(true);
        Activity savedActivity = activityRepository.saveAndFlush(activity);

        String body = """
                {
                  "title": "Istanbul Weekend",
                  "destination": "Istanbul",
                  "durationDays": 3,
                  "pricePerPerson": 499.00,
                  "currency": "EUR",
                  "departures": [{"departureDate": "2030-01-10", "capacity": 20}],
                  "hotels": [{"hotelId": %d, "nights": 2}],
                  "activities": [{"activityId": %d, "dayNumber": 2}]
                }
                """.formatted(hotel.getId(), savedActivity.getId());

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
                .andExpect(jsonPath("$.data.departures[0].departureDate").value("2030-01-10"))
                .andExpect(jsonPath("$.data.departures[0].capacity").value(20))
                .andExpect(jsonPath("$.data.hotels[0].hotelId").value(hotel.getId()))
                .andExpect(jsonPath("$.data.activities[0].activityId").value(savedActivity.getId()))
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

    @Test
    @DisplayName("Packages are deactivated after their final departure date")
    void packagesWithNoUpcomingDepartures_areDeactivated() {
        LocalDate today = LocalDate.now();
        TravelPackage departed = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Departed Package")
                .destination("Istanbul")
                .durationDays((short) 2)
                .pricePerPerson(new BigDecimal("199.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(today, 10)))
                .build());
        TravelPackage upcoming = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Upcoming Package")
                .destination("Rome")
                .durationDays((short) 2)
                .pricePerPerson(new BigDecimal("299.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(today.plusDays(1), 10)))
                .build());
        TravelPackage unscheduled = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Unscheduled Package")
                .destination("Paris")
                .durationDays((short) 2)
                .pricePerPerson(new BigDecimal("249.00"))
                .currency("EUR")
                .active(true)
                .build());

        assertThat(travelPackageRepository.deactivatePackagesWithoutUpcomingDepartures(today)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT active FROM packages WHERE id = ?", Boolean.class, departed.getId())).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT active FROM packages WHERE id = ?", Boolean.class, unscheduled.getId())).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT active FROM packages WHERE id = ?", Boolean.class, upcoming.getId())).isTrue();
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

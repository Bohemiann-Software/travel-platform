package com.travelplatform.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.dto.request.RegisterRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Trip endpoints require authentication and the USER role")
    void tripEndpoints_enforceAuthenticationAndRole() throws Exception {
        mockMvc.perform(get("/api/v1/trips"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/trips")
                        .with(SecurityMockMvcRequestPostProcessors.user("without-role").roles("VISITOR")))
                .andExpect(status().isForbidden());

        String token = registerAndGetToken();
        mockMvc.perform(get("/api/v1/trips")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("A user can create, list, read, update, and delete an owned trip")
    void tripCrud_returnsExpectedResponses() throws Exception {
        String token = registerAndGetToken();
        JsonNode created = createTrip(token, tripRequest(
                "Winter break", "Oslo", "2026-12-10", "2026-12-11"));
        long tripId = created.path("data").path("id").asLong();

        assertThat(created.path("data").path("days").size()).isEqualTo(2);
        assertThat(created.path("data").path("days").get(0).path("dayNumber").asInt())
                .isEqualTo(1);
        assertThat(created.path("data").path("days").get(1).path("dayDate").asText())
                .isEqualTo("2026-12-11");

        mockMvc.perform(get("/api/v1/trips")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(tripId));

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Winter break"));

        mockMvc.perform(put("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(tripRequest(
                                "Updated trip", "Bergen", "2026-12-10", "2026-12-11"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Updated trip"))
                .andExpect(jsonPath("$.data.destination").value("Bergen"));

        mockMvc.perform(delete("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("A user cannot list, read, update, or delete another user's trip")
    void tripOwnership_isEnforcedAcrossEndpoints() throws Exception {
        String ownerToken = registerAndGetToken();
        String otherToken = registerAndGetToken();
        JsonNode created = createTrip(ownerToken, tripRequest(
                "Private trip", "Reykjavik", "2026-12-10", "2026-12-10"));
        long tripId = created.path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/trips")
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(tripRequest(
                                "Changed", "Oslo", "2026-12-10", "2026-12-10"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Private trip"));
    }

    @Test
    @DisplayName("A user can add, update, reorder, and remove itinerary items")
    void itineraryItems_supportCrudAndOrdering() throws Exception {
        String token = registerAndGetToken();
        long tripId = createTrip(token, tripRequest(
                "Day out", "Oslo", "2026-12-10", "2026-12-10"))
                .path("data").path("id").asLong();

        JsonNode first = addItem(token, tripId, "Museum", "10:00:00");
        JsonNode second = addItem(token, tripId, "Lunch", null);
        JsonNode third = addItem(token, tripId, "Walk", null);
        long firstId = first.path("data").path("id").asLong();
        long secondId = second.path("data").path("id").asLong();
        long thirdId = third.path("data").path("id").asLong();

        assertThat(first.path("data").path("itemType").asText())
                .isEqualTo("ACTIVITY");
        assertThat(first.path("data").path("bookingId").isNull()).isTrue();
        assertThat(first.path("data").path("hotelId").isNull()).isTrue();
        assertThat(first.path("data").path("activityId").isNull()).isTrue();

        mockMvc.perform(patch("/api/v1/trips/{tripId}/days/{dayNumber}/items/order", tripId, 1)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemIds", List.of(thirdId, firstId, secondId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(thirdId))
                .andExpect(jsonPath("$.data[0].position").value(0))
                .andExpect(jsonPath("$.data[1].id").value(firstId))
                .andExpect(jsonPath("$.data[1].position").value(1))
                .andExpect(jsonPath("$.data[2].id").value(secondId))
                .andExpect(jsonPath("$.data[2].position").value(2));

        mockMvc.perform(put("/api/v1/trips/{tripId}/days/{dayNumber}/items/{itemId}",
                                tripId, 1, firstId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "Museum visit",
                                "startTime", "11:00:00",
                                "notes", "Book tickets ahead"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Museum visit"))
                .andExpect(jsonPath("$.data.startTime").value("11:00:00"));

        mockMvc.perform(delete("/api/v1/trips/{tripId}/days/{dayNumber}/items/{itemId}",
                                tripId, 1, secondId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[0].items.length()").value(2))
                .andExpect(jsonPath("$.data.days[0].items[0].id").value(thirdId))
                .andExpect(jsonPath("$.data.days[0].items[1].id").value(firstId))
                .andExpect(jsonPath("$.data.days[0].items[1].title").value("Museum visit"));
    }

    @Test
    @DisplayName("Trip and unlinked item requests reject missing required data")
    void requests_validateRequiredFields() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/v1/trips")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", " ",
                                "destination", "Oslo",
                                "startDate", "2026-12-10",
                                "endDate", "2026-12-10"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed for one or more fields"));

        long tripId = createTrip(token, tripRequest(
                "Day out", "Oslo", "2026-12-10", "2026-12-10"))
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/trips/{tripId}/days/{dayNumber}/items", tripId, 1)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("A title is required for an unlinked itinerary item"));
    }

    private JsonNode createTrip(String token, Map<String, String> request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/trips")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode addItem(String token, long tripId, String title, String startTime) throws Exception {
        Map<String, String> request = startTime == null
                ? Map.of("title", title)
                : Map.of("title", title, "startTime", startTime);
        MvcResult result = mockMvc.perform(post(
                                "/api/v1/trips/{tripId}/days/{dayNumber}/items", tripId, 1)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String registerAndGetToken() throws Exception {
        String email = "trip." + UUID.randomUUID() + "@travelplatform.com";
        RegisterRequest request = RegisterRequest.builder()
                .email(email)
                .password("Password123!")
                .firstName("Trip")
                .lastName("Tester")
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private Map<String, String> tripRequest(
            String title,
            String destination,
            String startDate,
            String endDate) {
        return Map.of(
                "title", title,
                "destination", destination,
                "startDate", startDate,
                "endDate", endDate);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

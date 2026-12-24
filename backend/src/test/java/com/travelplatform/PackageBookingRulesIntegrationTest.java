package com.travelplatform;

import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.entity.User;
import com.travelplatform.repository.TravelPackageRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A waiting package booking holds seats, so it is held briefly and only once per traveller. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PackageBookingRulesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TravelPackageRepository travelPackageRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private final LocalDate first = LocalDate.now().plusDays(10);
    private final LocalDate second = LocalDate.now().plusDays(20);
    private long packageId;

    @BeforeEach
    void createPackage() {
        packageId = travelPackageRepository.saveAndFlush(TravelPackage.builder()
                .title("Rules " + UUID.randomUUID())
                .destination("Izmir")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("100.00"))
                .currency("EUR")
                .active(true)
                .departures(Set.of(new TravelPackage.PackageDeparture(first, 20),
                        new TravelPackage.PackageDeparture(second, 20)))
                .build()).getId();
    }

    private String newTraveller() {
        String email = UUID.randomUUID() + "@example.com";
        userRepository.save(User.builder()
                .email(email).passwordHash("!").firstName("Test").lastName("User").build());
        return jwtUtils.generateToken(email, List.of("ROLE_USER"));
    }

    private ResultActions book(String token, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"itemType":"PACKAGE","packageId":%d,"travelerCount":2,
                         "serviceStartDate":"%s","serviceEndDate":"%s","totalAmount":200.00,"currency":"EUR"}
                        """.formatted(packageId, date, date.plusDays(2))));
    }

    @Test
    void aWaitingPackageBookingIsHeldForOneHour() throws Exception {
        String body = book(newTraveller(), first).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Instant expiresAt = Instant.parse(JsonPath.read(body, "$.data.expiresAt"));
        assertThat(ChronoUnit.MINUTES.between(Instant.now(), expiresAt)).isBetween(58L, 60L);
    }

    @Test
    void aTravellerCannotHoldTheSameDepartureTwice() throws Exception {
        String traveller = newTraveller();
        String body = book(traveller, first).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        book(traveller, first).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("waiting for payment")));
        // another day, or another person, is a different booking
        book(traveller, second).andExpect(status().isCreated());
        book(newTraveller(), first).andExpect(status().isCreated());

        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();
        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + traveller)).andExpect(status().isOk());
        book(traveller, first).andExpect(status().isCreated());
    }
}

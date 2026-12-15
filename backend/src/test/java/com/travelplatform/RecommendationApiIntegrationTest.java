package com.travelplatform;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.User;
import com.travelplatform.repository.HotelRepository;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecommendationApiIntegrationTest {
    private static final String HOTELS = "/api/v1/recommendations/hotels";
    private static final String PACKAGES = "/api/v1/recommendations/packages";

    @Autowired private MockMvc mvc;
    @Autowired private JwtUtils jwt;
    @Autowired private UserRepository users;
    @Autowired private HotelRepository hotels;

    private User traveler;
    private String token;

    @BeforeEach
    void setUp() {
        traveler = account("traveler");
        token = bearer(traveler, "ROLE_USER");
    }

    private User account(String name) {
        return users.save(User.builder().email(name + "@example.org").firstName(name)
                .lastName("Test").passwordHash("x").build());
    }

    private String bearer(User user, String role) {
        return "Bearer " + jwt.generateToken(user.getEmail(), List.of(role));
    }

    private Hotel hotel(String city, int stars) {
        return hotels.save(Hotel.builder().name(city + " Inn").city(city).country("TR")
                .source("MOCK").externalId("ext-" + city).stars((short) stars).priceLevel((short) 3)
                .thumbnailUrl("https://example.org/room.jpg").build());
    }

    @ParameterizedTest
    @ValueSource(strings = {HOTELS, PACKAGES})
    void protectsBothCatalogsAndAllowsAnEmptyResult(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", bearer(traveler, "ROLE_OTHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", bearer(traveler, "ROLE_ADMIN")).param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(0)));
        traveler.setActive(false);
        users.saveAndFlush(traveler);
        mvc.perform(get(path).header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "51", "2.5", "bad"})
    void rejectsInvalidLimitsBeforeReadingEitherCatalog(String limit) throws Exception {
        for (String path : List.of(HOTELS, PACKAGES)) {
            mvc.perform(get(path).header("Authorization", token).param("limit", limit))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false));
        }
    }

    @Test
    void documentsBothRoutesAndTheirLimitInSwagger() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        for (String path : List.of(HOTELS, PACKAGES)) {
            String operation = "$.paths['" + path + "'].get";
            docs.andExpect(jsonPath(operation + ".parameters[0].name").value("limit"))
                    .andExpect(jsonPath(operation + ".parameters[0].in").value("query"))
                    .andExpect(jsonPath(operation + ".responses['200']").exists());
        }
    }

    @Test
    void returnsFivePopularHotelsByDefaultAndHonorsSmallerLimit() throws Exception {
        for (int i = 0; i < 5; i++) {
            hotel("City" + i, 3);
        }
        Hotel best = hotel("İzmir", 5);
        mvc.perform(get(HOTELS).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[0].id").value(best.getId()))
                .andExpect(jsonPath("$.data[0].personalised").value(false))
                .andExpect(jsonPath("$.data[0].score").doesNotExist());
        mvc.perform(get(HOTELS).header("Authorization", token).param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(1)));
    }

    @Test
    void returnsRankedHotelCardsForTheAuthenticatedTravelerOnly() throws Exception {
        Hotel popular = hotel("İstanbul", 5);
        Hotel match = hotel("Ankara", 3);
        mvc.perform(put("/api/v1/users/me/preferences").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"preferredCities\":[\"Ankara\"]}"))
                .andExpect(status().isOk());
        mvc.perform(get(HOTELS).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(match.getId()))
                .andExpect(jsonPath("$.data[0].personalised").value(true))
                .andExpect(jsonPath("$.data[0].score").value(0.632456))
                .andExpect(jsonPath("$.data[0].name").value("Ankara Inn"))
                .andExpect(jsonPath("$.data[0].source").value("MOCK"))
                .andExpect(jsonPath("$.data[0].externalId").value("ext-Ankara"))
                .andExpect(jsonPath("$.data[0].city").value("Ankara"))
                .andExpect(jsonPath("$.data[0].stars").value(3))
                .andExpect(jsonPath("$.data[0].thumbnailUrl").value(match.getThumbnailUrl()))
                .andExpect(jsonPath("$.data[0].userId").doesNotExist())
                .andExpect(jsonPath("$.data[1].id").value(popular.getId()));

        mvc.perform(get(HOTELS).header("Authorization", bearer(account("other"), "ROLE_USER"))
                        .param("userId", traveler.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(popular.getId()))
                .andExpect(jsonPath("$.data[0].personalised").value(false));
    }
}

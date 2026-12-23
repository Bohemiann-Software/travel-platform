package com.travelplatform;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.Amenity;
import com.travelplatform.entity.Hotel;
import com.travelplatform.entity.User;
import com.travelplatform.repository.AmenityRepository;
import com.travelplatform.repository.UserRepository;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserPreferenceApiIntegrationTest {

    private static final String PATH = "/api/v1/users/me/preferences";
    private static final String FULL = """
            {"budgetLevel":3,"travelStyle":"RELAX","preferredCities":[" Rome ","İzmir","Rome"],
             "preferredAmenities":["WIFI","POOL","WIFI"]}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private JwtUtils jwt;
    @Autowired private UserRepository users;
    @Autowired private AmenityRepository amenities;
    @Autowired private EntityManager entityManager;

    private User traveler;
    private String token;

    @BeforeEach
    void setUp() {
        traveler = account("ada@example.org");
        token = bearer(traveler);
        for (String code : List.of("WIFI", "POOL")) {
            if (amenities.findByCode(code).isEmpty()) {
                amenities.save(Amenity.builder().code(code).name(code).build());
            }
        }
    }

    private User account(String email) {
        return users.save(User.builder().email(email).firstName("Test").lastName("Traveler")
                .passwordHash("x").build());
    }

    private String bearer(User user) {
        return "Bearer " + jwt.generateToken(user.getEmail(), List.of("ROLE_USER"));
    }

    private ResultActions save(String body) throws Exception {
        return mvc.perform(put(PATH).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions read(String authorization) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mvc.perform(get(PATH).header("Authorization", authorization)).andExpect(status().isOk());
    }

    @Test
    void requiresAuthenticationForBothOperations() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(FULL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inactiveAccountCannotUseAnExistingToken() throws Exception {
        traveler.setActive(false);
        users.saveAndFlush(traveler);
        mvc.perform(get(PATH).header("Authorization", token)).andExpect(status().isUnauthorized());
        save(FULL).andExpect(status().isUnauthorized());
    }

    @Test
    void newUserHasEmptyPreferences() throws Exception {
        read(token).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.budgetLevel").value(nullValue()))
                .andExpect(jsonPath("$.data.travelStyle").value(nullValue()))
                .andExpect(jsonPath("$.data.preferredCities").isEmpty())
                .andExpect(jsonPath("$.data.preferredAmenities").isEmpty());
    }

    @Test
    void savesAndReloadsUniqueChoicesWithoutBookingHistory() throws Exception {
        save(FULL).andExpect(status().isOk()).andExpect(jsonPath("$.data.travelStyle").value("RELAX"));
        save(FULL).andExpect(status().isOk());
        read(token).andExpect(jsonPath("$.data.budgetLevel").value(3))
                .andExpect(jsonPath("$.data.travelStyle").value("RELAX"))
                .andExpect(jsonPath("$.data.preferredCities", contains("Rome", "İzmir")))
                .andExpect(jsonPath("$.data.preferredAmenities", contains("POOL", "WIFI")));
    }

    @Test
    void citiesOfAirportsHotelsAndPackagesAreKnownHoweverTheyAreWritten() throws Exception {
        String goreme = "{\"preferredCities\":[\"goreme\",\"IZMIR\",\"rome, italy\"]}";
        save(goreme).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("Unknown city: goreme.")));

        entityManager.persist(Hotel.builder().source("LOCAL").externalId("known-city").name("Cave Inn")
                .city("Göreme").country("TR").build());
        save(goreme).andExpect(status().isOk());
        mvc.perform(get(PATH + "/cities").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasItems("Göreme", "İzmir", "Rome")));
        mvc.perform(get(PATH + "/cities")).andExpect(status().isUnauthorized());
    }

    @Test
    void replacingPreferencesCanRemoveIndividualChoicesOrClearAll() throws Exception {
        save(FULL).andExpect(status().isOk());
        save("""
                {"preferredCities":["Paris"],"preferredAmenities":["WIFI"]}
                """).andExpect(status().isOk());
        read(token).andExpect(jsonPath("$.data.budgetLevel").value(nullValue()))
                .andExpect(jsonPath("$.data.travelStyle").value(nullValue()))
                .andExpect(jsonPath("$.data.preferredCities", contains("Paris")))
                .andExpect(jsonPath("$.data.preferredAmenities", contains("WIFI")));

        save("{}").andExpect(status().isOk());
        read(token).andExpect(jsonPath("$.data.preferredCities").isEmpty())
                .andExpect(jsonPath("$.data.preferredAmenities").isEmpty());
    }

    @Test
    void aCallerCannotReadOrOverwriteAnotherUsersChoices() throws Exception {
        User other = account("other@example.org");
        save(FULL).andExpect(status().isOk());
        read(bearer(other)).andExpect(jsonPath("$.data.preferredCities").isEmpty());
        mvc.perform(put(PATH).header("Authorization", bearer(other)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + traveler.getId() + ",\"budgetLevel\":1}"))
                .andExpect(status().isBadRequest());
        read(token).andExpect(jsonPath("$.data.budgetLevel").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"budgetLevel\":0}", "{\"budgetLevel\":6}", "{\"budgetLevel\":2.5}",
            "{\"travelStyle\":\"UNKNOWN\"}", "{\"travelStyle\":1}",
            "{\"preferredCities\":[\"Rome\",\"asdf\"]}", "{\"preferredCities\":[\"   \"]}", "{\"preferredCities\":[null]}",
            "{\"preferredAmenities\":[\"UNKNOWN\",\"WIFI\"]}", "{\"preferredAmenities\":[null]}"
    })
    void invalidReplacementPreservesExistingPreferences(String badInput) throws Exception {
        save(FULL).andExpect(status().isOk());
        read(token);
        save(badInput).andExpect(status().isBadRequest());
        read(token).andExpect(jsonPath("$.data.budgetLevel").value(3))
                .andExpect(jsonPath("$.data.travelStyle").value("RELAX"))
                .andExpect(jsonPath("$.data.preferredCities", contains("Rome", "İzmir")))
                .andExpect(jsonPath("$.data.preferredAmenities", contains("POOL", "WIFI")));
    }
}

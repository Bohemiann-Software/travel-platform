package com.travelplatform.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.RoleType;
import com.travelplatform.entity.User;
import com.travelplatform.repository.RoleRepository;
import com.travelplatform.repository.UserRepository;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminApiIntegrationTest {
    private static final String ADMIN = "/api/v1/admin";
    private static final String ACTIVITY = """
            {"name":"Museum walk","city":"Istanbul","durationMinutes":15,"price":0,"currency":"TRY"}
            """;

    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtUtils jwt;
    @Autowired RoleRepository roles;
    @Autowired UserRepository users;
    private String admin;
    private User traveler;

    @BeforeEach
    void accounts() {
        User staff = saveUser("staff@example.org", RoleType.ROLE_ADMIN);
        traveler = saveUser("guest@example.org", RoleType.ROLE_USER);
        admin = "Bearer " + jwt.generateToken(staff.getEmail(), List.of("ROLE_ADMIN"));
    }

    private User saveUser(String email, RoleType role) {
        var user = User.builder().email(email).firstName("Test").lastName("Account").passwordHash("hash").build();
        user.getRoles().add(roles.findByName(role).orElseThrow());
        return users.saveAndFlush(user);
    }

    static Stream<Arguments> endpoints() {
        return Stream.of(Arguments.of("GET","/activities"), Arguments.of("POST","/activities"),
                Arguments.of("PUT","/activities/1"), Arguments.of("DELETE","/activities/1"),
                Arguments.of("GET","/users"), Arguments.of("PATCH","/users/1"),
                Arguments.of("GET","/bookings"), Arguments.of("GET","/statistics"),
                Arguments.of("GET","/reviews"), Arguments.of("GET","/refunds"),
                Arguments.of("POST","/refunds/1/retry"), Arguments.of("POST","/bookings/1/cancel"),
                Arguments.of("POST","/bookings/1/complete"));
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    void everyEndpointRejectsGuestsAndTravelers(String method, String path) throws Exception {
        var call = request(HttpMethod.valueOf(method), ADMIN + path);
        mvc.perform(call).andExpect(status().isUnauthorized());
        mvc.perform(call.header("Authorization", "Bearer " +
                jwt.generateToken(traveler.getEmail(), List.of("ROLE_USER")))).andExpect(status().isForbidden());
    }

    @Test
    void activityCanBeCreatedEditedAndRetiredWithoutLosingItsHistory() throws Exception {
        var result = mvc.perform(body(post(ADMIN + "/activities"), ACTIVITY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.active").value(true)).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).at("/data/id").asLong();
        var path = ADMIN + "/activities/" + id;
        mvc.perform(body(put(path), ACTIVITY.replace("Museum walk","Old town walk")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Old town walk"));
        mvc.perform(delete(path).header("Authorization",admin)).andExpect(status().isNoContent());
        mvc.perform(get(ADMIN + "/activities").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].active").value(false));
        mvc.perform(body(post(ADMIN + "/activities"), ACTIVITY.replace(":15",":14")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void accountsCanBeDeactivatedAndReactivated() throws Exception {
        var path = ADMIN + "/users/" + traveler.getId();
        mvc.perform(body(patch(path), "{\"active\":false}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        mvc.perform(body(patch(path), "{\"active\":true}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));
        mvc.perform(get(ADMIN + "/users").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].passwordHash").doesNotExist());
    }

    @Test
    void overviewContainsRegisteredUsersAndFourteenDays() throws Exception {
        mvc.perform(get(ADMIN + "/statistics").header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.users").value(users.count()))
                .andExpect(jsonPath("$.data.days.length()").value(14));
    }

    @Test
    void bookingsAreFoundByAnyPartOfTheirReference() throws Exception {
        var insert = """
                INSERT INTO bookings (booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at,
                    version, created_at, updated_at)
                VALUES (?, ?, 'FLIGHT', 'CONFIRMED', 1, CURRENT_DATE, CURRENT_DATE, 30.00, 'EUR',
                    CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """;
        db.update(insert, "PRN-P4S49E", traveler.getId());
        db.update(insert, "PRN-QT246K", traveler.getId());
        // other test classes may leave bookings behind, so the database is never assumed to be empty
        db.update(insert, "PRN-ZZZZ99", traveler.getId());

        mvc.perform(get(ADMIN + "/bookings").param("search", " p4s4 ").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].bookingNumber").value("PRN-P4S49E"));
        mvc.perform(get(ADMIN + "/bookings").param("search", "  ").header("Authorization", admin))
                .andExpect(jsonPath("$.data.items[*].bookingNumber",
                        org.hamcrest.Matchers.hasItems("PRN-P4S49E", "PRN-QT246K", "PRN-ZZZZ99")));
    }

    @Test
    void bookingsAreFoundByPartOfTheEmailOfWhoMadeThem() throws Exception {
        User second = saveUser("second.person@example.org", RoleType.ROLE_USER);
        var insert = """
                INSERT INTO bookings (booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at,
                    version, created_at, updated_at)
                VALUES (?, ?, 'FLIGHT', 'CONFIRMED', 1, CURRENT_DATE, CURRENT_DATE, 30.00, 'EUR',
                    CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """;
        db.update(insert, "PRN-AAAA22", traveler.getId());
        db.update(insert, "PRN-BBBB33", second.getId());
        db.update(insert, "PRN-CCCC44", second.getId());

        mvc.perform(get(ADMIN + "/bookings").param("email", " Second.Per ").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].userEmail").value("second.person@example.org"));
        mvc.perform(get(ADMIN + "/bookings").param("email", "second.per").param("search", "cccc")
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].bookingNumber").value("PRN-CCCC44"));
    }

    @Test
    void bookingListIncludesDifferentTravelersAndTheirStatuses() throws Exception {
        User second = saveUser("second@example.org", RoleType.ROLE_USER);
        var insert = """
                INSERT INTO bookings (booking_number, user_id, item_type, status, traveler_count,
                    service_start_date, service_end_date, total_amount, currency, expires_at,
                    version, created_at, updated_at)
                VALUES (?, ?, 'FLIGHT', ?, 1, CURRENT_DATE, CURRENT_DATE, 30.00, 'EUR',
                    CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """;
        db.update(insert, "BK-TEST-ONE", traveler.getId(), "COMPLETED");
        db.update(insert, "BK-TEST-TWO", second.getId(), "PENDING_PAYMENT");
        mvc.perform(get(ADMIN + "/bookings").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].userId").value(second.getId()))
                .andExpect(jsonPath("$.data.items[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.items[1].userId").value(traveler.getId()))
                .andExpect(jsonPath("$.data.items[1].status").value("COMPLETED"));
    }

    @Test
    void inactiveAdminCannotUseAnExistingToken() throws Exception {
        User staff = users.findByEmail("staff@example.org").orElseThrow();
        staff.setActive(false);
        users.saveAndFlush(staff);
        mvc.perform(get(ADMIN + "/users").header("Authorization", admin)).andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String payload) {
        return request.header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(payload);
    }
}

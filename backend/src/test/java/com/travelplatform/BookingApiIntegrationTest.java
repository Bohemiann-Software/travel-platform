package com.travelplatform;

import com.jayway.jsonpath.JsonPath;
import com.travelplatform.service.BookingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real app (security chain, controller, service, H2) with no auth header.
 * Profiles "dev" and "test": dev switches on the dev-only security chain and stub user,
 * test (listed last) wins for the datasource so an in-memory H2 is used.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class BookingApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingService bookingService;

    private String flightBody() {
        LocalDate start = LocalDate.now().plusDays(10);
        return """
                {
                  "itemType": "FLIGHT",
                  "externalOfferId": "OFFER-1",
                  "travelerCount": 2,
                  "serviceStartDate": "%s",
                  "serviceEndDate": "%s",
                  "totalAmount": 1500.00,
                  "currency": "TRY"
                }
                """.formatted(start, start.plusDays(4));
    }

    private MvcResult createBooking() throws Exception {
        return mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(flightBody()))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private long idOf(MvcResult result) throws Exception {
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("a booking can be created, read, listed and cancelled; cancelling twice and unknown ids give 409 and 404")
    void bookingLifecycle_createGetListCancel() throws Exception {
        MvcResult created = createBooking();
        long id = idOf(created);
        assertThat(JsonPath.<String>read(created.getResponse().getContentAsString(), "$.data.status"))
                .isEqualTo("PENDING_PAYMENT");

        mockMvc.perform(get("/api/v1/bookings/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));

        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == %d)]".formatted(id)).exists());

        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/bookings/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a confirmed booking cannot be cancelled (409) and stays CONFIRMED")
    void confirmedBooking_cancel_returns409() throws Exception {
        long id = idOf(createBooking());
        bookingService.confirm(id);

        mockMvc.perform(post("/api/v1/bookings/" + id + "/cancel"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/bookings/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("the open dev access works only from the local machine: another address gets 403")
    void bookingsRoute_fromNonLocalAddress_isForbidden() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.5");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON).content(flightBody()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isIn(401, 403);
    }

    @Test
    @DisplayName("in dev the bookings route works without an Authorization header (not 401 or 403)")
    void bookingsRoute_noAuthHeader_isNotForbidden() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(flightBody()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
    }
}

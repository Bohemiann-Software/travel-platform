package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.request.FlightSearchRequest;
import com.travelplatform.dto.response.AirportResponse;
import com.travelplatform.dto.response.FlightConditionsResponse;
import com.travelplatform.dto.response.FlightFacetsResponse;
import com.travelplatform.dto.response.FlightHighlightsResponse;
import com.travelplatform.dto.response.FlightOfferResponse;
import com.travelplatform.dto.response.FlightSearchResponse;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.AirportCatalog;
import com.travelplatform.service.FlightService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FlightController.class)
@AutoConfigureMockMvc(addFilters = false)
class FlightControllerTest {

    private static final String DEPARTURE = LocalDate.now().plusDays(10).toString();

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FlightService flightService;

    @MockBean
    private AirportCatalog airportCatalog;

    @MockBean
    private JwtUtils jwtUtils;

    private static FlightOfferResponse offer() {
        return new FlightOfferResponse("off_1", "mock", "Turkish Airlines", "TK",
                new BigDecimal("214.00"), new BigDecimal("214.00"), "EUR",
                Instant.parse("2026-12-09T09:42:00Z"), 290, 0, List.of(),
                new FlightConditionsResponse(1, 1, true, BigDecimal.ZERO, false, null), 1);
    }

    private static FlightSearchResponse searchResponse() {
        return new FlightSearchResponse(List.of(offer()), 0, 20, 1, 1, 38, "EUR", "mock", true,
                Instant.parse("2026-12-09T09:12:00Z"),
                new FlightHighlightsResponse(null, null, null),
                new FlightFacetsResponse(1, 0, 0, List.of(), new BigDecimal("214.00"), new BigDecimal("214.00")));
    }

    @Test
    @DisplayName("GET /api/v1/flights/search returns 200 and the envelope with the page")
    void search_Success() throws Exception {
        when(flightService.search(any(FlightSearchRequest.class))).thenReturn(searchResponse());

        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE)
                        .param("adults", "1")
                        .param("maxStops", "0")
                        .param("airlines", "TK", "TP")
                        .param("departureTimes", "MORNING", "AFTERNOON")
                        .param("checkedBagIncluded", "true")
                        .param("sort", "BEST_VALUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fallbackData").value(true))
                .andExpect(jsonPath("$.data.totalUnfiltered").value(38))
                .andExpect(jsonPath("$.data.content[0].offerId").value("off_1"))
                .andExpect(jsonPath("$.data.content[0].conditions.checkedBags").value(1))
                .andExpect(jsonPath("$.data.facets.directCount").value(1));

        verify(flightService).search(any(FlightSearchRequest.class));
    }

    @Test
    @DisplayName("a missing origin is rejected with 400 and a message for that field")
    void search_RejectsMissingOrigin() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.origin").exists());
    }

    @Test
    @DisplayName("an airport code that is not three letters is rejected with 400")
    void search_RejectsBadIataCode() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "ISTANBUL")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.origin").exists());
    }

    @Test
    @DisplayName("the same origin and destination is rejected with 400")
    void search_RejectsSameAirport() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "ist")
                        .param("departureDate", DEPARTURE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("a departure date in the past is rejected with 400")
    void search_RejectsPastDate() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.departureDate").exists());
    }

    @Test
    @DisplayName("a return date before the departure date is rejected with 400")
    void search_RejectsReturnBeforeDeparture() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", LocalDate.now().plusDays(10).toString())
                        .param("returnDate", LocalDate.now().plusDays(8).toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a number of adults or a page size outside the limits is rejected with 400")
    void search_RejectsOutOfRangeNumbers() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE)
                        .param("adults", "0")
                        .param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.adults").exists())
                .andExpect(jsonPath("$.data.size").exists());
    }

    @Test
    @DisplayName("more infants than adults, or more than nine seats, is rejected with 400")
    void search_RejectsBadPassengerMix() throws Exception {
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE)
                        .param("adults", "1")
                        .param("infants", "2"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/flights/search")
                        .param("origin", "IST")
                        .param("destination", "LIS")
                        .param("departureDate", DEPARTURE)
                        .param("adults", "6")
                        .param("children", "4"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/v1/flights/offers/{id} returns the offer")
    void getOffer_Success() throws Exception {
        when(flightService.getOffer("off_1", 2, 1, 0)).thenReturn(offer());

        mockMvc.perform(get("/api/v1/flights/offers/off_1").param("adults", "2").param("children", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.offerId").value("off_1"))
                .andExpect(jsonPath("$.data.currency").value("EUR"));
    }

    @Test
    @DisplayName("an unknown or expired offer is answered with 404")
    void getOffer_NotFound() throws Exception {
        when(flightService.getOffer(eq("off_gone"), anyInt(), anyInt(), anyInt())).thenThrow(new ResourceNotFoundException("gone"));

        mockMvc.perform(get("/api/v1/flights/offers/off_gone"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("a number of adults the service rejects is answered with 400")
    void getOffer_BadAdults() throws Exception {
        when(flightService.getOffer(anyString(), eq(0), anyInt(), anyInt())).thenThrow(new BadRequestException("adults"));

        mockMvc.perform(get("/api/v1/flights/offers/off_1").param("adults", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/v1/flights/airports returns the matches")
    void airports_Success() throws Exception {
        when(airportCatalog.search("ist", 8)).thenReturn(
                List.of(new AirportResponse("IST", "Istanbul Airport", "Istanbul", "TR", "Europe/Istanbul")));

        mockMvc.perform(get("/api/v1/flights/airports").param("query", "ist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("IST"))
                .andExpect(jsonPath("$.data[0].timeZone").value("Europe/Istanbul"));
    }

    @Test
    @DisplayName("the airport limit is kept between 1 and 50")
    void airports_LimitIsBounded() throws Exception {
        when(airportCatalog.search(anyString(), anyInt())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/flights/airports").param("query", "a").param("limit", "9999"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/flights/airports").param("query", "a").param("limit", "-4"))
                .andExpect(status().isOk());

        verify(airportCatalog).search("a", 50);
        verify(airportCatalog).search("a", 1);
    }

    @Test
    void aCountryListsItsAirportsUpToTwoHundred() throws Exception {
        when(airportCatalog.inCountry(anyString(), anyInt())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/flights/airports").param("country", "TR").param("limit", "999"))
                .andExpect(status().isOk());

        verify(airportCatalog).inCountry("TR", 200);
    }
}

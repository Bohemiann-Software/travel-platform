package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.request.HotelSearchRequest;
import com.travelplatform.dto.response.HotelDetailResponse;
import com.travelplatform.dto.response.HotelOfferResponse;
import com.travelplatform.dto.response.HotelSearchResponse;
import com.travelplatform.dto.response.HotelSummaryResponse;
import com.travelplatform.dto.response.RatingResponse;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.HotelService;
import com.travelplatform.service.gateway.model.BoardType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HotelController.class)
@AutoConfigureMockMvc(addFilters = false)
class HotelControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HotelService hotelService;

    @MockBean
    private JwtUtils jwtUtils;

    private static HotelSearchResponse searchResponse() {
        HotelSummaryResponse hotel = HotelSummaryResponse.builder()
                .source("MOCK")
                .externalId("lp6a87c")
                .name("Hilton Istanbul Bomonti")
                .city("Istanbul")
                .countryCode("TR")
                .stars((short) 5)
                .priceLevel((short) 4)
                .ourRating(RatingResponse.builder().average(null).count(0).build())
                .providerRating(9.3)
                .amenities(List.of("POOL", "WIFI"))
                .offer(HotelOfferResponse.builder()
                        .offerId("mock-lp6a87c-1")
                        .roomName("Standard Double Room")
                        .boardType(BoardType.BREAKFAST)
                        .boardName("Breakfast Included")
                        .maxOccupancy(2)
                        .nightlyAmount(new BigDecimal("128.40"))
                        .totalAmount(new BigDecimal("256.80"))
                        .currency("EUR")
                        .refundable(true)
                        .build())
                .build();

        return HotelSearchResponse.builder()
                .content(List.of(hotel))
                .page(0)
                .size(20)
                .totalElements(1)
                .totalPages(1)
                .nights(2)
                .fallbackData(false)
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/hotels/search returns 200 and the envelope with the page")
    void search_Success() throws Exception {
        when(hotelService.search(any(HotelSearchRequest.class))).thenReturn(searchResponse());

        mockMvc.perform(get("/api/v1/hotels/search")
                        .param("city", "Istanbul")
                        .param("checkIn", "2026-12-20")
                        .param("checkOut", "2026-12-22")
                        .param("adults", "2")
                        .param("amenities", "WIFI", "POOL")
                        .param("sort", "PRICE_ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.nights").value(2))
                .andExpect(jsonPath("$.data.fallbackData").value(false))
                .andExpect(jsonPath("$.data.content[0].externalId").value("lp6a87c"))
                .andExpect(jsonPath("$.data.content[0].offer.currency").value("EUR"))
                .andExpect(jsonPath("$.data.content[0].ourRating.count").value(0))
                .andExpect(jsonPath("$.data.content[0].providerRating").value(9.3));

        verify(hotelService).search(any(HotelSearchRequest.class));
    }

    @Test
    @DisplayName("a missing city is rejected with 400 and a message for that field")
    void search_RejectsMissingCity() throws Exception {
        mockMvc.perform(get("/api/v1/hotels/search")
                        .param("checkIn", "2026-12-20")
                        .param("checkOut", "2026-12-22"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.city").exists());
    }

    @Test
    @DisplayName("a check-out before check-in is rejected with 400")
    void search_RejectsInvalidStay() throws Exception {
        mockMvc.perform(get("/api/v1/hotels/search")
                        .param("city", "Istanbul")
                        .param("checkIn", "2026-12-22")
                        .param("checkOut", "2026-12-20"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("a page size above the maximum is rejected with 400")
    void search_RejectsTooLargePage() throws Exception {
        mockMvc.perform(get("/api/v1/hotels/search")
                        .param("city", "Istanbul")
                        .param("checkIn", "2026-12-20")
                        .param("checkOut", "2026-12-22")
                        .param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.size").exists());
    }

    @Test
    @DisplayName("GET /api/v1/hotels/offers/{source}/{externalId} returns the room options")
    void getOffers_Success() throws Exception {
        HotelDetailResponse detail = HotelDetailResponse.builder()
                .source("MOCK")
                .externalId("lp6a87c")
                .name("Hilton Istanbul Bomonti")
                .nights(2)
                .rooms(List.of(HotelOfferResponse.builder()
                        .offerId("mock-lp6a87c-1")
                        .roomName("Standard Double Room")
                        .totalAmount(new BigDecimal("256.80"))
                        .currency("EUR")
                        .build()))
                .build();
        when(hotelService.getDetail(anyString(), anyString(), any(LocalDate.class), any(LocalDate.class),
                anyInt(), anyInt(), any())).thenReturn(detail);

        mockMvc.perform(get("/api/v1/hotels/offers/MOCK/lp6a87c")
                        .param("checkIn", "2026-12-20")
                        .param("checkOut", "2026-12-22"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rooms[0].offerId").value("mock-lp6a87c-1"))
                .andExpect(jsonPath("$.data.nights").value(2));
    }

    @Test
    @DisplayName("a stored hotel that does not exist returns 404 through the global handler")
    void getStored_NotFound() throws Exception {
        when(hotelService.getStoredHotel(42L))
                .thenThrow(new ResourceNotFoundException("Hotel not found with id: 42"));

        mockMvc.perform(get("/api/v1/hotels/42"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Hotel not found with id: 42"));
    }
}

package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.response.PackageResponse;
import com.travelplatform.service.PackageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PackageController.class)
@AutoConfigureMockMvc(addFilters = false)
class PackageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PackageService packageService;

    @MockBean
    private JwtUtils jwtUtils;

    @Test
    void searchReturnsApiResponseWithPackages() throws Exception {
        PackageResponse response = PackageResponse.builder()
                .id(1L)
                .title("Istanbul Getaway")
                .destination("Istanbul")
                .durationDays((short) 3)
                .pricePerPerson(new BigDecimal("499.00"))
                .currency("EUR")
                .build();
        when(packageService.search("Istanbul", null)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/v1/packages")
                        .param("destination", "Istanbul")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].destination").value("Istanbul"))
                .andExpect(jsonPath("$.data[0].pricePerPerson").value(499.00));
    }
}

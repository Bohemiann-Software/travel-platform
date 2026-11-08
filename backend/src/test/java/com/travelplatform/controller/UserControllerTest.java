package com.travelplatform.controller;

import com.travelplatform.config.JwtUtils;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = false)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @MockBean
    private JwtUtils jwtUtils;

    @Test
    @DisplayName("GET /api/v1/users/{id} returns 200 and ApiResponse with UserResponse")
    void getUserById_Success() throws Exception {
        UserResponse mockUser = UserResponse.builder()
                .id(1L)
                .email("murat@travelplatform.com")
                .firstName("Murat")
                .lastName("Toprak")
                .phoneNumber("+905551234567")
                .active(true)
                .roles(Set.of("ROLE_USER", "ROLE_ADMIN"))
                .createdAt(LocalDateTime.now())
                .build();

        when(userService.getUserById(1L)).thenReturn(mockUser);

        mockMvc.perform(get("/api/v1/users/1")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Success"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.email").value("murat@travelplatform.com"))
                .andExpect(jsonPath("$.data.firstName").value("Murat"))
                .andExpect(jsonPath("$.data.lastName").value("Toprak"));
    }

    @Test
    @DisplayName("GET /api/v1/users/{id} returns 404 when user is not found")
    void getUserById_NotFound() throws Exception {
        when(userService.getUserById(999L))
                .thenThrow(new ResourceNotFoundException("User not found with id: 999"));

        mockMvc.perform(get("/api/v1/users/999")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("User not found with id: 999"));
    }
}

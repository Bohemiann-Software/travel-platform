package com.travelplatform;

import com.jayway.jsonpath.JsonPath;
import com.travelplatform.config.JwtUtils;
import com.travelplatform.entity.User;
import com.travelplatform.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.uploads.max-per-traveller=1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UploadApiIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1, 2, 3};

    @Autowired private MockMvc mvc;
    @Autowired private JwtUtils jwt;
    @Autowired private UserRepository users;

    @Test
    void aTravellersPictureIsServedToEveryoneUntilTheirLimit() throws Exception {
        String email = "uploader@example.org";
        users.save(User.builder().email(email).firstName("Test").lastName("Traveler").passwordHash("x").build());
        String token = "Bearer " + jwt.generateToken(email, List.of("ROLE_USER"));
        var file = new MockMultipartFile("file", "photo.png", "image/png", PNG);

        mvc.perform(multipart("/api/v1/uploads").file(file)).andExpect(status().isUnauthorized());
        String body = mvc.perform(multipart("/api/v1/uploads").file(file).header("Authorization", token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        mvc.perform(get(JsonPath.<String>read(body, "$.data.url")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("Cache-Control", containsString("max-age=2592000")));

        mvc.perform(multipart("/api/v1/uploads").file(file).header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You can upload 1 pictures at most"));
        mvc.perform(get("/uploads/missing.png")).andExpect(status().isNotFound());
    }
}

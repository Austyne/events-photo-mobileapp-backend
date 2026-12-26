package com.example;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class EventAuthenticationTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;

    private String registerAndLogin(String username) throws Exception {
        String password = UUID.randomUUID().toString();
        String email = username + "@example.test";
        api.perform(post("/users/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"%s","email":"%s","firstName":"Test","lastName":"Guest","password":"%s"}
                """.formatted(username, email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist());

        String response = api.perform(post("/users/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }

    @Test
    void eventRequestsRequireAuthentication() throws Exception {
        api.perform(get("/events")).andExpect(status().isUnauthorized());
        api.perform(post("/events/album/add-picture")).andExpect(status().isUnauthorized());
    }

    @Test
    void membershipAndPhotoAttributionFollowTheAuthenticatedAccount() throws Exception {
        String host = registerAndLogin("host");
        String guest = registerAndLogin("guest");
        api.perform(get("/users").header(HttpHeaders.AUTHORIZATION, host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].password").isEmpty());
        api.perform(post("/events").header(HttpHeaders.AUTHORIZATION, host)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"album","date":"%s","startTime":"14:00:00","endTime":"16:00:00"}
                        """.formatted(LocalDate.now().plusDays(1))))
                .andExpect(status().isOk());
        api.perform(post("/events/album/join").header(HttpHeaders.AUTHORIZATION, guest)
                .contentType(MediaType.TEXT_PLAIN).content("different-user"))
                .andExpect(status().isOk());
        api.perform(post("/events/album/add-picture").header(HttpHeaders.AUTHORIZATION, guest)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"url":"https://example.test/picture.jpg"}
                        """))
                .andExpect(status().isOk());
        api.perform(get("/events").header(HttpHeaders.AUTHORIZATION, host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].usernames", containsInAnyOrder("host", "guest")))
                .andExpect(jsonPath("$[0].pictures[0].createdBy").value("guest"));
    }
}

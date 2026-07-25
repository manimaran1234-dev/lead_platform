package com.leadplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leadplatform.model.Role;
import com.leadplatform.model.User;
import com.leadplatform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Covers auth-rule correctness: login success/failure, unauthenticated access is rejected,
 * and role-gated endpoints reject the wrong role even with a valid token.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthTests {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        userRepository.save(User.builder()
                .name("Alice Admin").email("admin@test.dev")
                .passwordHash(passwordEncoder.encode("Admin123!")).role(Role.ADMIN).build());
        userRepository.save(User.builder()
                .name("Mia Member").email("member@test.dev")
                .passwordHash(passwordEncoder.encode("Member123!")).role(Role.MEMBER).build());
    }

    private String login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("token").asText();
    }

    @Test
    void login_withValidCredentials_returnsToken() throws Exception {
        String body = """
                {"email":"admin@test.dev","password":"Admin123!"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    @Test
    void login_withWrongPassword_returns401() throws Exception {
        String body = """
                {"email":"admin@test.dev","password":"wrong-password"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_withMissingFields_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void leadsEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void leadsEndpoint_withInvalidToken_returns401() throws Exception {
        mockMvc.perform(get("/api/leads").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userManagement_asMember_returns403() throws Exception {
        String memberToken = login("member@test.dev", "Member123!");
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void userManagement_asAdmin_returns200() throws Exception {
        String adminToken = login("admin@test.dev", "Admin123!");
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void publicLeadCapture_requiresNoAuth() throws Exception {
        String body = """
                {"name":"Public Person","email":"public@example.com","phone":"555-0100","company":"Acme"}
                """;
        mockMvc.perform(post("/api/public/leads").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"));
    }

    @Test
    void publicLeadCapture_withInvalidEmail_returns400() throws Exception {
        String body = """
                {"name":"Public Person","email":"not-an-email","phone":"555-0100"}
                """;
        mockMvc.perform(post("/api/public/leads").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }
}

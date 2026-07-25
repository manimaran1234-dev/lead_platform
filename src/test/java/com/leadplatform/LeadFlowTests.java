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
 * Core flow #1: public capture -> admin assigns -> member updates status -> note + activity trail.
 * Core flow #2 (in this file, permission tests): ownership & role rules are enforced server-side.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LeadFlowTests {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;

    Long adminId;
    Long memberId;
    Long otherMemberId;
    String adminToken;
    String memberToken;
    String otherMemberToken;

    @BeforeEach
    void setUp() throws Exception {
        userRepository.deleteAll();

        User admin = userRepository.save(User.builder()
                .name("Alice Admin").email("admin@test.dev")
                .passwordHash(passwordEncoder.encode("Admin123!")).role(Role.ADMIN).build());
        User member = userRepository.save(User.builder()
                .name("Mia Member").email("member@test.dev")
                .passwordHash(passwordEncoder.encode("Member123!")).role(Role.MEMBER).build());
        User otherMember = userRepository.save(User.builder()
                .name("Oscar Other").email("other@test.dev")
                .passwordHash(passwordEncoder.encode("Other123!")).role(Role.MEMBER).build());

        adminId = admin.getId();
        memberId = member.getId();
        otherMemberId = otherMember.getId();

        adminToken = login("admin@test.dev", "Admin123!");
        memberToken = login("member@test.dev", "Member123!");
        otherMemberToken = login("other@test.dev", "Other123!");
    }

    private String login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("token").asText();
    }

    private Long capturePublicLead(String name, String email) throws Exception {
        String body = """
                {"name":"%s","email":"%s","phone":"555-0100","company":"Acme"}
                """.formatted(name, email);
        String response = mockMvc.perform(post("/api/public/leads")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    @Test
    void fullLifecycle_capture_assign_updateStatus_note_activityTrail() throws Exception {
        Long leadId = capturePublicLead("Jane Prospect", "jane@example.com");

        // Admin assigns the lead to the member
        String assignBody = """
                {"assignedToId": %d}
                """.formatted(memberId);
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedToId").value(memberId));

        // Member (owner) updates the status
        String statusBody = """
                {"status": "CONTACTED"}
                """;
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content(statusBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONTACTED"));

        // Member adds a timestamped note
        String noteBody = """
                {"body": "Had a great first call."}
                """;
        mockMvc.perform(post("/api/leads/" + leadId + "/notes")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content(noteBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("Had a great first call."))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        // Activity trail reflects every step, most recent first
        String activityResponse = mockMvc.perform(get("/api/leads/" + leadId + "/activity")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode activity = objectMapper.readTree(activityResponse);
        assertActivityContainsType(activity, "CREATED");
        assertActivityContainsType(activity, "ASSIGNED");
        assertActivityContainsType(activity, "STATUS_CHANGED");
        assertActivityContainsType(activity, "NOTE_ADDED");
    }

    private void assertActivityContainsType(JsonNode activity, String type) {
        boolean found = false;
        for (JsonNode node : activity) {
            if (node.get("type").asText().equals(type)) {
                found = true;
                break;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(found, "Expected activity entry of type " + type);
    }

    @Test
    void member_cannotUpdateLead_notAssignedToThem() throws Exception {
        Long leadId = capturePublicLead("Bob Prospect", "bob@example.com");

        // Assign to "other" member, not "member"
        String assignBody = """
                {"assignedToId": %d}
                """.formatted(otherMemberId);
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignBody))
                .andExpect(status().isOk());

        // memberToken tries to change status on a lead assigned to someone else
        String statusBody = """
                {"status": "QUALIFIED"}
                """;
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content(statusBody))
                .andExpect(status().isForbidden());
    }

    @Test
    void member_cannotReassignLeadToSomeoneElse() throws Exception {
        Long leadId = capturePublicLead("Carla Prospect", "carla@example.com");

        // Member claims the unassigned lead for themself - allowed
        String claimBody = """
                {"assignedToId": %d}
                """.formatted(memberId);
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content(claimBody))
                .andExpect(status().isOk());

        // Member tries to hand it off to someone else - forbidden
        String reassignBody = """
                {"assignedToId": %d}
                """.formatted(otherMemberId);
        mockMvc.perform(patch("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content(reassignBody))
                .andExpect(status().isForbidden());
    }

    @Test
    void member_cannotDeleteLead() throws Exception {
        Long leadId = capturePublicLead("Dana Prospect", "dana@example.com");

        mockMvc.perform(delete("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_canDeleteLead() throws Exception {
        Long leadId = capturePublicLead("Eli Prospect", "eli@example.com");

        mockMvc.perform(delete("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/leads/" + leadId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void listLeads_supportsPaginationAndStatusFilter() throws Exception {
        for (int i = 0; i < 5; i++) {
            capturePublicLead("Lead " + i, "lead" + i + "@example.com");
        }

        mockMvc.perform(get("/api/leads?page=0&pageSize=2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.pageSize").value(2))
                .andExpect(jsonPath("$.totalItems").value(5));

        mockMvc.perform(get("/api/leads?status=WON")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }
}

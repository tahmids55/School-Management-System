package com.school.notice;

import com.fasterxml.jackson.databind.JsonNode;
import com.school.IntegrationTestBase;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NoticeIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private NoticeRepository noticeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser admin;

    @BeforeEach
    void seedUsers() {
        admin = createUser("notice.admin", Role.ADMIN);
        createUser("notice.teacher", Role.TEACHER);
        createUser("notice.student", Role.STUDENT);
    }

    @Test
    void listAndGetById_enforceAudienceRulesForEachRole() throws Exception {
        Notice allNotice = noticeRepository.save(new Notice("School Holiday", "Closed Monday.", NoticeAudience.ALL, true, Instant.now()));
        Notice teacherNotice = noticeRepository.save(new Notice("Staff Meeting", "3pm in hall.", NoticeAudience.TEACHERS, false, Instant.now()));
        Notice studentNotice = noticeRepository.save(new Notice("Exam Schedule", "Starts next week.", NoticeAudience.STUDENTS, false, Instant.now()));

        String adminToken = login("notice.admin");
        String teacherToken = login("notice.teacher");
        String studentToken = login("notice.student");

        mockMvc.perform(get("/api/v1/notices")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)));

        mockMvc.perform(get("/api/v1/notices")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder("School Holiday", "Staff Meeting")));

        mockMvc.perform(get("/api/v1/notices/{id}", studentNotice.getId())
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/notices")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder("School Holiday", "Exam Schedule")));

        mockMvc.perform(get("/api/v1/notices/{id}", teacherNotice.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/notices/{id}", allNotice.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("School Holiday"));
    }

    @Test
    void crud_adminCreatesUpdatesDeletes_andNonAdminGets403() throws Exception {
        String adminToken = login("notice.admin");
        String teacherToken = login("notice.teacher");
        String studentToken = login("notice.student");

        Map<String, Object> createBody = Map.of(
                "title", "Sports Day",
                "body", "Starts at 9am.",
                "audience", "ALL",
                "pinned", true
        );

        MvcResult created = mockMvc.perform(post("/api/v1/notices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Sports Day"))
                .andReturn();
        long noticeId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/v1/notices/{id}", noticeId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Sports Day Updated",
                                "body", "Starts at 10am.",
                                "audience", "ALL",
                                "pinned", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Sports Day Updated"));

        mockMvc.perform(post("/api/v1/notices")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/notices/{id}", noticeId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/notices/{id}", noticeId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    private AppUser createUser(String username, Role role) {
        AppUser user = new AppUser(username, username + "@school.test", passwordEncoder.encode(PASSWORD), username, role);
        user.setMustChangePassword(false);
        return userRepository.save(user);
    }

    private String login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}

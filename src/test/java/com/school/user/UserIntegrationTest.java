package com.school.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.school.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser admin;
    private AppUser teacher;
    private AppUser student;

    @BeforeEach
    void seedUsers() {
        admin = createUser("user.admin", Role.ADMIN);
        teacher = createUser("user.teacher", Role.TEACHER);
        student = createUser("user.student", Role.STUDENT);
    }

    @Test
    void disableUser_immediatelyRevokesAccessTokenWith401_andSelfDisableIs422() throws Exception {
        String adminToken = login("user.admin", PASSWORD);
        String teacherToken = login("user.teacher", PASSWORD);

        mockMvc.perform(patch("/api/v1/users/{id}/status", teacher.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/users/{id}/status", admin.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enabled", false))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void unlockAndResetPassword_workForAdmin_andNonAdminGets403() throws Exception {
        teacher.setFailedLoginAttempts(5);
        teacher.setLockedUntil(Instant.now().plusSeconds(900));
        userRepository.save(teacher);

        String adminToken = login("user.admin", PASSWORD);
        String studentToken = login("user.student", PASSWORD);

        mockMvc.perform(post("/api/v1/users/{id}/unlock", teacher.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(false));

        mockMvc.perform(post("/api/v1/users/{id}/reset-password", teacher.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("user.teacher"))
                .andExpect(jsonPath("$.temporaryPassword").isNotEmpty());

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
    }

    private AppUser createUser(String username, Role role) {
        AppUser user = new AppUser(username, username + "@school.test", passwordEncoder.encode(PASSWORD), username, role);
        user.setMustChangePassword(false);
        return userRepository.save(user);
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}

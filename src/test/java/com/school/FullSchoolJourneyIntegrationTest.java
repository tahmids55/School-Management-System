package com.school;

import com.fasterxml.jackson.databind.JsonNode;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FullSchoolJourneyIntegrationTest extends CommittedIntegrationTestBase {

    private static final String ADMIN_PASSWORD = "AdminPassword1!";
    private static final String NEW_PASSWORD = "NewPassword123!";

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void seedAdmin() {
        AppUser admin = new AppUser("e2e.admin", "e2e.admin@school.test", passwordEncoder.encode(ADMIN_PASSWORD), "E2E Admin", Role.ADMIN);
        admin.setMustChangePassword(false);
        userRepository.save(admin);
    }

    @Test
    void fullJourney_registerChangePasswordsAssignAttendanceMarksPublishNotifyReportCardInvoicePay() throws Exception {
        String adminToken = login("e2e.admin", ADMIN_PASSWORD);

        long yearId = postAndGetId("/api/v1/academic-years", adminToken, Map.of(
                "name", "2026-2027",
                "startDate", "2026-01-01",
                "endDate", "2026-12-31"
        ));
        mockMvc.perform(post("/api/v1/academic-years/{id}/activate", yearId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        long subjectId = postAndGetId("/api/v1/subjects", adminToken, Map.of(
                "code", "PHY10",
                "name", "Physics",
                "fullMarks", 100,
                "passMarks", 33
        ));

        JsonNode teacherCreated = postAndReadJson("/api/v1/teachers", adminToken, Map.of(
                "employeeNo", "EMP-E2E",
                "firstName", "Farhan",
                "lastName", "Ahmed",
                "email", "farhan@school.test",
                "phone", "+8801712345678",
                "designation", "Lecturer",
                "joiningDate", "2024-02-01"
        ));
        long teacherId = teacherCreated.get("teacher").get("id").asLong();
        String teacherUsername = teacherCreated.get("account").get("username").asText();
        String teacherTempPassword = teacherCreated.get("account").get("temporaryPassword").asText();

        long classId = postAndGetId("/api/v1/classes", adminToken, Map.of(
                "academicYearId", yearId,
                "name", "Class 10",
                "section", "B",
                "room", "Room 202",
                "capacity", 35,
                "classTeacherId", teacherId
        ));

        mockMvc.perform(put("/api/v1/classes/{id}/subjects", classId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subjectId", subjectId,
                                "teacherId", teacherId
                        ))))
                .andExpect(status().isOk());

        JsonNode studentCreated = postAndReadJson("/api/v1/students", adminToken, Map.ofEntries(
                Map.entry("admissionNo", "ADM-E2E"),
                Map.entry("firstName", "Zara"),
                Map.entry("lastName", "Kabir"),
                Map.entry("gender", "FEMALE"),
                Map.entry("dateOfBirth", "2011-04-12"),
                Map.entry("email", "zara@school.test"),
                Map.entry("guardianName", "Hasan Kabir"),
                Map.entry("guardianPhone", "+8801712345679"),
                Map.entry("guardianRelation", "Father"),
                Map.entry("admissionDate", "2026-01-10"),
                Map.entry("classId", classId),
                Map.entry("rollNo", 1),
                Map.entry("createAccount", true)
        ));
        long studentId = studentCreated.get("student").get("id").asLong();
        String studentUsername = studentCreated.get("account").get("username").asText();
        String studentTempPassword = studentCreated.get("account").get("temporaryPassword").asText();

        String teacherToken = changePasswordAndRelogin(teacherUsername, teacherTempPassword);
        String studentToken = changePasswordAndRelogin(studentUsername, studentTempPassword);

        mockMvc.perform(put("/api/v1/attendance/sheet")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "classId", classId,
                                "date", LocalDate.now().toString(),
                                "entries", List.of(Map.of(
                                        "studentId", studentId,
                                        "status", "PRESENT",
                                        "remarks", "On time"
                                ))
                        ))))
                .andExpect(status().isOk());

        long examId = postAndGetId("/api/v1/exams", adminToken, Map.of(
                "academicYearId", yearId,
                "name", "Final 2026",
                "startDate", "2026-11-01",
                "endDate", "2026-11-15"
        ));

        mockMvc.perform(put("/api/v1/exams/{id}/marks", examId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "classId", classId,
                                "subjectId", subjectId,
                                "entries", List.of(Map.of(
                                        "studentId", studentId,
                                        "marksObtained", 86,
                                        "absent", false
                                ))
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/exams/{id}/publish", examId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").exists());

        mockMvc.perform(get("/api/v1/me/results")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].examId").value(examId))
                .andExpect(jsonPath("$[0].letter").value("A+"));

        MvcResult pdfResult = mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card", examId, studentId)
                        .param("format", "PDF")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PDF))
                .andReturn();
        assertThat(new String(pdfResult.getResponse().getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII))
                .isEqualTo("%PDF-");

        long invoiceId = postAndGetId("/api/v1/fees/invoices", adminToken, Map.of(
                "studentId", studentId,
                "title", "Tuition May 2026",
                "amount", 2500,
                "discount", 0,
                "dueDate", "2026-05-30"
        ));

        mockMvc.perform(post("/api/v1/me/invoices/{id}/pay", invoiceId)
                        .header("Authorization", "Bearer " + studentToken)
                        .header("Idempotency-Key", "e2e-pay-" + invoiceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", 2500))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceStatus").value("PAID"))
                .andExpect(jsonPath("$.invoiceOutstanding").value(0));
    }

    @Test
    void auditLog_adminFiltersEntries_andNonAdminGets403() throws Exception {
        AppUser teacher = new AppUser("e2e.teacher", "e2e.teacher@school.test", passwordEncoder.encode(ADMIN_PASSWORD), "E2E Teacher", Role.TEACHER);
        teacher.setMustChangePassword(false);
        userRepository.save(teacher);

        String adminToken = login("e2e.admin", ADMIN_PASSWORD);
        String teacherToken = login("e2e.teacher", ADMIN_PASSWORD);

        mockMvc.perform(get("/api/v1/audit-logs")
                        .param("actor", "e2e.admin")
                        .param("action", "LOGIN_SUCCESS")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("LOGIN_SUCCESS"));

        mockMvc.perform(get("/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());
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
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String changePasswordAndRelogin(String username, String tempPassword) throws Exception {
        String tempToken = login(username, tempPassword);
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", tempPassword,
                                "newPassword", NEW_PASSWORD
                        ))))
                .andExpect(status().isNoContent());
        return login(username, NEW_PASSWORD);
    }

    private long postAndGetId(String path, String token, Map<String, Object> body) throws Exception {
        return postAndReadJson(path, token, body).get("id").asLong();
    }

    private JsonNode postAndReadJson(String path, String token, Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}

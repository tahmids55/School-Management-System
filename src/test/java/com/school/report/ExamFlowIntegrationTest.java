package com.school.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.school.IntegrationTestBase;
import com.school.academic.AcademicYear;
import com.school.academic.AcademicYearRepository;
import com.school.academic.ClassSubject;
import com.school.academic.ClassSubjectRepository;
import com.school.academic.SchoolClass;
import com.school.academic.SchoolClassRepository;
import com.school.academic.Subject;
import com.school.academic.SubjectRepository;
import com.school.exam.Exam;
import com.school.exam.ExamRepository;
import com.school.student.Gender;
import com.school.student.Student;
import com.school.student.StudentRepository;
import com.school.teacher.Teacher;
import com.school.teacher.TeacherRepository;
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

class ExamFlowIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired private AppUserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AcademicYearRepository yearRepository;
    @Autowired private SchoolClassRepository classRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private ClassSubjectRepository classSubjectRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExamRepository examRepository;

    private SchoolClass schoolClass;
    private Subject math;
    private Exam exam;
    private Student studentA;
    private Student studentB;

    @BeforeEach
    void seedExamDomain() {
        createUser("exam.admin", Role.ADMIN);
        AppUser assignedUser = createUser("exam.teacher.assigned", Role.TEACHER);
        AppUser otherUser = createUser("exam.teacher.other", Role.TEACHER);
        AppUser studentAUser = createUser("exam.student.a", Role.STUDENT);
        AppUser studentBUser = createUser("exam.student.b", Role.STUDENT);

        AcademicYear year = new AcademicYear("2026-2027", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        year.setCurrent(true);
        year = yearRepository.save(year);

        Teacher assignedTeacher = teacherRepository.save(new Teacher(
                assignedUser, "EMP-EX1", "Nadia", "Rahman", "nadia@school.test",
                "+8801711111111", "Senior Teacher", LocalDate.of(2024, 1, 10)
        ));
        teacherRepository.save(new Teacher(
                otherUser, "EMP-EX2", "Kamal", "Hossain", "kamal@school.test",
                "+8801711111112", "Teacher", LocalDate.of(2024, 1, 10)
        ));

        schoolClass = classRepository.save(new SchoolClass(year, "Class 10", "A", "Room 101", 40, assignedTeacher));
        math = subjectRepository.save(new Subject("MATH10", "Mathematics", 100, 33));
        classSubjectRepository.save(new ClassSubject(schoolClass, math, assignedTeacher));

        studentA = createStudent(studentAUser, "ADM-EX1", "Amina", "Khan", Gender.FEMALE, "amina@school.test", 1);
        studentB = createStudent(studentBUser, "ADM-EX2", "Rafi", "Islam", Gender.MALE, "rafi@school.test", 2);

        exam = examRepository.save(new Exam(year, "Midterm 2026", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 15)));
    }

    @Test
    void assignedTeacherEntersMarks_ranksResults_andLocksOnPublish() throws Exception {
        String adminToken = login("exam.admin");
        String assignedToken = login("exam.teacher.assigned");
        String otherToken = login("exam.teacher.other");

        Map<String, Object> markSheet = Map.of(
                "classId", schoolClass.getId(),
                "subjectId", math.getId(),
                "entries", List.of(
                        Map.of("studentId", studentA.getId(), "marksObtained", 92, "absent", false),
                        Map.of("studentId", studentB.getId(), "marksObtained", 74, "absent", false)
                )
        );

        mockMvc.perform(put("/api/v1/exams/{id}/marks", exam.getId())
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markSheet)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/exams/{id}/marks", exam.getId())
                        .header("Authorization", "Bearer " + assignedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markSheet)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(2));

        mockMvc.perform(post("/api/v1/exams/{id}/publish", exam.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/exams/{id}/results", exam.getId())
                        .param("classId", schoolClass.getId().toString())
                        .header("Authorization", "Bearer " + assignedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students[0].studentId").value(studentA.getId()))
                .andExpect(jsonPath("$.students[0].position").value(1))
                .andExpect(jsonPath("$.students[0].letter").value("A+"))
                .andExpect(jsonPath("$.students[1].studentId").value(studentB.getId()))
                .andExpect(jsonPath("$.students[1].position").value(2));

        mockMvc.perform(put("/api/v1/exams/{id}/marks", exam.getId())
                        .header("Authorization", "Bearer " + assignedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markSheet)))
                .andExpect(status().isConflict());
    }

    @Test
    void reportCard_studentBlockedOnDraft_downloadsPdfAndCsvAfterPublish() throws Exception {
        String adminToken = login("exam.admin");
        String assignedToken = login("exam.teacher.assigned");
        String studentAToken = login("exam.student.a");

        Map<String, Object> markSheet = Map.of(
                "classId", schoolClass.getId(),
                "subjectId", math.getId(),
                "entries", List.of(
                        Map.of("studentId", studentA.getId(), "marksObtained", 88, "absent", false),
                        Map.of("studentId", studentB.getId(), "marksObtained", 70, "absent", false)
                )
        );
        mockMvc.perform(put("/api/v1/exams/{id}/marks", exam.getId())
                        .header("Authorization", "Bearer " + assignedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markSheet)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card", exam.getId(), studentA.getId())
                        .param("format", "PDF")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/exams/{id}/publish", exam.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult pdfResult = mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card", exam.getId(), studentA.getId())
                        .param("format", "PDF")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PDF))
                .andReturn();
        byte[] pdfBytes = pdfResult.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        MvcResult csvResult = mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card", exam.getId(), studentA.getId())
                        .param("format", "CSV")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        assertThat(csvResult.getResponse().getContentAsString()).contains("MATH10").contains("A+");

        mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card", exam.getId(), studentB.getId())
                        .param("format", "PDF")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden());
    }

    private Student createStudent(AppUser user, String admissionNo, String firstName, String lastName,
                                  Gender gender, String email, int rollNo) {
        Student student = new Student(admissionNo);
        student.setUser(user);
        student.setFirstName(firstName);
        student.setLastName(lastName);
        student.setGender(gender);
        student.setDateOfBirth(LocalDate.of(2011, 5, 10));
        student.setEmail(email);
        student.setGuardianName("Guardian " + lastName);
        student.setGuardianPhone("+880171111111" + rollNo);
        student.setGuardianRelation("Father");
        student.setAdmissionDate(LocalDate.of(2026, 1, 5));
        student.setSchoolClass(schoolClass);
        student.setRollNo(rollNo);
        return studentRepository.save(student);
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

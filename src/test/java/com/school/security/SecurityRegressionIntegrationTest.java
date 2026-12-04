package com.school.security;

import com.school.IntegrationTestBase;
import com.school.academic.AcademicYear;
import com.school.academic.AcademicYearRepository;
import com.school.academic.ClassSubject;
import com.school.academic.ClassSubjectRepository;
import com.school.academic.SchoolClass;
import com.school.academic.SchoolClassRepository;
import com.school.academic.Subject;
import com.school.academic.SubjectRepository;
import com.school.auth.AuthService;
import com.school.auth.RefreshTokenService;
import com.school.exam.Exam;
import com.school.exam.ExamRepository;
import com.school.exam.ExamStatus;
import com.school.exam.Mark;
import com.school.exam.MarkRepository;
import com.school.fee.FeeInvoice;
import com.school.fee.FeeInvoiceRepository;
import com.school.fee.Payment;
import com.school.fee.PaymentMethod;
import com.school.fee.PaymentRepository;
import com.school.student.Gender;
import com.school.student.Student;
import com.school.student.StudentRepository;
import com.school.student.StudentStatus;
import com.school.teacher.Teacher;
import com.school.teacher.TeacherRepository;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import com.school.user.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security regression suite proving ownership isolation, token/session revocation under real grace,
 * lockout message equality, forced password change, disabled tokens, empty publish, bad sort 400,
 * absence of self-registration, and closed Prometheus endpoint.
 */
class SecurityRegressionIntegrationTest extends IntegrationTestBase {

    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private SecurityProperties securityProperties;
    @Autowired
    private UserService userService;
    @Autowired
    private AcademicYearRepository academicYearRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private SchoolClassRepository schoolClassRepository;
    @Autowired
    private ClassSubjectRepository classSubjectRepository;
    @Autowired
    private TeacherRepository teacherRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private ExamRepository examRepository;
    @Autowired
    private MarkRepository markRepository;
    @Autowired
    private FeeInvoiceRepository feeInvoiceRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private Clock clock;

    private AppUser adminUser;
    private AppUser assignedTeacherUser;
    private AppUser unrelatedTeacherUser;
    private AppUser studentAUser;
    private AppUser studentBUser;
    private AppUser disabledUser;

    private String adminToken;
    private String assignedTeacherToken;
    private String unrelatedTeacherToken;
    private String studentAToken;
    private String studentBToken;

    private AcademicYear currentYear;
    private Subject mathSubject;
    private Subject scienceSubject;
    private SchoolClass classA;
    private SchoolClass classB;
    private Student studentA;
    private Student studentB;
    private Exam publishedExam;
    private Exam draftExam;
    private FeeInvoice invoiceA;

    private LocalDate today;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        Instant now = clock.instant();

        adminUser = appUserRepository.save(new AppUser(
                "admin", "admin@school.edu", passwordEncoder.encode("AdminPass#1"), "Nasima Akter", Role.ADMIN));
        assignedTeacherUser = appUserRepository.save(new AppUser(
                "t-1001", "t1001@school.edu", passwordEncoder.encode("TeacherPass#1"), "Ayesha Rahman", Role.TEACHER));
        unrelatedTeacherUser = appUserRepository.save(new AppUser(
                "t-1002", "t1002@school.edu", passwordEncoder.encode("TeacherPass#2"), "Karim Uddin", Role.TEACHER));
        studentAUser = appUserRepository.save(new AppUser(
                "adm-2026-001", "amina@school.edu", passwordEncoder.encode("StudentPass#1"), "Amina Islam", Role.STUDENT));
        studentBUser = appUserRepository.save(new AppUser(
                "adm-2026-002", "rahat@school.edu", passwordEncoder.encode("StudentPass#2"), "Rahat Kabir", Role.STUDENT));
        disabledUser = new AppUser(
                "disabled-u", "disabled@school.edu", passwordEncoder.encode("DisabledPass#1"), "Disabled User", Role.TEACHER);
        disabledUser.setEnabled(false);
        disabledUser = appUserRepository.save(disabledUser);

        adminToken = jwtService.generateAccessToken(adminUser);
        assignedTeacherToken = jwtService.generateAccessToken(assignedTeacherUser);
        unrelatedTeacherToken = jwtService.generateAccessToken(unrelatedTeacherUser);
        studentAToken = jwtService.generateAccessToken(studentAUser);
        studentBToken = jwtService.generateAccessToken(studentBUser);

        currentYear = new AcademicYear("2026", today.minusMonths(3), today.plusMonths(6));
        currentYear.setCurrent(true);
        currentYear = academicYearRepository.save(currentYear);

        mathSubject = subjectRepository.save(new Subject("MATH", "Mathematics", 100, 33));
        scienceSubject = subjectRepository.save(new Subject("SCI", "Science", 100, 33));

        Teacher assignedTeacher = teacherRepository.save(new Teacher(
                assignedTeacherUser, "T-1001", "Ayesha", "Rahman", "t1001@school.edu",
                "+8801711111111", "Senior Teacher", today.minusYears(1)));
        Teacher unrelatedTeacher = teacherRepository.save(new Teacher(
                unrelatedTeacherUser, "T-1002", "Karim", "Uddin", "t1002@school.edu",
                "+8801722222222", "Teacher", today.minusYears(1)));

        classA = schoolClassRepository.save(new SchoolClass(currentYear, "Class 9", "A", "101", 40, assignedTeacher));
        classB = schoolClassRepository.save(new SchoolClass(currentYear, "Class 9", "B", "102", 40, unrelatedTeacher));

        classSubjectRepository.save(new ClassSubject(classA, mathSubject, assignedTeacher));
        // Assigned to no teacher (or another teacher), keeping unrelatedTeacher completely unrelated to classA
        classSubjectRepository.save(new ClassSubject(classA, scienceSubject, null));

        studentA = createStudent("ADM-2026-001", "Amina", "Islam", studentAUser, classA, 1);
        studentB = createStudent("ADM-2026-002", "Rahat", "Kabir", studentBUser, classB, 1);

        publishedExam = new Exam(currentYear, "Midterm 2026", today.minusDays(20), today.minusDays(15));
        publishedExam.publish(now);
        publishedExam = examRepository.save(publishedExam);
        markRepository.save(new Mark(publishedExam, studentA, mathSubject, new BigDecimal("85.00"), false));
        markRepository.save(new Mark(publishedExam, studentA, scienceSubject, new BigDecimal("80.00"), false));

        draftExam = examRepository.save(new Exam(currentYear, "Draft Final 2026", today.minusDays(5), today.minusDays(1)));

        invoiceA = feeInvoiceRepository.save(new FeeInvoice(
                "INV-202612-REG001", studentA, "Tuition Fee",
                new BigDecimal("1000.00"), BigDecimal.ZERO, today.plusDays(10)));
        paymentRepository.save(new Payment(
                invoiceA, new BigDecimal("100.00"), PaymentMethod.CASH,
                "CASH-REG-1", "reg-seed-pay-1", now));
    }

    @Test
    void unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard() throws Exception {
        // Profile
        mockMvc.perform(get("/api/v1/students/{id}", studentA.getId())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Class roster
        mockMvc.perform(get("/api/v1/classes/{id}/students", classA.getId())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden());

        // Attendance sheet (read + write), class report, student summary
        mockMvc.perform(get("/api/v1/attendance/sheet")
                        .param("classId", classA.getId().toString())
                        .param("date", today.toString())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/attendance/sheet")
                        .header("Authorization", "Bearer " + unrelatedTeacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "classId", classA.getId(),
                                "date", today.toString(),
                                "entries", List.of(Map.of("studentId", studentA.getId(), "status", "PRESENT"))))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/attendance/report")
                        .param("classId", classA.getId().toString())
                        .param("from", today.minusDays(7).toString())
                        .param("to", today.toString())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/attendance/students/{studentId}", studentA.getId())
                        .param("from", today.minusDays(7).toString())
                        .param("to", today.toString())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden());

        // Fees & Payments (denied to both unrelated teacher and assigned class teacher)
        for (String token : List.of(unrelatedTeacherToken, assignedTeacherToken)) {
            mockMvc.perform(get("/api/v1/fees/invoices/{id}", invoiceA.getId())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/fees/students/{studentId}/invoices", studentA.getId())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/fees/invoices/{id}/payments", invoiceA.getId())
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/fees/invoices/{id}/payments", invoiceA.getId())
                            .header("Authorization", "Bearer " + token)
                            .header("Idempotency-Key", "teacher-pay-attempt")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"amount\":100.00,\"method\":\"CASH\"}"))
                    .andExpect(status().isForbidden());
        }

        // Report card (PDF and CSV)
        for (String format : List.of("PDF", "CSV")) {
            mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card",
                            publishedExam.getId(), studentA.getId())
                            .param("format", format)
                            .header("Authorization", "Bearer " + unrelatedTeacherToken))
                    .andExpect(status().isForbidden());
        }

        // Exam class results for classA -> 403 for unrelatedTeacher
        mockMvc.perform(get("/api/v1/exams/{id}/results", publishedExam.getId())
                        .param("classId", classA.getId().toString())
                        .header("Authorization", "Bearer " + unrelatedTeacherToken))
                .andExpect(status().isForbidden());

        // Class teacher (assignedTeacher) cannot grade a subject assigned to another teacher
        mockMvc.perform(get("/api/v1/exams/{id}/marks", draftExam.getId())
                        .param("classId", classA.getId().toString())
                        .param("subjectId", scienceSubject.getId().toString())
                        .header("Authorization", "Bearer " + assignedTeacherToken))
                .andExpect(status().isForbidden());

        // Student cross-ownership + unpublished report card
        mockMvc.perform(get("/api/v1/students/{id}", studentA.getId())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/students/{studentId}", studentA.getId())
                        .param("from", today.minusDays(7).toString())
                        .param("to", today.toString())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fees/invoices/{id}", invoiceA.getId())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fees/students/{studentId}/invoices", studentA.getId())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/fees/invoices/{id}/payments", invoiceA.getId())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/me/invoices/{invoiceId}/pay", invoiceA.getId())
                        .header("Authorization", "Bearer " + studentBToken)
                        .header("Idempotency-Key", "student-b-pay-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100.00}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card",
                        publishedExam.getId(), studentA.getId())
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/{id}/students/{studentId}/report-card",
                        draftExam.getId(), studentA.getId())
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Results of this exam are not published yet"));
    }

    @Test
    void logoutChangeAndReset_preventImmediateRefreshReplayUnderRealGraceWindow() throws Exception {
        // Prove we are testing with the real non-zero reuse grace window (10s)
        assertThat(securityProperties.getRefreshReuseGrace()).isEqualTo(Duration.ofSeconds(10));

        // 1. Logout invalidates both active and rotated-within-grace cookies immediately
        Cookie logoutInitial = loginAndGetCookie("adm-2026-001", "StudentPass#1");
        Cookie logoutRotated = refreshAndGetCookie(logoutInitial);
        mockMvc.perform(post("/api/v1/auth/logout").cookie(logoutRotated))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(logoutRotated))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(logoutInitial))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));

        // 2. Change-password revokes both active and rotated-within-grace cookies immediately
        MvcResult changeLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "t-1001", "password", "TeacherPass#1"))))
                .andExpect(status().isOk())
                .andReturn();
        String teacherAccess = objectMapper.readTree(changeLogin.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie changeInitial = changeLogin.getResponse().getCookie("refresh_token");
        assertThat(changeInitial).isNotNull();
        Cookie changeRotated = refreshAndGetCookie(changeInitial);

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "TeacherPass#1",
                                "newPassword", "TeacherPass#99"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(changeRotated))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(changeInitial))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));

        // 3. Admin reset-password revokes both active and rotated-within-grace cookies immediately
        Cookie resetInitial = loginAndGetCookie("adm-2026-002", "StudentPass#2");
        Cookie resetRotated = refreshAndGetCookie(resetInitial);

        mockMvc.perform(post("/api/v1/users/{id}/reset-password", studentBUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporaryPassword").isNotEmpty());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(resetRotated))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(resetInitial))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(RefreshTokenService.SESSION_EXPIRED_MESSAGE));
    }

    @Test
    void lockedMessageEquality_wrongUnknownDisabledAndLockedRightPasswordReturnIdenticalError() throws Exception {
        String wrongExistingBody = performLoginExpecting401Detail("t-1001", "WrongPass");
        String wrongUnknownBody = performLoginExpecting401Detail("nobody", "WrongPass");
        String wrongDisabledBody = performLoginExpecting401Detail("disabled-u", "WrongPass");

        for (int i = 0; i < 4; i++) {
            performLoginExpecting401Detail("t-1001", "WrongPass");
        }
        String lockedRightPassBody = performLoginExpecting401Detail("t-1001", "TeacherPass#1");

        assertThat(wrongExistingBody).isEqualTo(AuthService.INVALID_CREDENTIALS_MESSAGE);
        assertThat(wrongUnknownBody).isEqualTo(wrongExistingBody);
        assertThat(wrongDisabledBody).isEqualTo(wrongExistingBody);
        assertThat(lockedRightPassBody).isEqualTo(wrongExistingBody);
    }

    @Test
    void forcedChange_blocksNormalEndpointsUntilPasswordIsChanged() throws Exception {
        UserService.NewAccount created = userService.createAccount(
                "t-force", "force@school.edu", "Forced Teacher", Role.TEACHER);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "t-force", "password", created.temporaryPassword()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andReturn();
        String tempToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        for (String blockedPath : List.of(
                "/api/v1/students",
                "/api/v1/notices",
                "/api/v1/dashboard/teacher",
                "/api/v1/notifications")) {
            mockMvc.perform(get(blockedPath).header("Authorization", "Bearer " + tempToken))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value(AccountStateFilter.MUST_CHANGE_PASSWORD_MESSAGE));
        }

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", created.temporaryPassword(),
                                "newPassword", "StrongNew#2026"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notices").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isOk());
    }

    @Test
    void disabledToken_isRejectedImmediatelyWith401() throws Exception {
        mockMvc.perform(get("/api/v1/notices")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/users/{id}/status", studentAUser.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(get("/api/v1/notices")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(AuthService.ACCOUNT_DISABLED_MESSAGE));
    }

    @Test
    void emptyAndIncompletePublish_return422AndKeepExamInDraft() throws Exception {
        // Year with only an empty-subject exam (classA has subjects, draftExam has 0 marks)
        mockMvc.perform(post("/api/v1/exams/{id}/publish", draftExam.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(containsString("Cannot publish results")));

        Exam stillDraft = examRepository.findById(draftExam.getId()).orElseThrow();
        assertThat(stillDraft.getStatus()).isEqualTo(ExamStatus.DRAFT);
        assertThat(stillDraft.getPublishedAt()).isNull();

        // Academic year with no active students / no assigned subjects -> empty publish 422
        AcademicYear emptyYear = academicYearRepository.save(
                new AcademicYear("2029", today.plusYears(3), today.plusYears(4)));
        Exam emptyExam = examRepository.save(
                new Exam(emptyYear, "Empty Exam", today.plusYears(3).plusDays(5), today.plusYears(3).plusDays(6)));

        mockMvc.perform(post("/api/v1/exams/{id}/publish", emptyExam.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(containsString("no active students with assigned subjects")));

        Exam emptyStillDraft = examRepository.findById(emptyExam.getId()).orElseThrow();
        assertThat(emptyStillDraft.getStatus()).isEqualTo(ExamStatus.DRAFT);
    }

    @Test
    void badSortField_returns400ProblemJsonAcrossEveryPaginatedEndpoint() throws Exception {
        for (String endpoint : List.of(
                "/api/v1/users",
                "/api/v1/audit-logs",
                "/api/v1/students",
                "/api/v1/teachers",
                "/api/v1/fees/invoices",
                "/api/v1/notices",
                "/api/v1/notifications")) {
            mockMvc.perform(get(endpoint)
                            .param("sort", "nonExistentSecretField,asc")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.requestId").isNotEmpty());
        }

        // Also verify a teacher with zero assigned classes gets 400 (never 200 or 500) on bad sort
        AppUser zeroClassTeacher = appUserRepository.save(new AppUser(
                "t-empty", "tempty@school.edu", passwordEncoder.encode("TeacherPass#3"), "Empty Teacher", Role.TEACHER));
        String zeroClassToken = jwtService.generateAccessToken(zeroClassTeacher);
        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "passwordHash,asc")
                        .header("Authorization", "Bearer " + zeroClassToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid sort field: passwordHash"));
    }

    @Test
    void noRegistrationEndpoint_rejectsAnonymousAndAllRoles() throws Exception {
        String body = "{\"username\":\"attacker\",\"email\":\"a@school.edu\",\"password\":\"Secret123!\"}";
        long countBefore = appUserRepository.count();

        for (String path : List.of("/api/v1/auth/register", "/api/v1/register")) {
            mockMvc.perform(post(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

            for (String token : List.of(adminToken, assignedTeacherToken, studentAToken)) {
                mockMvc.perform(post(path)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().is(not(200)))
                        .andExpect(status().is(not(201)))
                        .andExpect(status().is4xxClientError())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            }
        }

        assertThat(appUserRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void prometheusEndpoint_remainsClosedWithoutCredentials() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Basic")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").isNotEmpty());

        mockMvc.perform(get("/actuator/prometheus").with(httpBasic("prometheus", "secret")))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private Student createStudent(
            String admissionNo,
            String firstName,
            String lastName,
            AppUser user,
            SchoolClass schoolClass,
            int rollNo
    ) {
        Student student = new Student(admissionNo);
        student.setUser(user);
        student.setFirstName(firstName);
        student.setLastName(lastName);
        student.setGender(Gender.FEMALE);
        student.setDateOfBirth(LocalDate.of(2012, 5, 10));
        student.setEmail(user.getEmail());
        student.setPhone("+8801700000010");
        student.setGuardianName("Guardian " + firstName);
        student.setGuardianPhone("+8801700000011");
        student.setGuardianRelation("Mother");
        student.setSchoolClass(schoolClass);
        student.setRollNo(rollNo);
        student.setStatus(StudentStatus.ACTIVE);
        student.setAdmissionDate(today.minusMonths(2));
        return studentRepository.save(student);
    }

    private Cookie loginAndGetCookie(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("refresh_token");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private Cookie refreshAndGetCookie(Cookie cookie) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie rotated = result.getResponse().getCookie("refresh_token");
        assertThat(rotated).isNotNull();
        return rotated;
    }

    private String performLoginExpecting401Detail(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("detail").asText();
    }
}

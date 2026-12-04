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
import com.school.auth.RefreshTokenService;
import com.school.exam.Exam;
import com.school.exam.ExamRepository;
import com.school.exam.Mark;
import com.school.exam.MarkRepository;
import com.school.fee.FeeInvoice;
import com.school.fee.FeeInvoiceRepository;
import com.school.fee.Payment;
import com.school.fee.PaymentMethod;
import com.school.fee.PaymentRepository;
import com.school.notice.Notice;
import com.school.notice.NoticeAudience;
import com.school.notice.NoticeRepository;
import com.school.notification.Notification;
import com.school.notification.NotificationRepository;
import com.school.student.Gender;
import com.school.student.Student;
import com.school.student.StudentRepository;
import com.school.student.StudentStatus;
import com.school.teacher.Teacher;
import com.school.teacher.TeacherRepository;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end RBAC verification across all 4 actors (anonymous, ADMIN, TEACHER, STUDENT)
 * and a completeness-checked MockMvc matrix over every mapped endpoint.
 */
class RbacIntegrationTest extends IntegrationTestBase {

    private enum Actor {
        ANONYMOUS, ADMIN, TEACHER, STUDENT
    }

    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private RefreshTokenService refreshTokenService;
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
    private NoticeRepository noticeRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;
    @Autowired
    private Clock clock;

    private AppUser adminUser;
    private AppUser teacherUser;
    private AppUser studentUser;
    private AppUser disposableUser;

    private String adminToken;
    private String teacherToken;
    private String studentToken;

    private AcademicYear currentYear;
    private AcademicYear disposableYear;
    private Subject mathSubject;
    private Subject disposableSubject;
    private Subject removableSubject;
    private Teacher teacher;
    private SchoolClass classA;
    private SchoolClass disposableClass;
    private Student studentA;
    private Exam publishedExam;
    private Exam draftExam;
    private Exam disposableExam;
    private FeeInvoice invoiceA;
    private FeeInvoice disposableInvoice;
    private FeeInvoice selfPayInvoice;
    private Notice noticeAll;
    private Notice disposableNotice;
    private Notification adminNotification;
    private Notification teacherNotification;
    private Notification studentNotification;

    private LocalDate today;

    @BeforeEach
    void setUpFixtures() {
        today = LocalDate.now(clock);
        Instant now = clock.instant();

        adminUser = appUserRepository.save(new AppUser(
                "admin", "admin@school.edu", passwordEncoder.encode("AdminPass#1"), "Nasima Akter", Role.ADMIN));
        teacherUser = appUserRepository.save(new AppUser(
                "t-1001", "ayesha@school.edu", passwordEncoder.encode("TeacherPass#1"), "Ayesha Rahman", Role.TEACHER));
        studentUser = appUserRepository.save(new AppUser(
                "adm-2026-001", "amina@school.edu", passwordEncoder.encode("StudentPass#1"), "Amina Islam", Role.STUDENT));
        disposableUser = appUserRepository.save(new AppUser(
                "temp-user", "temp@school.edu", passwordEncoder.encode("TempPass#1"), "Temp User", Role.STUDENT));
        disposableUser.setFailedLoginAttempts(5);
        disposableUser.setLockedUntil(now.plusSeconds(600));
        disposableUser = appUserRepository.save(disposableUser);

        adminToken = jwtService.generateAccessToken(adminUser);
        teacherToken = jwtService.generateAccessToken(teacherUser);
        studentToken = jwtService.generateAccessToken(studentUser);

        currentYear = new AcademicYear("2026", today.minusMonths(3), today.plusMonths(6));
        currentYear.setCurrent(true);
        currentYear = academicYearRepository.save(currentYear);

        disposableYear = academicYearRepository.save(
                new AcademicYear("2027", today.plusYears(1), today.plusYears(2)));

        mathSubject = subjectRepository.save(new Subject("MATH", "Mathematics", 100, 33));
        disposableSubject = subjectRepository.save(new Subject("ART", "Fine Arts", 50, 17));
        removableSubject = subjectRepository.save(new Subject("SCI", "General Science", 100, 33));

        teacher = teacherRepository.save(new Teacher(
                teacherUser, "T-1001", "Ayesha", "Rahman", "ayesha@school.edu",
                "+8801711111111", "Senior Teacher", today.minusYears(1)));

        classA = schoolClassRepository.save(new SchoolClass(currentYear, "Class 9", "A", "101", 40, teacher));
        disposableClass = schoolClassRepository.save(new SchoolClass(currentYear, "Class 10", "B", "202", 40, null));

        classSubjectRepository.save(new ClassSubject(classA, mathSubject, teacher));
        classSubjectRepository.save(new ClassSubject(disposableClass, removableSubject, teacher));

        studentA = new Student("ADM-2026-001");
        studentA.setUser(studentUser);
        studentA.setFirstName("Amina");
        studentA.setLastName("Islam");
        studentA.setGender(Gender.FEMALE);
        studentA.setDateOfBirth(LocalDate.of(2012, 5, 10));
        studentA.setEmail("amina@school.edu");
        studentA.setPhone("+8801700000001");
        studentA.setGuardianName("Parent Amina");
        studentA.setGuardianPhone("+8801700000002");
        studentA.setGuardianRelation("Mother");
        studentA.setSchoolClass(classA);
        studentA.setRollNo(1);
        studentA.setStatus(StudentStatus.ACTIVE);
        studentA.setAdmissionDate(today.minusMonths(2));
        studentA = studentRepository.save(studentA);

        publishedExam = new Exam(currentYear, "Midterm 2026", today.minusDays(20), today.minusDays(15));
        publishedExam.publish(now);
        publishedExam = examRepository.save(publishedExam);
        markRepository.save(new Mark(publishedExam, studentA, mathSubject, new BigDecimal("85.00"), false));

        draftExam = examRepository.save(new Exam(currentYear, "Final 2026", today.minusDays(5), today.minusDays(1)));
        markRepository.save(new Mark(draftExam, studentA, mathSubject, new BigDecimal("90.00"), false));

        disposableExam = examRepository.save(new Exam(currentYear, "Quiz 2026", today.plusDays(5), today.plusDays(7)));

        invoiceA = feeInvoiceRepository.save(new FeeInvoice(
                "INV-202612-RBAC01", studentA, "Tuition Fee",
                new BigDecimal("1000.00"), BigDecimal.ZERO, today.plusDays(10)));
        disposableInvoice = feeInvoiceRepository.save(new FeeInvoice(
                "INV-202612-RBAC02", studentA, "Lab Fee",
                new BigDecimal("500.00"), BigDecimal.ZERO, today.plusDays(10)));
        selfPayInvoice = feeInvoiceRepository.save(new FeeInvoice(
                "INV-202612-RBAC03", studentA, "Library Fee",
                new BigDecimal("300.00"), BigDecimal.ZERO, today.plusDays(10)));

        paymentRepository.save(new Payment(
                invoiceA, new BigDecimal("100.00"), PaymentMethod.CASH,
                "CASH-RBAC-1", "rbac-seed-payment-1", now));

        noticeAll = noticeRepository.save(new Notice("School Reopening", "Welcome back", NoticeAudience.ALL, true, now));
        disposableNotice = noticeRepository.save(new Notice("Temp Notice", "Disposable", NoticeAudience.ALL, false, now));

        adminNotification = notificationRepository.save(new Notification(adminUser, "Admin Alert", "Msg", "/", now));
        teacherNotification = notificationRepository.save(new Notification(teacherUser, "Teacher Alert", "Msg", "/", now));
        studentNotification = notificationRepository.save(new Notification(studentUser, "Student Alert", "Msg", "/", now));
    }

    // ---------- Required named RBAC tests ----------

    @Test
    void admin_canCreateSubject() throws Exception {
        mockMvc.perform(request(HttpMethod.POST, "/api/v1/subjects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "PHY", "name", "Physics", "fullMarks", 100, "passMarks", 33))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("PHY"));
    }

    @Test
    void teacher_cannotCreateSubject() throws Exception {
        mockMvc.perform(request(HttpMethod.POST, "/api/v1/subjects")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "PHY", "name", "Physics", "fullMarks", 100, "passMarks", 33))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void student_cannotListStudents() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/v1/students")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void teacher_canListStudents() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/v1/students")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].admissionNo").value("ADM-2026-001"));
    }

    @Test
    void onlyAdmin_canManageUsers() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/users")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/users")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(request(HttpMethod.POST, "/api/v1/users/{id}/reset-password", disposableUser.getId())
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(request(HttpMethod.POST, "/api/v1/users/{id}/reset-password", disposableUser.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(request(HttpMethod.POST, "/api/v1/users/{id}/reset-password", disposableUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporaryPassword").isNotEmpty());
    }

    @Test
    void student_cannotOpenAdminDashboard() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/v1/dashboard/admin")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void healthAndApiDocs_arePublic() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(request(HttpMethod.GET, "/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(request(HttpMethod.GET, "/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    void auditLog_isAdminOnly() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/v1/audit-logs"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(request(HttpMethod.GET, "/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    // ---------- Table-driven MockMvc matrix over EVERY endpoint x 4 actors ----------

    @Test
    void rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent() throws Exception {
        List<EndpointCase> matrix = buildMatrix();

        // Fail immediately if any /api/** controller mapping in the codebase is missing from the matrix.
        Set<String> coveredRoutes = new LinkedHashSet<>();
        for (EndpointCase row : matrix) {
            if (row.routePattern().startsWith("/api/")) {
                coveredRoutes.add(row.method().name() + " " + row.routePattern());
            }
        }
        Set<String> mappedApiRoutes = discoverApiRoutes();
        assertThat(coveredRoutes)
                .as("Every mapped /api/** controller endpoint must be covered in the RBAC matrix")
                .containsAll(mappedApiRoutes);

        for (EndpointCase row : matrix) {
            for (Actor actor : Actor.values()) {
                int expectedStatus = row.expectedStatus(actor);
                MockHttpServletRequestBuilder req = row.requestBuilder().apply(actor);
                switch (actor) {
                    case ADMIN -> req.header("Authorization", "Bearer " + adminToken);
                    case TEACHER -> req.header("Authorization", "Bearer " + teacherToken);
                    case STUDENT -> req.header("Authorization", "Bearer " + studentToken);
                    case ANONYMOUS -> {
                    }
                }

                var actions = mockMvc.perform(req)
                        .andExpect(result -> assertThat(result.getResponse().getStatus())
                                .as("Expected HTTP %d for %s %s as %s",
                                        expectedStatus, row.method(), row.routePattern(), actor)
                                .isEqualTo(expectedStatus));

                if (expectedStatus == 401 || expectedStatus == 403) {
                    actions.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                            .andExpect(jsonPath("$.requestId").isNotEmpty());
                }
            }
        }
    }

    private Set<String> discoverApiRoutes() {
        Set<String> discovered = new LinkedHashSet<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            Set<String> patterns = info.getPatternValues();
            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
            for (String pattern : patterns) {
                if (!pattern.startsWith("/api/")) {
                    continue;
                }
                for (RequestMethod method : methods) {
                    discovered.add(method.name() + " " + pattern);
                }
            }
        }
        return discovered;
    }

    private List<EndpointCase> buildMatrix() {
        List<EndpointCase> cases = new ArrayList<>();

        // Academic years
        cases.add(simple(HttpMethod.GET, "/api/v1/academic-years", 401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/academic-years/current", 401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/academic-years/{id}",
                () -> "/api/v1/academic-years/" + currentYear.getId(), 401, 200, 200, 200));
        cases.add(withJson(HttpMethod.POST, "/api/v1/academic-years",
                () -> json(Map.of(
                        "name", "2028",
                        "startDate", today.plusYears(2).toString(),
                        "endDate", today.plusYears(3).toString())),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/academic-years/{id}",
                () -> "/api/v1/academic-years/" + disposableYear.getId(),
                () -> json(Map.of(
                        "name", "2027-Updated",
                        "startDate", disposableYear.getStartDate().toString(),
                        "endDate", disposableYear.getEndDate().toString())),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.POST, "/api/v1/academic-years/{id}/activate",
                () -> "/api/v1/academic-years/" + currentYear.getId() + "/activate", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/academic-years/{id}",
                () -> "/api/v1/academic-years/" + disposableYear.getId(), 401, 204, 403, 403));

        // Subjects
        cases.add(simple(HttpMethod.GET, "/api/v1/subjects", 401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/subjects/{id}",
                () -> "/api/v1/subjects/" + mathSubject.getId(), 401, 200, 200, 200));
        cases.add(withJson(HttpMethod.POST, "/api/v1/subjects",
                () -> json(Map.of("code", "BIO", "name", "Biology", "fullMarks", 100, "passMarks", 33)),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/subjects/{id}",
                () -> "/api/v1/subjects/" + disposableSubject.getId(),
                () -> json(Map.of("code", "ART", "name", "Fine Arts II", "fullMarks", 50, "passMarks", 17)),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/subjects/{id}",
                () -> "/api/v1/subjects/" + disposableSubject.getId(), 401, 204, 403, 403));

        // Classes & class subjects & roster
        cases.add(simple(HttpMethod.GET, "/api/v1/classes", 401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/classes/{id}",
                () -> "/api/v1/classes/" + classA.getId(), 401, 200, 200, 403));
        cases.add(withJson(HttpMethod.POST, "/api/v1/classes",
                () -> json(Map.of(
                        "academicYearId", currentYear.getId(),
                        "name", "Class 8",
                        "section", "C",
                        "room", "301",
                        "capacity", 35)),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/classes/{id}",
                () -> "/api/v1/classes/" + disposableClass.getId(),
                () -> json(Map.of(
                        "academicYearId", currentYear.getId(),
                        "name", "Class 10",
                        "section", "B",
                        "room", "205",
                        "capacity", 45)),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/classes/{id}/subjects",
                () -> "/api/v1/classes/" + classA.getId() + "/subjects", 401, 200, 200, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/classes/{id}/subjects",
                () -> "/api/v1/classes/" + disposableClass.getId() + "/subjects",
                () -> json(Map.of("subjectId", removableSubject.getId(), "teacherId", teacher.getId())),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/classes/{id}/subjects/{subjectId}",
                () -> "/api/v1/classes/" + disposableClass.getId() + "/subjects/" + removableSubject.getId(),
                401, 204, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/classes/{id}",
                () -> "/api/v1/classes/" + disposableClass.getId(), 401, 204, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/classes/{id}/students",
                () -> "/api/v1/classes/" + classA.getId() + "/students", 401, 200, 200, 403));

        // Students
        cases.add(simple(HttpMethod.GET, "/api/v1/students", 401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/students/export", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/students/{id}",
                () -> "/api/v1/students/" + studentA.getId(), 401, 200, 200, 200));
        cases.add(withJson(HttpMethod.POST, "/api/v1/students",
                () -> json(Map.ofEntries(
                        Map.entry("admissionNo", "ADM-2026-901"),
                        Map.entry("firstName", "Tariq"),
                        Map.entry("lastName", "Hasan"),
                        Map.entry("gender", "MALE"),
                        Map.entry("dateOfBirth", "2012-03-14"),
                        Map.entry("email", "tariq@school.edu"),
                        Map.entry("phone", "+8801711112222"),
                        Map.entry("guardianName", "Hasan Ali"),
                        Map.entry("guardianPhone", "+8801711112223"),
                        Map.entry("guardianRelation", "Father"),
                        Map.entry("admissionDate", today.toString()),
                        Map.entry("createAccount", false))),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/students/{id}",
                () -> "/api/v1/students/" + studentA.getId(),
                () -> json(Map.ofEntries(
                        Map.entry("admissionNo", "ADM-2026-001"),
                        Map.entry("firstName", "Amina"),
                        Map.entry("lastName", "Islam"),
                        Map.entry("gender", "FEMALE"),
                        Map.entry("dateOfBirth", "2012-05-10"),
                        Map.entry("email", "amina@school.edu"),
                        Map.entry("phone", "+8801700000001"),
                        Map.entry("guardianName", "Parent Amina"),
                        Map.entry("guardianPhone", "+8801700000002"),
                        Map.entry("guardianRelation", "Mother"),
                        Map.entry("classId", classA.getId()),
                        Map.entry("rollNo", 1),
                        Map.entry("admissionDate", studentA.getAdmissionDate().toString()),
                        Map.entry("createAccount", false))),
                401, 200, 403, 403));
        cases.add(withJson(HttpMethod.PATCH, "/api/v1/students/{id}/status",
                () -> "/api/v1/students/" + studentA.getId() + "/status",
                () -> json(Map.of("status", "ACTIVE")),
                401, 200, 403, 403));

        // Teachers
        cases.add(simple(HttpMethod.GET, "/api/v1/teachers", 401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/teachers/me/teaching-load", 401, 403, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/teachers/{id}/teaching-load",
                () -> "/api/v1/teachers/" + teacher.getId() + "/teaching-load", 401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/teachers/{id}",
                () -> "/api/v1/teachers/" + teacher.getId(), 401, 200, 200, 403));
        cases.add(withJson(HttpMethod.POST, "/api/v1/teachers",
                () -> json(Map.of(
                        "employeeNo", "T-9001",
                        "firstName", "Kamal",
                        "lastName", "Uddin",
                        "email", "kamal@school.edu",
                        "phone", "+8801722223333",
                        "designation", "Lecturer",
                        "joiningDate", today.toString())),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/teachers/{id}",
                () -> "/api/v1/teachers/" + teacher.getId(),
                () -> json(Map.of(
                        "employeeNo", "T-1001",
                        "firstName", "Ayesha",
                        "lastName", "Rahman",
                        "email", "ayesha@school.edu",
                        "phone", "+8801711111111",
                        "designation", "Senior Teacher",
                        "joiningDate", teacher.getJoiningDate().toString())),
                401, 200, 403, 403));
        cases.add(withJson(HttpMethod.PATCH, "/api/v1/teachers/{id}/status",
                () -> "/api/v1/teachers/" + teacher.getId() + "/status",
                () -> json(Map.of("status", "ACTIVE")),
                401, 200, 403, 403));

        // Users
        cases.add(simple(HttpMethod.GET, "/api/v1/users", 401, 200, 403, 403));
        cases.add(withJson(HttpMethod.PATCH, "/api/v1/users/{id}/status",
                () -> "/api/v1/users/" + disposableUser.getId() + "/status",
                () -> json(Map.of("enabled", true)),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.POST, "/api/v1/users/{id}/unlock",
                () -> "/api/v1/users/" + disposableUser.getId() + "/unlock", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.POST, "/api/v1/users/{id}/reset-password",
                () -> "/api/v1/users/" + disposableUser.getId() + "/reset-password", 401, 200, 403, 403));

        // Attendance
        cases.add(simple(HttpMethod.GET, "/api/v1/attendance/sheet",
                () -> "/api/v1/attendance/sheet?classId=" + classA.getId() + "&date=" + today,
                401, 200, 200, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/attendance/sheet",
                () -> "/api/v1/attendance/sheet",
                () -> json(Map.of(
                        "classId", classA.getId(),
                        "date", today.toString(),
                        "entries", List.of(Map.of("studentId", studentA.getId(), "status", "PRESENT")))),
                401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/attendance/report",
                () -> "/api/v1/attendance/report?classId=" + classA.getId()
                        + "&from=" + today.minusDays(7) + "&to=" + today,
                401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/attendance/students/{studentId}",
                () -> "/api/v1/attendance/students/" + studentA.getId()
                        + "?from=" + today.minusDays(7) + "&to=" + today,
                401, 200, 200, 200));

        // Exams, Marks, Results, Report cards
        cases.add(simple(HttpMethod.GET, "/api/v1/exams", 401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/exams/{id}",
                () -> "/api/v1/exams/" + publishedExam.getId(), 401, 200, 200, 403));
        cases.add(withJson(HttpMethod.POST, "/api/v1/exams",
                () -> json(Map.of(
                        "academicYearId", currentYear.getId(),
                        "name", "Unit Test 2026",
                        "startDate", today.plusDays(10).toString(),
                        "endDate", today.plusDays(12).toString())),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/exams/{id}",
                () -> "/api/v1/exams/" + disposableExam.getId(),
                () -> json(Map.of(
                        "academicYearId", currentYear.getId(),
                        "name", "Quiz 2026 Updated",
                        "startDate", disposableExam.getStartDate().toString(),
                        "endDate", disposableExam.getEndDate().toString())),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/exams/{id}/marks",
                () -> "/api/v1/exams/" + draftExam.getId() + "/marks?classId=" + classA.getId()
                        + "&subjectId=" + mathSubject.getId(),
                401, 200, 200, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/exams/{id}/marks",
                () -> "/api/v1/exams/" + draftExam.getId() + "/marks",
                () -> json(Map.of(
                        "classId", classA.getId(),
                        "subjectId", mathSubject.getId(),
                        "entries", List.of(Map.of(
                                "studentId", studentA.getId(),
                                "marksObtained", 90,
                                "absent", false)))),
                401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/exams/{id}/results",
                () -> "/api/v1/exams/" + publishedExam.getId() + "/results?classId=" + classA.getId(),
                401, 200, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/exams/{id}/students/{studentId}/report-card",
                () -> "/api/v1/exams/" + publishedExam.getId() + "/students/" + studentA.getId()
                        + "/report-card?format=PDF",
                401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/me/results", 401, 403, 403, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/me/results/{examId}",
                () -> "/api/v1/me/results/" + publishedExam.getId(), 401, 403, 403, 200));
        cases.add(simple(HttpMethod.POST, "/api/v1/exams/{id}/publish",
                () -> "/api/v1/exams/" + draftExam.getId() + "/publish", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.POST, "/api/v1/exams/{id}/unpublish",
                () -> "/api/v1/exams/" + draftExam.getId() + "/unpublish", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/exams/{id}",
                () -> "/api/v1/exams/" + disposableExam.getId(), 401, 204, 403, 403));

        // Fees & payments (teacher has zero fee access)
        cases.add(simple(HttpMethod.GET, "/api/v1/fees/invoices", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/fees/invoices/{id}",
                () -> "/api/v1/fees/invoices/" + invoiceA.getId(), 401, 200, 403, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/fees/students/{studentId}/invoices",
                () -> "/api/v1/fees/students/" + studentA.getId() + "/invoices", 401, 200, 403, 200));
        cases.add(withJson(HttpMethod.POST, "/api/v1/fees/invoices",
                () -> json(Map.of(
                        "studentId", studentA.getId(),
                        "title", "Exam Fee",
                        "amount", "250.00",
                        "discount", "0.00",
                        "dueDate", today.plusDays(14).toString())),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.POST, "/api/v1/fees/invoices/bulk",
                () -> "/api/v1/fees/invoices/bulk",
                () -> json(Map.of(
                        "classId", classA.getId(),
                        "title", "Sports Fee",
                        "amount", "150.00",
                        "dueDate", today.plusDays(14).toString())),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.POST, "/api/v1/fees/invoices/{id}/cancel",
                () -> "/api/v1/fees/invoices/" + disposableInvoice.getId() + "/cancel", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/fees/summary", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/fees/invoices/{id}/payments",
                () -> "/api/v1/fees/invoices/" + invoiceA.getId() + "/payments", 401, 200, 403, 200));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/fees/invoices/{id}/payments",
                actor -> request(HttpMethod.POST, "/api/v1/fees/invoices/" + invoiceA.getId() + "/payments")
                        .header("Idempotency-Key", "matrix-admin-pay-" + actor.name())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "50.00", "method", "CASH"))),
                401, 201, 403, 403));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/me/invoices/{invoiceId}/pay",
                actor -> request(HttpMethod.POST, "/api/v1/me/invoices/" + selfPayInvoice.getId() + "/pay")
                        .header("Idempotency-Key", "matrix-self-pay-" + actor.name())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "100.00"))),
                401, 403, 403, 201));

        // Notices
        cases.add(simple(HttpMethod.GET, "/api/v1/notices", 401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/notices/{id}",
                () -> "/api/v1/notices/" + noticeAll.getId(), 401, 200, 200, 200));
        cases.add(withJson(HttpMethod.POST, "/api/v1/notices",
                () -> json(Map.of("title", "Notice", "body", "Body", "audience", "ALL", "pinned", false)),
                401, 201, 403, 403));
        cases.add(withJson(HttpMethod.PUT, "/api/v1/notices/{id}",
                () -> "/api/v1/notices/" + disposableNotice.getId(),
                () -> json(Map.of("title", "Updated", "body", "Updated body", "audience", "ALL", "pinned", false)),
                401, 200, 403, 403));
        cases.add(simple(HttpMethod.DELETE, "/api/v1/notices/{id}",
                () -> "/api/v1/notices/" + disposableNotice.getId(), 401, 204, 403, 403));

        // Notifications
        cases.add(simple(HttpMethod.GET, "/api/v1/notifications", 401, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/notifications/unread-count", 401, 200, 200, 200));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/notifications/{id}/read",
                actor -> {
                    Long targetId = switch (actor) {
                        case ADMIN -> adminNotification.getId();
                        case TEACHER -> teacherNotification.getId();
                        case STUDENT, ANONYMOUS -> studentNotification.getId();
                    };
                    return request(HttpMethod.POST, "/api/v1/notifications/" + targetId + "/read");
                },
                401, 204, 204, 204));
        cases.add(simple(HttpMethod.POST, "/api/v1/notifications/read-all", 401, 204, 204, 204));

        // Dashboards & Audit
        cases.add(simple(HttpMethod.GET, "/api/v1/dashboard/admin", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/dashboard/teacher", 401, 403, 200, 403));
        cases.add(simple(HttpMethod.GET, "/api/v1/dashboard/student", 401, 403, 403, 200));
        cases.add(simple(HttpMethod.GET, "/api/v1/audit-logs", 401, 200, 403, 403));

        // Auth
        cases.add(simple(HttpMethod.GET, "/api/v1/auth/me", 401, 200, 200, 200));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/auth/login",
                actor -> request(HttpMethod.POST, "/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "admin", "password", "AdminPass#1"))),
                200, 200, 200, 200));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/auth/refresh",
                actor -> request(HttpMethod.POST, "/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh_token", refreshTokenService.issue(adminUser))),
                200, 200, 200, 200));
        cases.add(simple(HttpMethod.POST, "/api/v1/auth/logout", 204, 204, 204, 204));
        cases.add(new EndpointCase(
                HttpMethod.POST,
                "/api/v1/auth/change-password",
                actor -> {
                    String currentPass = switch (actor) {
                        case ADMIN -> "AdminPass#1";
                        case TEACHER -> "TeacherPass#1";
                        case STUDENT, ANONYMOUS -> "StudentPass#1";
                    };
                    return request(HttpMethod.POST, "/api/v1/auth/change-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "currentPassword", currentPass,
                                    "newPassword", "MatrixNewPass#1")));
                },
                401, 204, 204, 204));

        // Public & monitoring endpoints
        cases.add(simple(HttpMethod.GET, "/actuator/health", 200, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/actuator/health/readiness", 200, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/actuator/info", 200, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/v3/api-docs", 200, 200, 200, 200));
        cases.add(simple(HttpMethod.GET, "/actuator/metrics", 401, 200, 403, 403));
        cases.add(simple(HttpMethod.GET, "/actuator/prometheus", 401, 401, 401, 401));

        return cases;
    }

    private EndpointCase simple(HttpMethod method, String pattern, int anon, int admin, int teacher, int student) {
        return simple(method, pattern, () -> pattern, anon, admin, teacher, student);
    }

    private EndpointCase simple(
            HttpMethod method,
            String pattern,
            Supplier<String> urlSupplier,
            int anon,
            int admin,
            int teacher,
            int student
    ) {
        return new EndpointCase(
                method,
                pattern,
                actor -> request(method, urlSupplier.get()),
                anon, admin, teacher, student
        );
    }

    private EndpointCase withJson(
            HttpMethod method,
            String pattern,
            Supplier<String> bodySupplier,
            int anon,
            int admin,
            int teacher,
            int student
    ) {
        return withJson(method, pattern, () -> pattern, bodySupplier, anon, admin, teacher, student);
    }

    private EndpointCase withJson(
            HttpMethod method,
            String pattern,
            Supplier<String> urlSupplier,
            Supplier<String> bodySupplier,
            int anon,
            int admin,
            int teacher,
            int student
    ) {
        return new EndpointCase(
                method,
                pattern,
                actor -> request(method, urlSupplier.get())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodySupplier.get()),
                anon, admin, teacher, student
        );
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize JSON", ex);
        }
    }

    private record EndpointCase(
            HttpMethod method,
            String routePattern,
            java.util.function.Function<Actor, MockHttpServletRequestBuilder> requestBuilder,
            int anonStatus,
            int adminStatus,
            int teacherStatus,
            int studentStatus
    ) {
        int expectedStatus(Actor actor) {
            return switch (actor) {
                case ANONYMOUS -> anonStatus;
                case ADMIN -> adminStatus;
                case TEACHER -> teacherStatus;
                case STUDENT -> studentStatus;
            };
        }
    }
}

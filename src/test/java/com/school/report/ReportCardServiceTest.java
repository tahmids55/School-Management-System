package com.school.report;

import com.school.academic.AcademicYear;
import com.school.academic.SchoolClass;
import com.school.academic.SchoolClassRepository;
import com.school.common.exception.ForbiddenException;
import com.school.exam.Exam;
import com.school.exam.ExamDtos.ClassResult;
import com.school.exam.ExamDtos.StudentResultRow;
import com.school.exam.ExamDtos.SubjectResult;
import com.school.exam.ExamRepository;
import com.school.exam.ExamStatus;
import com.school.exam.ResultService;
import com.school.report.ReportCardService.RenderedReport;
import com.school.security.StudentAccessGuard;
import com.school.student.Student;
import com.school.student.StudentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportCardServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-27T09:00:00Z");

    @Mock
    private ExamRepository examRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private SchoolClassRepository schoolClassRepository;
    @Mock
    private ResultService resultService;
    @Mock
    private StudentAccessGuard studentAccessGuard;

    private ReportCardService service;
    private SchoolClass class9A;
    private Exam exam;
    private Student student;

    @BeforeEach
    void setUp() {
        service = new ReportCardService(
                examRepository, studentRepository, schoolClassRepository, resultService,
                studentAccessGuard, new ReportRendererFactory(),
                Clock.fixed(FIXED_NOW, ZoneId.of("Asia/Dhaka")), "Greenfield High School"
        );
        AcademicYear year = new AcademicYear("2026", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        ReflectionTestUtils.setField(year, "id", 1L);
        class9A = new SchoolClass(year, "Class 9", "A", "101", 40);
        ReflectionTestUtils.setField(class9A, "id", 10L);
        exam = new Exam(year, "Annual Exam", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10));
        ReflectionTestUtils.setField(exam, "id", 20L);
        student = new Student("ADM-2026-001");
        ReflectionTestUtils.setField(student, "id", 30L);
        student.setFirstName("Amina");
        student.setLastName("Islam");
        student.setRollNo(1);
        student.setSchoolClass(class9A);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generate_studentOnDraftExam_throws403() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student", "n/a", List.of(new SimpleGrantedAuthority("ROLE_STUDENT")))
        );
        when(examRepository.findByIdWithAcademicYear(20L)).thenReturn(Optional.of(exam));
        when(studentRepository.findByIdWithClassAndUser(30L)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> service.generate(20L, 30L, ReportFormat.PDF))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(ReportCardService.EXAM_NOT_PUBLISHED_MESSAGE);
    }

    @Test
    void generate_rendersPdfAndCsvWithAbsentAsAb() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );
        exam.publish(FIXED_NOW);
        when(examRepository.findByIdWithAcademicYear(20L)).thenReturn(Optional.of(exam));
        when(studentRepository.findByIdWithClassAndUser(30L)).thenReturn(Optional.of(student));
        when(schoolClassRepository.findByIdWithYear(10L)).thenReturn(Optional.of(class9A));

        StudentResultRow row = new StudentResultRow(
                30L, 1, "ADM-2026-001", "Amina Islam",
                new BigDecimal("88"), 200, new BigDecimal("44.00"),
                new BigDecimal("0.00"), "F", false, null,
                List.of(
                        new SubjectResult(1L, "MATH", "Mathematics", 100, 33, new BigDecimal("88"), false, "A+", new BigDecimal("5.00"), true),
                        new SubjectResult(2L, "ENG", "English", 100, 33, null, true, "F", new BigDecimal("0.00"), false)
                )
        );
        when(resultService.computeClassResult(exam, class9A)).thenReturn(new ClassResult(
                20L, "Annual Exam", ExamStatus.PUBLISHED, 10L, "Class 9 - A",
                "GPA 5.0 (Bangladesh)", 0, 1, List.of(row)
        ));

        RenderedReport csv = service.generate(20L, 30L, ReportFormat.CSV);
        assertThat(new String(csv.content(), StandardCharsets.UTF_8)).contains("\"ENG\",\"English\",\"100\",\"AB\"");

        RenderedReport pdf = service.generate(20L, 30L, ReportFormat.PDF);
        assertThat(new String(pdf.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}

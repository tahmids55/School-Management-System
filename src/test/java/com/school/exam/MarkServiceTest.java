package com.school.exam;

import com.school.academic.AcademicYear;
import com.school.academic.ClassSubject;
import com.school.academic.ClassSubjectRepository;
import com.school.academic.SchoolClass;
import com.school.academic.SchoolClassRepository;
import com.school.academic.Subject;
import com.school.audit.AuditService;
import com.school.common.exception.BusinessRuleException;
import com.school.exam.ExamDtos.MarkEntry;
import com.school.exam.ExamDtos.MarkSheet;
import com.school.exam.ExamDtos.MarkSheetRequest;
import com.school.security.AccessGuard;
import com.school.student.Student;
import com.school.student.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarkServiceTest {

    @Mock
    private ExamRepository examRepository;
    @Mock
    private SchoolClassRepository schoolClassRepository;
    @Mock
    private ClassSubjectRepository classSubjectRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private MarkRepository markRepository;
    @Mock
    private AccessGuard accessGuard;
    @Mock
    private AuditService auditService;

    private MarkService markService;
    private SchoolClass class9A;
    private Subject math;
    private Exam draftExam;
    private Student student1;
    private Student student2;

    @BeforeEach
    void setUp() {
        markService = new MarkService(
                examRepository, schoolClassRepository, classSubjectRepository,
                studentRepository, markRepository, accessGuard, auditService
        );
        AcademicYear year = new AcademicYear("2026", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        ReflectionTestUtils.setField(year, "id", 1L);
        class9A = new SchoolClass(year, "Class 9", "A", "101", 40);
        ReflectionTestUtils.setField(class9A, "id", 10L);
        math = new Subject("MATH", "Mathematics", 100, 33);
        ReflectionTestUtils.setField(math, "id", 20L);
        draftExam = new Exam(year, "Annual", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10));
        ReflectionTestUtils.setField(draftExam, "id", 30L);

        student1 = student(101L, "ADM-1", "Rahim", "Uddin", 1);
        student2 = student(102L, "ADM-2", "Karim", "Mia", 2);
    }

    @Test
    void saveSheet_oneBadRow_validatesAllFirstAndSavesNothing() {
        stubValidContext();
        when(studentRepository.findActiveRoster(10L)).thenReturn(List.of(student1, student2));

        MarkSheetRequest request = new MarkSheetRequest(10L, 20L, List.of(
                new MarkEntry(101L, new BigDecimal("85"), false),
                new MarkEntry(102L, new BigDecimal("100.01"), false)
        ));

        assertThatThrownBy(() -> markService.saveSheet(30L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Marks must be between 0 and 100 for MATH");
        verify(markRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void saveSheet_validRows_savesAllAndAudits() {
        stubValidContext();
        when(studentRepository.findActiveRoster(10L)).thenReturn(List.of(student1, student2));
        when(markRepository.findByExamIdAndSubjectIdAndStudentIdIn(30L, 20L, List.of(101L, 102L)))
                .thenReturn(List.of());

        MarkSheet sheet = markService.saveSheet(30L, new MarkSheetRequest(10L, 20L, List.of(
                new MarkEntry(101L, new BigDecimal("88.50"), false),
                new MarkEntry(102L, null, true)
        )));

        assertThat(sheet.rows()).hasSize(2);
        assertThat(sheet.rows().get(1).absent()).isTrue();
        verify(accessGuard).checkCanGradeSubject(10L, 20L);
        verify(markRepository).saveAllAndFlush(any());
        verify(auditService).record(eq(MarkService.AUDIT_MARKS_SAVED), eq("Exam"), eq("30"), anyString());
    }

    private void stubValidContext() {
        when(examRepository.findByIdWithAcademicYear(30L)).thenReturn(Optional.of(draftExam));
        when(schoolClassRepository.findById(10L)).thenReturn(Optional.of(class9A));
        when(classSubjectRepository.findBySchoolClassIdAndSubjectIdWithDetails(10L, 20L))
                .thenReturn(Optional.of(new ClassSubject(class9A, math, null)));
    }

    private Student student(Long id, String admNo, String first, String last, int roll) {
        Student s = new Student(admNo);
        ReflectionTestUtils.setField(s, "id", id);
        s.setFirstName(first);
        s.setLastName(last);
        s.setRollNo(roll);
        return s;
    }
}

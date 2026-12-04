package com.school.academic;

import com.school.academic.AcademicDtos.AcademicYearRequest;
import com.school.academic.AcademicDtos.AcademicYearResponse;
import com.school.audit.AuditService;
import com.school.common.exception.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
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
class AcademicYearServiceTest {

    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate DEC_31 = LocalDate.of(2026, 12, 31);

    @Mock
    private AcademicYearRepository repository;
    @Mock
    private SchoolClassRepository classRepository;
    @Mock
    private AuditService auditService;

    private AcademicYearService service;

    @BeforeEach
    void setUp() {
        service = new AcademicYearService(repository, classRepository, auditService);
    }

    @Test
    void create_firstYear_becomesCurrentAndAudits() {
        when(repository.existsByNameIgnoreCase("2026")).thenReturn(false);
        when(repository.existsByCurrentTrue()).thenReturn(false);
        when(repository.save(any(AcademicYear.class))).thenAnswer(inv -> {
            AcademicYear saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });

        AcademicYearResponse response = service.create(new AcademicYearRequest(" 2026 ", JAN_1, DEC_31));

        assertThat(response.name()).isEqualTo("2026");
        assertThat(response.current()).isTrue();
        verify(auditService).record(eq("ACADEMIC_YEAR_CREATED"), eq("AcademicYear"), eq("1"), anyString());
    }

    @Test
    void delete_yearWithExams_throws409() {
        AcademicYear old = new AcademicYear("2025", JAN_1.minusYears(1), DEC_31.minusYears(1));
        ReflectionTestUtils.setField(old, "id", 2L);
        when(repository.findById(2L)).thenReturn(Optional.of(old));
        when(classRepository.existsByAcademicYearId(2L)).thenReturn(false);
        when(repository.hasExams(2L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("This academic year has classes or exams and cannot be deleted");
        verify(repository, never()).delete(any());
    }
}

package com.school.exam;

import com.school.academic.Subject;
import com.school.exam.ExamDtos.StudentResultRow;
import com.school.grading.Gpa5GradingStrategy;
import com.school.student.Student;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ResultCalculatorTest {

    private final ResultCalculator calculator = new ResultCalculator();
    private final Gpa5GradingStrategy gpa5 = new Gpa5GradingStrategy();

    @Test
    void calculate_missingMarkCountsAsAbsentAndFails() {
        Subject math = new Subject("MATH", "Math", 100, 33);
        ReflectionTestUtils.setField(math, "id", 1L);
        Subject eng = new Subject("ENG", "English", 100, 33);
        ReflectionTestUtils.setField(eng, "id", 2L);

        Student student = new Student("ADM-1");
        ReflectionTestUtils.setField(student, "id", 10L);
        student.setFirstName("Amina");
        student.setLastName("Islam");
        student.setRollNo(1);

        Mark mathMark = new Mark(null, student, math, new BigDecimal("85"), false);
        StudentResultRow row = calculator.calculateStudent(student, List.of(math, eng), Map.of(1L, mathMark), gpa5);

        assertThat(row.passed()).isFalse();
        assertThat(row.gpa()).isEqualByComparingTo("0.00");
        assertThat(row.subjects().get(1).absent()).isTrue();
    }

    @Test
    void rank_tiesSharePosition_andFailedStudentsAreUnrankedAtEnd() {
        List<StudentResultRow> ranked = calculator.rank(List.of(
                row(1L, 1, "80.00", "4.50", true),
                row(2L, 2, "90.00", "5.00", true),
                row(3L, 3, "90.00", "5.00", true),
                row(4L, 4, "60.00", "0.00", false)
        ));

        assertThat(ranked).extracting(StudentResultRow::studentId).containsExactly(2L, 3L, 1L, 4L);
        assertThat(ranked).extracting(StudentResultRow::position).containsExactly(1, 1, 3, null);
    }

    private StudentResultRow row(Long id, int roll, String pct, String gpa, boolean passed) {
        return new StudentResultRow(
                id, roll, "ADM-" + id, "Student " + id,
                new BigDecimal(pct), 100, new BigDecimal(pct),
                new BigDecimal(gpa), passed ? "A+" : "F", passed, null, List.of()
        );
    }
}

package com.school.grading;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Gpa5GradingStrategyTest {

    private final Gpa5GradingStrategy strategy = new Gpa5GradingStrategy();

    @Test
    void gradeSubject_appliesBandsPassMarksAndAbsentRule() {
        SubjectGrade aPlus = strategy.gradeSubject(new BigDecimal("80"), 100, 33, false);
        assertThat(aPlus.letter()).isEqualTo("A+");
        assertThat(aPlus.point()).isEqualByComparingTo("5.00");
        assertThat(aPlus.passed()).isTrue();

        SubjectGrade belowPass = strategy.gradeSubject(new BigDecimal("39"), 100, 40, false);
        assertThat(belowPass.letter()).isEqualTo("F");
        assertThat(belowPass.passed()).isFalse();

        SubjectGrade absent = strategy.gradeSubject(new BigDecimal("90"), 100, 33, true);
        assertThat(absent.absent()).isTrue();
        assertThat(absent.obtained()).isNull();
        assertThat(absent.passed()).isFalse();
    }

    @Test
    void summarize_allPassedAveragesPoints_andOneFailureZeroesGpa() {
        ResultSummary passed = strategy.summarize(List.of(
                strategy.gradeSubject(new BigDecimal("85"), 100, 33, false),
                strategy.gradeSubject(new BigDecimal("72"), 100, 33, false),
                strategy.gradeSubject(new BigDecimal("63"), 100, 33, false)
        ));
        assertThat(passed.passed()).isTrue();
        assertThat(passed.gpa()).isEqualByComparingTo("4.17");
        assertThat(passed.letter()).isEqualTo("A");

        ResultSummary failed = strategy.summarize(List.of(
                strategy.gradeSubject(new BigDecimal("92"), 100, 33, false),
                strategy.gradeSubject(new BigDecimal("25"), 100, 33, false)
        ));
        assertThat(failed.passed()).isFalse();
        assertThat(failed.gpa()).isEqualByComparingTo("0.00");
        assertThat(failed.letter()).isEqualTo("F");
    }
}

package com.school.security;

import com.school.CommittedIntegrationTestBase;
import com.school.academic.AcademicYear;
import com.school.academic.AcademicYearRepository;
import com.school.academic.SchoolClass;
import com.school.academic.SchoolClassRepository;
import com.school.fee.FeeInvoice;
import com.school.fee.FeeInvoiceRepository;
import com.school.fee.InvoiceStatus;
import com.school.fee.PaymentRepository;
import com.school.student.Gender;
import com.school.student.Student;
import com.school.student.StudentRepository;
import com.school.student.StudentStatus;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Concurrency regression tests on committed PostgreSQL transactions:
 * 40 parallel failed logins (lockout race) and 8 parallel idempotent payments.
 */
class SecurityConcurrencyRegressionTest extends CommittedIntegrationTestBase {

    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private AcademicYearRepository academicYearRepository;
    @Autowired
    private SchoolClassRepository schoolClassRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private FeeInvoiceRepository feeInvoiceRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private Clock clock;

    @Test
    void fortyParallelFailedLogins_lockAccountCleanlyWithout409Or500() throws Exception {
        appUserRepository.save(new AppUser(
                "target-user", "target@school.edu", passwordEncoder.encode("Correct#123"), "Target User", Role.TEACHER));
        String wrongBody = objectMapper.writeValueAsString(Map.of(
                "username", "target-user", "password", "WrongPassword"));

        List<MvcResult> results = runConcurrently(40, i -> mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongBody))
                .andReturn());

        assertThat(results)
                .hasSize(40)
                .allSatisfy(res -> assertThat(res.getResponse().getStatus()).isEqualTo(401));

        AppUser locked = appUserRepository.findByUsernameIgnoreCase("target-user").orElseThrow();
        assertThat(locked.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(locked.getLockedUntil()).isNotNull().isAfter(clock.instant());
    }

    @Test
    void eightParallelSelfPaymentsWithSameKey_chargeOnceAndReturnEightEqual201Responses() throws Exception {
        LocalDate today = LocalDate.now(clock);
        AppUser studentUser = appUserRepository.save(new AppUser(
                "adm-2026-001", "amina@school.edu", passwordEncoder.encode("StudentPass#1"), "Amina Islam", Role.STUDENT));
        String studentToken = jwtService.generateAccessToken(studentUser);

        AcademicYear year = new AcademicYear("2026", today.minusMonths(2), today.plusMonths(6));
        year.setCurrent(true);
        year = academicYearRepository.save(year);
        SchoolClass schoolClass = schoolClassRepository.save(new SchoolClass(year, "Class 9", "A", "101", 40, null));

        Student student = new Student("ADM-2026-001");
        student.setUser(studentUser);
        student.setFirstName("Amina");
        student.setLastName("Islam");
        student.setGender(Gender.FEMALE);
        student.setDateOfBirth(LocalDate.of(2012, 5, 10));
        student.setEmail("amina@school.edu");
        student.setGuardianName("Parent Amina");
        student.setGuardianPhone("+8801700000001");
        student.setGuardianRelation("Mother");
        student.setSchoolClass(schoolClass);
        student.setRollNo(1);
        student.setStatus(StudentStatus.ACTIVE);
        student.setAdmissionDate(today.minusMonths(1));
        student = studentRepository.save(student);

        FeeInvoice invoice = feeInvoiceRepository.save(new FeeInvoice(
                "INV-202612-PAR001", student, "Term Fee",
                new BigDecimal("1000.00"), BigDecimal.ZERO, today.plusDays(15)));

        String body = objectMapper.writeValueAsString(Map.of("amount", "350.00"));
        Long invoiceId = invoice.getId();

        List<MvcResult> results = runConcurrently(8, i -> mockMvc.perform(
                        post("/api/v1/me/invoices/{invoiceId}/pay", invoiceId)
                                .header("Authorization", "Bearer " + studentToken)
                                .header("Idempotency-Key", "reg-parallel-same-key")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andReturn());

        assertThat(results)
                .hasSize(8)
                .allSatisfy(res -> assertThat(res.getResponse().getStatus()).isEqualTo(201));

        String firstBody = results.get(0).getResponse().getContentAsString();
        assertThat(results)
                .extracting(res -> {
                    try {
                        return res.getResponse().getContentAsString();
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                })
                .containsOnly(firstBody);

        assertThat(paymentRepository.count()).isEqualTo(1);
        FeeInvoice updated = feeInvoiceRepository.findById(invoiceId).orElseThrow();
        assertThat(updated.getAmountPaid()).isEqualByComparingTo("350.00");
        assertThat(updated.outstanding()).isEqualByComparingTo("650.00");
        assertThat(updated.getStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);

        // Also ensure 8 parallel different keys cannot overpay the remaining 650.00
        String overpayChunk = objectMapper.writeValueAsString(Map.of("amount", "250.00"));
        List<MvcResult> diffResults = runConcurrently(8, i -> mockMvc.perform(
                        post("/api/v1/me/invoices/{invoiceId}/pay", invoiceId)
                                .header("Authorization", "Bearer " + studentToken)
                                .header("Idempotency-Key", "reg-parallel-diff-" + i)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(overpayChunk))
                .andReturn());

        long created = diffResults.stream().filter(r -> r.getResponse().getStatus() == 201).count();
        long rejected = diffResults.stream().filter(r -> r.getResponse().getStatus() == 422).count();
        assertThat(created).isEqualTo(2);
        assertThat(rejected).isEqualTo(6);

        FeeInvoice finalInvoice = feeInvoiceRepository.findById(invoiceId).orElseThrow();
        assertThat(finalInvoice.getAmountPaid()).isEqualByComparingTo("850.00");
        assertThat(finalInvoice.outstanding()).isEqualByComparingTo("150.00");
        assertThat(paymentRepository.count()).isEqualTo(3);

        // Sanity-check wrong login after test completes still returns 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"adm-2026-001\",\"password\":\"WrongPass\"}"))
                .andExpect(status().isUnauthorized());
    }

    @FunctionalInterface
    private interface IndexedTask {
        MvcResult run(int index) throws Exception;
    }

    private List<MvcResult> runConcurrently(int threads, IndexedTask task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<MvcResult>> callables = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            final int index = i;
            callables.add(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return task.run(index);
            });
        }
        List<Future<MvcResult>> futures = new ArrayList<>(threads);
        for (Callable<MvcResult> callable : callables) {
            futures.add(executor.submit(callable));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        List<MvcResult> results = new ArrayList<>(threads);
        for (Future<MvcResult> future : futures) {
            results.add(future.get(30, TimeUnit.SECONDS));
        }
        executor.shutdown();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        return results;
    }
}

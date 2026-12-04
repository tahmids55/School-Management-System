# Testing & Coverage Report

This document summarizes the automated backend test suite and JaCoCo coverage metrics for the School Management System.

The suite is intentionally curated to meet the course rubric's exact minimum (**20 service-layer unit tests** using JUnit 5 + Mockito and **10 controller-layer integration tests** using `@SpringBootTest`, `MockMvc`, and PostgreSQL 16 Testcontainers) so that every single test class can be understood and presented line by line.

## Summary (Verified from `.\mvnw.cmd -B clean verify`)

| Metric | Result |
|---|---|
| Total Tests Run | **30** (`0` failures, `0` errors, `0` skipped) |
| Service-Layer Unit Tests (JUnit 5 + Mockito) | **20** across `10` test classes |
| Controller-Layer Integration Tests (`@SpringBootTest` + `MockMvc` + Testcontainers) | **10** across `5` test classes |
| Overall Line Coverage (JaCoCo) | **60.97%** (`2,504 / 4,107` lines) |
| Overall Branch Coverage (JaCoCo) | **33.89%** (`447 / 1,319` branches) |
| Service & Domain Line Coverage (JaCoCo) | **61.42%** (`1,070 / 1,742` lines) |
| Service & Domain Branch Coverage (JaCoCo) | **38.93%** (`232 / 596` branches) |

## Service-Layer Unit Tests (20 Tests, 10 Classes)

| Test Class | Tests | What It Verifies |
|---|---|---|
| `com.school.academic.AcademicYearServiceTest` | 2 | Active year switching, duplicate/delete conflict guards |
| `com.school.audit.AuditServiceTest` | 2 | Audit recording with actor/details truncation, search filtering |
| `com.school.user.UserServiceTest` | 2 | Self-disable rejection (`422`), unlock & password reset |
| `com.school.notice.NoticeServiceTest` | 2 | Audience filtering by role (`ADMIN`, `TEACHER`, `STUDENT`) and publish event |
| `com.school.grading.Gpa5GradingStrategyTest` | 2 | Bangladesh GPA 5.0 grade bands, pass-mark failure zeroing GPA |
| `com.school.exam.ExamServiceTest` | 2 | Date range validation inside academic year, published exam `409` lock |
| `com.school.exam.MarkServiceTest` | 2 | Atomic mark sheet validation & save, unassigned teacher `403` / published `409` |
| `com.school.exam.ResultServiceTest` | 2 | Completeness guard before publishing (`422`), `ResultsPublishedEvent` dispatch |
| `com.school.exam.ResultCalculatorTest` | 2 | Competition ranking (`1, 1, 3` on ties), failed students unranked at end |
| `com.school.report.ReportCardServiceTest` | 2 | PDF/CSV report rendering delegation, student draft `403` enforcement |

## Controller-Layer Integration Tests (10 Tests, 5 Classes)

All integration tests run against a real PostgreSQL 16 container via Testcontainers with Flyway migrations applied and real JWT authentication through `/api/v1/auth/login`.

| Test Class | Tests | What It Verifies |
|---|---|---|
| `com.school.auth.AuthIntegrationTest` | 2 | Valid/invalid login + `/api/v1/auth/me` (`200`/`401` `problem+json`); role checks on Actuator endpoints (`200`/`403`) |
| `com.school.user.UserIntegrationTest` | 2 | Disabling a user immediately revokes their access token (`401`), self-disable (`422`), unlock/reset-password (`200`), non-admin (`403`) |
| `com.school.notice.NoticeIntegrationTest` | 2 | Role-based notice audience visibility (`200`/`404`) and admin-only CRUD (`201`/`200`/`204`/`403`) |
| `com.school.report.ExamFlowIntegrationTest` | 2 | Assigned vs unassigned teacher marks (`200`/`403`), publish + ranked results + post-publish lock (`409`); draft `403` and published PDF (`%PDF-`) & CSV downloads |
| `com.school.FullSchoolJourneyIntegrationTest` | 2 | Full end-to-end journey (register teacher & student -> change passwords -> assign -> attendance -> marks -> publish -> `AFTER_COMMIT` notification -> `/me/results` -> PDF report card -> fee invoice -> online payment `PAID`); admin audit log filtering (`200`/`403`) |

## How to Run Locally & in CI

```bash
# Linux / macOS / GitHub Actions CI
./mvnw -B clean verify

# Windows PowerShell (requires Docker Desktop running for Testcontainers)
.\mvnw.cmd -B clean verify
```

JaCoCo HTML and CSV reports are generated at `target/site/jacoco/index.html` and `target/site/jacoco/jacoco.csv`.

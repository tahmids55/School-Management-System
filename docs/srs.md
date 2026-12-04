# Software Requirements Specification (SRS)

## 1. Purpose & Scope

The **School Management System** digitizes core K–12 school operations for three user roles — **Admin**, **Teacher**, and **Student** — through a single-page web application (React 18 + Ant Design 5) backed by a Spring Boot 3.5 REST API and PostgreSQL 16 database.

## 2. User Roles & Access Policy

| Role | Responsibilities | Account Creation |
|---|---|---|
| **ADMIN** | Manage academic years, classes, subjects, teacher/student accounts, assignments, exams, result publishing, fee invoices, notices, user account status, and audit logs. | Bootstrapped at startup via `ADMIN_PASSWORD` (`AdminBootstrap`). |
| **TEACHER** | View assigned classes/subjects, take daily attendance for assigned classes, enter marks for assigned subjects on draft exams, view class results and report cards, read `ALL`/`TEACHERS` notices. | Created by `ADMIN` via `POST /api/v1/teachers` (no self-registration). |
| **STUDENT** | View own dashboard, profile, attendance history, published exam results, download own published PDF/CSV report cards, view/pay own fee invoices online, read `ALL`/`STUDENTS` notices. | Created by `ADMIN` via `POST /api/v1/students` with `createAccount=true` (no self-registration). |

> **Security Design Decision — No Self-Registration:** Public self-registration is intentionally omitted. Only administrators can enroll students and teachers and issue one-time temporary passwords (`mustChangePassword = true`).

## 3. Functional Requirements Traceability

| ID | Requirement | Implemented In (Backend & UI) |
|---|---|---|
| **FR-01** | Authentication, JWT access tokens, HttpOnly refresh rotation, lockout after 5 failed logins (15 min), forced password change | `com.school.auth.*`, `com.school.security.*`, `frontend/src/pages/auth/` |
| **FR-02** | Admin user management: search, enable/disable (immediate token revocation), unlock, reset password, block self-disable (`422`) | `com.school.user.*`, `frontend/src/pages/admin/UsersPage.tsx` |
| **FR-03** | Academic structure: academic years (single active year), subjects (full/pass marks), classes/sections, subject-teacher assignments | `com.school.academic.*`, `frontend/src/pages/academic/` |
| **FR-04** | Student & teacher lifecycle: CRUD, status updates, student CSV export, teacher teaching-load lookup | `com.school.student.*`, `com.school.teacher.*`, `frontend/src/pages/students/`, `frontend/src/pages/teachers/` |
| **FR-05** | Attendance: atomic daily attendance sheet (`PRESENT`/`ABSENT`/`LATE`/`EXCUSED`), class & student attendance reports with `< 75%` low-attendance warning | `com.school.attendance.*`, `frontend/src/pages/attendance/` |
| **FR-06** | Grading engine: interchangeable GPA strategies (`GPA_5` Bangladesh default, `GPA_4` International) using exact `BigDecimal` arithmetic | `com.school.grading.*` |
| **FR-07** | Exams & atomic marks entry: draft/published lifecycle, validate-all-before-save mark sheets, assigned-teacher ownership check, lock edits on published exams (`409`) | `com.school.exam.*`, `frontend/src/pages/exams/` |
| **FR-08** | Results & publishing: completeness check before publish (`422` listing missing sheets), competition ranking (`1, 1, 3`), failed students unranked, student `/me/results` published-only | `com.school.exam.ResultService`, `ResultCalculator`, `frontend/src/pages/exams/ResultsPage.tsx`, `frontend/src/pages/me/MyResultsPage.tsx` |
| **FR-09** | Report cards: downloadable A4 PDF (OpenPDF) and formula-safe RFC 4180 CSV; student blocked (`403`) on draft exams or other students | `com.school.report.*`, download buttons on Results & My Results pages |
| **FR-10** | Fee invoicing & payments: single/bulk invoices, cancellation, manual payment recording, student online bKash payment with `Idempotency-Key` protection | `com.school.fee.*`, `frontend/src/pages/fees/`, `frontend/src/pages/me/` |
| **FR-11** | Notices & event-driven notifications: audience-filtered notices (`ALL`/`TEACHERS`/`STUDENTS`), in-app notifications & SMS adapter triggered `AFTER_COMMIT` on notice/result/payment events | `com.school.notice.*`, `com.school.notification.*`, `frontend/src/pages/notices/` |
| **FR-12** | Role-specific dashboards aggregating KPIs, charts, and alerts in one call | `com.school.dashboard.*`, `frontend/src/pages/dashboard/` |
| **FR-13** | Read-only immutable audit log filterable by actor and action (`ADMIN` only) | `com.school.audit.*`, `frontend/src/pages/admin/AuditPage.tsx` |

## 4. Non-Functional Requirements

- **Security:** Stateless HMAC-SHA256 JWT (15m access, 7d HttpOnly `SameSite=Strict` refresh cookie), BCrypt hashing (cost >= 10), live `AccountStateFilter` check on every request, `@PreAuthorize` on 100% of controller methods, RFC 7807 `problem+json` errors with stack traces disabled.
- **Data Integrity:** PostgreSQL 16 with Flyway schema management (`ddl-auto=validate`), optimistic locking (`@Version`), unique constraints (roll per class, attendance per student/day, mark per exam/student/subject, payment `idempotency_key`), and single-transaction multi-row saves.
- **Time Consistency:** All dates/timestamps derive from an injected `Clock` configured to `Asia/Dhaka`.
- **Portability & Deployment:** Multi-stage Docker image (non-root user), Docker Compose for local/monitoring stacks, GitHub Actions CI/CD, and Render Blueprint (`render.yaml`).
- **Observability:** Spring Boot Actuator health/readiness probes and optional Prometheus + Grafana monitoring stack.
- **Testing:** Automated JUnit 5 + Mockito unit tests (20) and `@SpringBootTest` + `MockMvc` + Testcontainers integration tests (10) verified on every PR.

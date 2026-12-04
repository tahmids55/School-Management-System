# 15-Minute Live Demo Script & Viva Backup Q&A

**Total Time:** 15 minutes (5 minutes per team member).  
**Pre-Demo Checklist (15 minutes before starting):**
1. Open the Render live URL (`<ADD_RENDER_LIVE_URL>/actuator/health/readiness`) to wake up the Render free-tier container and confirm `{"status":"UP"}`.
2. Confirm demo accounts work (`SEED_DEMO_DATA=true`):
   - **Admin:** `admin` / `<ADMIN_PASSWORD>`
   - **Teacher (Mathematics, Class 6-A/7-A/8-A):** `teacher` / `<DEMO_PASSWORD>`
   - **Student (Class 6-A, Roll 1):** `student` / `<DEMO_PASSWORD>`
3. Keep two browser windows (or normal + incognito) ready so switching roles is fast.
4. Optional for Taki's monitoring segment: have local `docker compose --profile monitoring up` running (`http://localhost:9090` and `http://localhost:3000`).

---

## Segment 1 — Sadid (0:00 – 5:00): Admission, Attendance, Facade & Observer

1. **Admin Dashboard — Facade Pattern (1 min):**
   - Sign in as `admin`.
   - Show the **Dashboard** (`/`) aggregating student counts, attendance summary, fee collection, and recent notices in one request (`GET /api/v1/dashboard/admin` via `DashboardFacade`).
2. **Student Admission — Admin-Only Registration (1.5 min):**
   - Open **Students** (`/students`), click **Add Student**, enroll a new student in **Class 6-A** with **Create login account** checked.
   - Highlight the one-time temporary password modal (explain: *no public self-registration by design*).
   - Click **Export CSV** to demonstrate roster export.
3. **Attendance & Low-Attendance Alert (1.5 min):**
   - Switch to `teacher` (Ayesha, class teacher of Class 6-A) or stay as `admin`.
   - Open **Attendance** (`/attendance`), mark today's sheet for **Class 6-A**, and save atomically.
   - Open **Attendance Report** and point out the `< 75%` low-attendance flag (seeded Roll 5 student).
4. **Observer Pattern Live Preview (1 min):**
   - As `admin`, publish a quick **Notice** (`/notices`) for `ALL`.
   - Point out that `NoticeService` publishes `NoticePublishedEvent` and `DomainEventNotifier` (`@TransactionalEventListener(AFTER_COMMIT)`) fans out in-app notifications without coupling `NoticeService` to `NotificationService`.

---

## Segment 2 — Taki (5:00 – 10:00): Security, Payments, CI/CD Pipeline & Monitoring

1. **Security & RBAC (1.5 min):**
   - Show Swagger UI (`/swagger-ui.html`) or live app: explain stateless HMAC-SHA256 JWT + HttpOnly `refresh_token` rotation + `AccountStateFilter` (disabling a user in **User Accounts** immediately invalidates their active JWT with `401`).
   - Mention `@PreAuthorize` on every controller method and service-level `AccessGuard` ownership checks.
2. **Fee Invoices & Online bKash Payment — Adapter Pattern (1.5 min):**
   - As `admin`, open **Fees** (`/fees`) and show the student's unpaid invoice.
   - Switch to `student` (`student`), open **My Fees**, and pay an invoice online (`POST /api/v1/me/invoices/{id}/pay`).
   - Highlight `BkashPaymentAdapter` (Adapter pattern), `Idempotency-Key` duplicate-payment guard, and `PaymentReceivedEvent` SMS/notification trigger.
3. **CI/CD Pipeline & Monitoring (2 min):**
   - Open GitHub Actions (`.github/workflows/ci.yml`): walk through `backend` (`./mvnw -B verify`) -> `frontend` (`npm run build` + `npm audit`) -> `docker` -> `deploy` (Render hook on `main`).
   - Open Grafana (`http://localhost:3000`, **School Management System** dashboard) and Prometheus `/targets` (`http://localhost:9090/targets`) to show live HTTP request rate, p95 latency, JVM heap, and HikariCP metrics.

---

## Segment 3 — Sazzad (10:00 – 15:00): Marks, Publish, Report Card & Testing

1. **Completeness Guard Before Publishing (1 min):**
   - As `admin`, open **Exams** (`/exams`) and click **Publish** on **Annual Examination**.
   - Show that publishing is rejected (`422`) because **Class 6-A Mathematics** marks are still missing (seeded intentionally by `DemoDataSeeder`).
2. **Enter Class 6-A Mathematics Marks (1.5 min):**
   - Switch to `teacher` (`teacher`, assigned to Class 6-A Mathematics).
   - Open **Exams -> Mark Entry**, select **Annual Examination -> Class 6-A -> Mathematics**.
   - Enter marks for the students (demonstrate validation: marks capped at `fullMarks = 100`, `Absent` checkbox clears marks) and click **Save marks** (atomic single-transaction save).
3. **Publish Annual Examination & View Ranked Results (1 min):**
   - Switch back to `admin`, click **Publish** on **Annual Examination** — succeeds (`200`), locks further mark edits (`409`), and fires `ResultsPublishedEvent` (student receives notification + SMS log).
   - Open **Results** (`/results`) for **Class 6-A**, showing Bangladesh **GPA 5.0** grades (Strategy + Singleton) and competition ranking (`1, 1, 3`, failed students unranked).
4. **Download PDF & CSV Report Cards (1 min):**
   - Switch to `student` (`student`), open **Notification Bell** (shows "Results published"), then open **My Results** (`/my/results`).
   - Click **Report card (PDF)** and **CSV** — open the A4 OpenPDF report card and mention Builder + Template Method + Factory patterns.
5. **Automated Test Suite & Coverage (0.5 min):**
   - Show [docs/testing.md](testing.md): **20 service-layer unit tests** (JUnit 5 + Mockito) + **10 controller-layer integration tests** (`@SpringBootTest` + `MockMvc` + Testcontainers PostgreSQL 16) = **30 tests**, all passing in CI.

---

## Viva Backup Q&A

1. **Q: Why is there no public "Sign Up / Register" button?**  
   **A:** In a school system, only administrators are authorized to enroll students and hire teachers. Allowing public self-registration would let anyone create accounts. Instead, `ADMIN` creates accounts via `POST /api/v1/students` or `POST /api/v1/teachers`, which generates a one-time temporary password with `mustChangePassword = true`.
2. **Q: If JWT is stateless, how do you immediately kick out a disabled user?**  
   **A:** Every authenticated request passes through `AccountStateFilter`, which reloads the user's live `enabled` / `lockedUntil` state from PostgreSQL. Disabling a user in `/api/v1/users/{id}/status` also revokes their refresh tokens, so their next API call immediately returns `401` (verified in `UserIntegrationTest`).
3. **Q: Why do you use `AFTER_COMMIT` on `DomainEventNotifier` instead of a normal `@EventListener`?**  
   **A:** If a transaction rolls back after publishing an event (e.g., a DB constraint error), a normal `@EventListener` would have already sent an SMS or notification for an action that never happened. `@TransactionalEventListener(phase = AFTER_COMMIT)` guarantees notifications fire only after PostgreSQL commits the transaction (verified in `FullSchoolJourneyIntegrationTest`).
4. **Q: How do you prevent double-charging if a student clicks "Pay" twice?**  
   **A:** The payment endpoint requires an `Idempotency-Key` header backed by a `UNIQUE` constraint on `payments.idempotency_key` in PostgreSQL, returning the original payment instead of charging twice.
5. **Q: How easy is it to switch from Bangladesh GPA 5.0 to an International 4.0 grading scale?**  
   **A:** Set the environment variable `GRADING_STRATEGY=GPA_4`. `GradingStrategyResolver` injects the `Gpa4GradingStrategy` bean instead of `Gpa5GradingStrategy` with zero code changes to `ResultService` or `ResultCalculator` (Strategy pattern).
6. **Q: Why use Testcontainers PostgreSQL instead of H2 in-memory database for integration tests?**  
   **A:** Our Flyway migration (`V1__initial_schema.sql`) uses PostgreSQL-specific features like partial unique indexes (`WHERE current`), `BIGSERIAL`, `TIMESTAMPTZ`, and case-insensitive expression indexes. Running tests against real PostgreSQL 16 in Docker guarantees production parity.

# Security Regression & RBAC Test Matrix

This document maps every role-based access control (RBAC) rule, resource ownership rule, architecture invariant, and security regression to the automated test(s) that prove it stays enforced.

---

## 1. Architecture & Global Policy

| Security Rule | Implementation | Test Class | Test Method |
|---|---|---|---|
| Every controller handler method has `@PreAuthorize` on itself or its class (non-blank expression) | All 27 controllers under `com.school` | `ControllerSecurityArchitectureTest` | `everyControllerMethod_hasPreAuthorizeOnMethodOrClass` |
| Every mapped `/api/**` endpoint is tested across `ANONYMOUS`, `ADMIN`, `TEACHER`, `STUDENT` | `RequestMappingHandlerMapping` completeness check + 4-actor matrix | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Health, readiness, info, and OpenAPI docs are public | `SecurityConfig` | `RbacIntegrationTest` | `healthAndApiDocs_arePublic`, `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| `/actuator/metrics` is ADMIN-only (`401` anon, `403` teacher/student) | `SecurityConfig` | `RbacIntegrationTest`, `AuthIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `roles_enforceAdminActuatorAndPreAuthorizeRules_with403ProblemJson` |
| `/actuator/prometheus` is closed (`401` Basic `problem+json`) when monitoring credentials are unset | `SecurityConfig` (`@Order(1)` Basic chain), `MonitoringProperties` | `SecurityRegressionIntegrationTest`, `PrometheusClosedIntegrationTest` | `prometheusEndpoint_remainsClosedWithoutCredentials`, `prometheusEndpointIsClosedWhenCredentialsAreUnset` |
| No public or self-registration endpoint exists (`/api/v1/auth/register`, `/api/v1/register`) | `SecurityConfig` (`anyRequest().denyAll()` / `/api/**` authenticated, no register controller) | `SecurityRegressionIntegrationTest`, `AuthIntegrationTest` | `noRegistrationEndpoint_rejectsAnonymousAndAllRoles`, `registerEndpoint_doesNotWorkForAnyone` |
| CSP & Referrer-Policy headers applied (`frame-ancestors 'none'`, `same-origin`) | `SecurityConfig` | `AuthIntegrationTest` | `securityHeaders_includeExactCspAndReferrerPolicy_andDefaultTeachingScopeIsEmpty` |

---

## 2. Role-Based Access Control (RBAC)

| Feature / Rule | Allowed | Denied (`401`/`403`) | Test Class | Test Method |
|---|---|---|---|---|
| Academic years read (`GET /api/v1/academic-years/**`) | `ADMIN`, `TEACHER`, `STUDENT` | `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Academic years write/activate/delete (`POST`/`PUT`/`DELETE`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Subjects read (`GET /api/v1/subjects/**`) | `ADMIN`, `TEACHER`, `STUDENT` | `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Subjects create/update/delete (`POST`/`PUT`/`DELETE /api/v1/subjects/**`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `admin_canCreateSubject`, `teacher_cannotCreateSubject`, `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Classes & class subjects read (`GET /api/v1/classes/**`) | `ADMIN`, `TEACHER` | `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Classes & class subjects write (`POST`/`PUT`/`DELETE /api/v1/classes/**`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Class roster (`GET /api/v1/classes/{id}/students`) | `ADMIN`, assigned `TEACHER` | `STUDENT`, unrelated `TEACHER` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `SecurityRegressionIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Student list (`GET /api/v1/students`) | `ADMIN`, `TEACHER` (filtered to own classes) | `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `teacher_canListStudents`, `student_cannotListStudents` |
| Student CSV export & admission/edit/status (`GET /export`, `POST`, `PUT`, `PATCH`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Teachers list/get/teaching-load (`GET /api/v1/teachers/**`) | `ADMIN`, `TEACHER` | `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Own teaching load (`GET /api/v1/teachers/me/teaching-load`) | `TEACHER` | `ADMIN`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Teachers create/update/status (`POST`/`PUT`/`PATCH /api/v1/teachers/**`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| User management (`/api/v1/users/**`: list, status, unlock, reset-password) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `onlyAdmin_canManageUsers`, `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Audit logs (`GET /api/v1/audit-logs`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `auditLog_isAdminOnly`, `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Attendance sheet & report (`GET`/`PUT /sheet`, `GET /report`) | `ADMIN`, assigned `TEACHER` | `STUDENT`, unrelated `TEACHER` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `SecurityRegressionIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Exams CRUD, publish/unpublish (`POST`/`PUT`/`DELETE /api/v1/exams/**`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Exams list/get & class results (`GET /api/v1/exams`, `/{id}`, `/{id}/results`) | `ADMIN`, `TEACHER` (class-scoped for results) | `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `SecurityRegressionIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Marks sheet (`GET`/`PUT /api/v1/exams/{id}/marks`) | `ADMIN`, subject-assigned `TEACHER` | `STUDENT`, unrelated/non-subject `TEACHER` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `SecurityRegressionIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Student self results (`GET /api/v1/me/results/**`) | `STUDENT` (published only) | `ADMIN`, `TEACHER` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `ResultIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Fee admin actions (`GET /invoices`, `POST`, `/bulk`, `/cancel`, `/summary`, `POST /payments`) | `ADMIN` | `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Student self online payment (`POST /api/v1/me/invoices/{id}/pay`) | `STUDENT` (own invoice) | `ADMIN`, `TEACHER`, other `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `SecurityRegressionIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent`, `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Dashboards (`/api/v1/dashboard/admin`, `/teacher`, `/student`) | Respective single role only | All other roles (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest` | `student_cannotOpenAdminDashboard`, `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Notices read (`GET /api/v1/notices/**`) vs write (`POST`/`PUT`/`DELETE`) | Read: authenticated (audience-filtered); Write: `ADMIN` | Write: `TEACHER`, `STUDENT` (`403`), `ANONYMOUS` (`401`) | `RbacIntegrationTest`, `NoticeIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |
| Notifications (`GET`, `/unread-count`, `POST /{id}/read`, `POST /read-all`) | Authenticated user (own rows only) | `ANONYMOUS` (`401`); cross-user `404` | `RbacIntegrationTest`, `NotificationIntegrationTest` | `rbacMatrix_coversEveryEndpointAcrossAnonymousAdminTeacherStudent` |

---

## 3. Ownership Rules (Service Layer)

| Ownership Rule | Guard / Service | Test Class | Test Method |
|---|---|---|---|
| Unrelated teacher denied on student profile (`GET /api/v1/students/{id}`) | `StudentAccessGuard.checkCanViewStudent` | `SecurityRegressionIntegrationTest`, `StudentAccessGuardTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Unrelated teacher denied on class roster (`GET /api/v1/classes/{id}/students`) | `StudentAccessGuard.checkCanViewClass` | `SecurityRegressionIntegrationTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Unrelated teacher denied on attendance sheet, save, class report, and student summary | `AccessGuard.checkCanManageClass`, `StudentAccessGuard.checkCanViewStudent` | `SecurityRegressionIntegrationTest`, `AttendanceIntegrationTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Teachers (both unrelated and class-assigned) have zero access to fee invoices and payments | `FeeInvoiceService`, `PaymentService` | `SecurityRegressionIntegrationTest`, `FeeIntegrationTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Unrelated teacher denied on PDF and CSV report cards | `ReportCardService` + `StudentAccessGuard.checkCanViewStudent` | `SecurityRegressionIntegrationTest`, `ReportCardTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Unrelated teacher denied on exam class results; class teacher denied on unassigned subject marks | `AccessGuard.checkCanManageClass`, `AccessGuard.checkCanGradeSubject` | `SecurityRegressionIntegrationTest`, `MarkIntegrationTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |
| Student denied on another student's profile, attendance, invoices, payments, online pay, report card, and unpublished report card | `StudentAccessGuard`, `FeeInvoiceService`, `PaymentService`, `ReportCardService` | `SecurityRegressionIntegrationTest`, `FeeIntegrationTest`, `ReportCardTest` | `unrelatedTeacher_isDeniedOnProfileRosterAttendanceFeesPaymentsAndReportCard` |

---

## 4. Security & Concurrency Regressions

| Regression Bug / Invariant | Mechanism | Test Class | Test Method |
|---|---|---|---|
| Logout, password change, and admin password reset prevent immediate refresh replay even with real 10s reuse grace | `RefreshTokenService` deletes active and rotated tokens on logout/change/reset | `SecurityRegressionIntegrationTest`, `AuthIntegrationTest` | `logoutChangeAndReset_preventImmediateRefreshReplayUnderRealGraceWindow` |
| 40 parallel failed logins lock account cleanly (`401`, no `409`/`500`, `failedLoginAttempts=5`) | `AppUserRepository.findByIdForUpdate` + BCrypt outside DB transaction | `SecurityConcurrencyRegressionTest`, `AuthCommittedIntegrationTest` | `fortyParallelFailedLogins_lockAccountCleanlyWithout409Or500`, `parallelLoginAttempts_40Threads_locksAccountWithout409Or500` |
| Locked message equality (wrong password, unknown user, disabled user wrong password, locked user right password all return `"Invalid username or password"`) | `AuthService.completeLoginInTransaction` + dummy BCrypt check | `SecurityRegressionIntegrationTest`, `AuthIntegrationTest` | `lockedMessageEquality_wrongUnknownDisabledAndLockedRightPasswordReturnIdenticalError` |
| Forced temporary-password change blocks normal endpoints (`403`) while allowing `/auth/me` and `/auth/change-password` | `AccountStateFilter` | `SecurityRegressionIntegrationTest`, `AuthIntegrationTest` | `forcedChange_blocksNormalEndpointsUntilPasswordIsChanged`, `changePassword_clearsMustChangeFlagRevokesAllCookiesAndAudits` |
| Disabled account's existing unexpired JWT immediately fails (`401`) | `AccountStateFilter` DB reload per `/api/**` request | `SecurityRegressionIntegrationTest`, `AuthIntegrationTest` | `disabledToken_isRejectedImmediatelyWith401`, `disableAndDeletedUser_existingAccessTokenGets401OnNormalEndpoints` |
| 8 parallel idempotent payments (same key = 1 charge & 8 equal `201`s; different keys = never overpay) | `PaymentService` advisory xact lock + `findByIdForUpdate` + unique `idempotency_key` | `SecurityConcurrencyRegressionTest`, `PaymentCommittedIntegrationTest` | `eightParallelSelfPaymentsWithSameKey_chargeOnceAndReturnEightEqual201Responses`, `eightParallelRequestsWithSameKey_chargeOnce_persistOneRow_andReturnEightEqualAnswers` |
| Empty exam publish and incomplete marks publish return `422` and leave exam in `DRAFT` | `ResultService.ensureMarksCompleteBeforePublish` | `SecurityRegressionIntegrationTest`, `ResultIntegrationTest` | `emptyAndIncompletePublish_return422AndKeepExamInDraft` |
| Bad `sort` query field returns `400` `problem+json` (never `500`) across all paginated endpoints (including teacher with 0 classes on `/students`) | Explicit sort allowlists (`StudentService`, `TeacherService`, `UserService`, `FeeInvoiceService`, `NotificationService`) + `GlobalExceptionHandler` (`PropertyReferenceException` -> `400`) | `SecurityRegressionIntegrationTest`, `StudentServiceTest`, `GlobalExceptionHandlerIntegrationTest` | `badSortField_returns400ProblemJsonAcrossEveryPaginatedEndpoint`, `search_rejectsInvalidSortFieldBeforeTouchingDatabase` |

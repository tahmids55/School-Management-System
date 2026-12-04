# System Architecture

## 1. High-Level Overview

The application is a **modular monolith** packaged as a single executable Spring Boot 3.5 JAR that also serves the compiled React 18 SPA bundle from `src/main/resources/static`.

```mermaid
flowchart TB
    subgraph Client ["Client Layer"]
        UI["React 18 + TypeScript 5 + Ant Design 5 + React Query 5"]
    end

    subgraph Web ["Spring Boot 3.5 Web & Security Layer"]
        Filters["RequestIdFilter -> Spring Security JWT -> AccountStateFilter"]
        Controllers["Feature REST Controllers (/api/v1/**) + @PreAuthorize"]
        ExHandler["GlobalExceptionHandler (RFC 7807 problem+json)"]
    end

    subgraph Domain ["Service & Domain Layer"]
        Services["Feature Services (@Transactional) + AccessGuard"]
        Patterns["Grading Strategy | Report Builder/Template/Factory | Dashboard Facade | Payment/SMS Adapters"]
        Events["Spring ApplicationEventPublisher -> DomainEventNotifier (@TransactionalEventListener AFTER_COMMIT)"]
    end

    subgraph Data ["Persistence Layer"]
        Repos["Spring Data JPA Repositories (JOIN FETCH, Pagination)"]
        DB[("PostgreSQL 16 (Flyway V1__initial_schema.sql)")]
    end

    UI -->|HTTPS JSON + Bearer JWT| Filters
    Filters --> Controllers
    Controllers --> Services
    Controllers -.->|Exceptions| ExHandler
    Services --> Patterns
    Services --> Events
    Services --> Repos
    Repos --> DB
```

## 2. Package-by-Feature Structure (`com.school`)

Every feature owns its vertical slice following strict layering: **Controller -> Service -> Repository -> Entity**. Controllers never call repositories directly, and JPA entities never leave the service layer (all responses are Java `record` DTOs in `*Dtos` classes).

| Package | Responsibility |
|---|---|
| `com.school.academic` | Academic years, subjects, classes/sections, class-subject teacher assignments |
| `com.school.attendance` | Atomic daily attendance sheets and attendance reports |
| `com.school.audit` | `AuditService` and read-only `AuditLogController` |
| `com.school.auth` | Login, refresh token rotation, logout, password change |
| `com.school.common` | `BaseEntity`, `PageResponse`, `GlobalExceptionHandler`, `ClockConfig`, `SpaWebConfig` |
| `com.school.dashboard` | `DashboardFacade` and aggregated queries for Admin, Teacher, Student dashboards |
| `com.school.demo` | Deterministic `DemoDataSeeder` and pure `DemoPlan` rules |
| `com.school.exam` | Exams, atomic `MarkService` + `MarkValidator`, `ResultCalculator`, `ResultService` |
| `com.school.fee` | Fee invoices, manual payments, online student payments, `gateway/` adapters |
| `com.school.grading` | Pure database-free grading strategies (`GPA_5`, `GPA_4`) and `BangladeshGradeScale` |
| `com.school.notice` | Role-filtered school notices + `NoticePublishedEvent` |
| `com.school.notification` | In-app notifications, `DomainEventNotifier`, and `sms/SmsGatewayAdapter` |
| `com.school.report` | PDF (OpenPDF) and CSV report card generation |
| `com.school.security` | `SecurityConfig`, `JwtService`, `AccountStateFilter`, `AccessGuard`, `CurrentUser` |
| `com.school.student` | Student CRUD, CSV export, class roster, student profile lookup |
| `com.school.teacher` | Teacher CRUD, status management, teaching-load lookup |
| `com.school.user` | `AppUser`, `UserService`, `UserController`, `AdminBootstrap` |

## 3. Security & Authorization Flow

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant F as Jwt + AccountStateFilter
    participant Ctrl as REST Controller (@PreAuthorize)
    participant Svc as Service (AccessGuard)
    participant DB as PostgreSQL

    C->>F: Request with Bearer JWT
    F->>F: Verify HMAC-SHA256 signature & expiry
    F->>DB: Reload AppUser (enabled? locked? mustChangePassword?)
    alt Disabled / Locked
        F-->>C: 401 application/problem+json
    else Active
        F->>Ctrl: Forward authenticated principal
        Ctrl->>Ctrl: Check @PreAuthorize role rule (403 if denied)
        Ctrl->>Svc: Delegate business operation
        Svc->>Svc: Enforce ownership (e.g. assigned subject / own student)
        Svc->>DB: Execute transactional query/write
        Svc-->>C: 200/201 DTO JSON
    end
```

## 4. Frontend Architecture (`frontend/`)

- **Stack:** React 18, TypeScript 5 (strict), Vite 6, Ant Design 5, React Query 5, React Router 6, Axios, Recharts 3, Day.js.
- **Modular Routing:** Each feature registers its routes in `frontend/src/pages/<feature>/*.routes.tsx` discovered via `frontend/src/routes/registry.ts` — adding a screen never requires editing `App.tsx`.
- **Auth Refresh Sharing:** `frontend/src/api/client.ts` queues concurrent `401` responses behind a single `POST /api/v1/auth/refresh` call and retries them cleanly.
- **Single-Artifact Build:** `npm run build` compiles directly into `src/main/resources/static/`, and `SpaWebConfig` forwards non-API client routes to `index.html`.

# Entity-Relationship Diagram & Schema Reference

All 15 tables are managed by Flyway in [`src/main/resources/db/migration/V1__initial_schema.sql`](../src/main/resources/db/migration/V1__initial_schema.sql) with Hibernate `ddl-auto=validate`.

## ER Diagram

```mermaid
erDiagram
    users ||--o{ refresh_tokens : "has"
    users ||--o| teachers : "login_for"
    users ||--o| students : "login_for"
    users ||--o{ notifications : "receives"

    academic_years ||--o{ school_classes : "contains"
    academic_years ||--o{ exams : "schedules"

    teachers ||--o{ school_classes : "class_teacher_of"
    teachers ||--o{ class_subjects : "teaches"

    school_classes ||--o{ class_subjects : "offers"
    subjects ||--o{ class_subjects : "assigned_in"

    school_classes ||--o{ students : "enrolls"
    school_classes ||--o{ attendance_records : "tracks"
    students ||--o{ attendance_records : "marked_in"

    exams ||--o{ marks : "contains"
    students ||--o{ marks : "earns"
    subjects ||--o{ marks : "graded_in"

    students ||--o{ fee_invoices : "billed_by"
    fee_invoices ||--o{ payments : "paid_via"

    users {
        BIGINT id PK
        VARCHAR username UK
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR full_name
        VARCHAR role
        BOOLEAN enabled
        BOOLEAN must_change_password
        INT failed_login_attempts
        TIMESTAMPTZ locked_until
        TIMESTAMPTZ last_login_at
    }
    refresh_tokens {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR token_hash UK
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ revoked_at
    }
    academic_years {
        BIGINT id PK
        VARCHAR name UK
        DATE start_date
        DATE end_date
        BOOLEAN current
    }
    teachers {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR employee_no UK
        VARCHAR first_name
        VARCHAR last_name
        VARCHAR email UK
        VARCHAR phone
        VARCHAR designation
        DATE joining_date
        VARCHAR status
    }
    school_classes {
        BIGINT id PK
        BIGINT academic_year_id FK
        VARCHAR name
        VARCHAR section
        VARCHAR room
        INT capacity
        BIGINT class_teacher_id FK
    }
    subjects {
        BIGINT id PK
        VARCHAR code UK
        VARCHAR name
        INT full_marks
        INT pass_marks
    }
    class_subjects {
        BIGINT id PK
        BIGINT school_class_id FK
        BIGINT subject_id FK
        BIGINT teacher_id FK
    }
    students {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR admission_no UK
        VARCHAR first_name
        VARCHAR last_name
        VARCHAR gender
        DATE date_of_birth
        VARCHAR email UK
        VARCHAR guardian_name
        VARCHAR guardian_phone
        BIGINT school_class_id FK
        INT roll_no
        VARCHAR status
        DATE admission_date
    }
    attendance_records {
        BIGINT id PK
        BIGINT student_id FK
        BIGINT school_class_id FK
        DATE attendance_date
        VARCHAR status
        VARCHAR remarks
    }
    exams {
        BIGINT id PK
        BIGINT academic_year_id FK
        VARCHAR name
        DATE start_date
        DATE end_date
        VARCHAR status
        TIMESTAMPTZ published_at
    }
    marks {
        BIGINT id PK
        BIGINT exam_id FK
        BIGINT student_id FK
        BIGINT subject_id FK
        NUMERIC marks_obtained
        BOOLEAN absent
    }
    fee_invoices {
        BIGINT id PK
        VARCHAR invoice_no UK
        BIGINT student_id FK
        VARCHAR title
        NUMERIC amount
        NUMERIC discount
        NUMERIC amount_paid
        DATE due_date
        VARCHAR status
    }
    payments {
        BIGINT id PK
        BIGINT invoice_id FK
        NUMERIC amount
        VARCHAR method
        VARCHAR transaction_ref
        VARCHAR idempotency_key UK
        TIMESTAMPTZ paid_at
    }
    notices {
        BIGINT id PK
        VARCHAR title
        TEXT body
        VARCHAR audience
        BOOLEAN pinned
        TIMESTAMPTZ published_at
    }
    notifications {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR title
        VARCHAR message
        VARCHAR link
        TIMESTAMPTZ read_at
    }
    audit_logs {
        BIGINT id PK
        VARCHAR actor
        VARCHAR action
        VARCHAR entity_type
        VARCHAR entity_id
        VARCHAR details
        TIMESTAMPTZ created_at
    }
```

## Key Database Constraints & Design Notes

- **Optimistic Locking & Auditing (`BaseEntity`):** 12 mutable domain tables (`users`, `academic_years`, `teachers`, `school_classes`, `subjects`, `class_subjects`, `students`, `attendance_records`, `exams`, `marks`, `fee_invoices`, `payments`, `notices` — 13 total with `version`, `created_at`, `updated_at`, `created_by`, `updated_by`) prevent lost updates under concurrent edits. Append-only tables (`refresh_tokens`, `notifications`, `audit_logs`) omit `version`/`updated_*`.
- **Single Current Academic Year:** Partial unique index `uq_academic_years_current ON academic_years (current) WHERE current` enforces at most one active year at the database level.
- **Uniqueness Guards:**
  - `uq_class_per_year (academic_year_id, name, section)`
  - `uq_class_subject (school_class_id, subject_id)`
  - `uq_roll_per_class (school_class_id, roll_no)`
  - `uq_attendance_per_day (student_id, attendance_date)`
  - `uq_mark (exam_id, student_id, subject_id)`
  - `payments.idempotency_key UNIQUE` (prevents double-charging on retried requests)
- **Domain Check Constraints:** Validated at both service and DB levels (`end_date > start_date` for years, `end_date >= start_date` for exams, `pass_marks <= full_marks`, `discount <= amount`, `marks_obtained >= 0`, `amount > 0`).

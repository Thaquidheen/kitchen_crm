-- Attendance inside the CRM: staff check in and out with one button, ask for leave, and the
-- administrator sees who is in today and a monthly register to export for salary.
--
-- attendance_records: one row per person per day. check_in_at is the first check-in of the day,
-- check_out_at the last check-out (checking out again moves it). Both come from the server clock,
-- never from the browser. A row the administrator (or someone allowed to correct attendance) set by
-- hand carries who did it, when and why; a correction that clears both times removes the row.
--
-- attendance_holidays: the office's holidays, one per date.
--
-- leave_requests: what staff ask for. status is PENDING | APPROVED | REFUSED | CANCELLED, plain
-- VARCHAR rather than ENUM so a later value is never a schema change. half_day only when the
-- request is for one day. Who decided is kept by id and name, without a foreign key, so the
-- decision stays readable after that account is gone.
--
-- What a day counts as (present, late, absent, on leave, holiday ...) is worked out when it is read,
-- from these rows, the holidays and the office rules; it is never stored. The rules themselves
-- (office hours, late after, half-day hours, weekly off) live in system_settings under attendance.*
-- and fall back to defaults in the application while unset, so no rows are seeded here.
--
-- Rollback safety: additive only, numbered above V166 (highest applied). Three new tables the
-- previous jar has no entity for, so it validates and runs unchanged against this schema. The
-- foreign keys cascade, so the previous jar's "delete staff for good" still works: it takes the
-- person's attendance and leave with it. Rolled back, the button and the page are gone but nothing
-- recorded is lost.

CREATE TABLE attendance_records (
    id                   BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id              BIGINT       NOT NULL,
    work_date            DATE         NOT NULL,
    check_in_at          DATETIME     NULL,
    check_out_at         DATETIME     NULL,
    check_in_note        VARCHAR(255) NULL,
    check_out_note       VARCHAR(255) NULL,
    corrected_by_user_id BIGINT       NULL,
    corrected_by_name    VARCHAR(255) NULL,
    corrected_at         DATETIME     NULL,
    correction_reason    VARCHAR(255) NULL,
    created_at           DATETIME     NOT NULL,
    updated_at           DATETIME     NOT NULL,
    CONSTRAINT uk_attendance_user_day UNIQUE (user_id, work_date),
    INDEX idx_attendance_records_date (work_date),
    CONSTRAINT fk_attendance_records_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Check-in and check-out, one row per person per day';

CREATE TABLE attendance_holidays (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    holiday_date DATE         NOT NULL,
    name         VARCHAR(120) NOT NULL,
    created_at   DATETIME     NOT NULL,
    CONSTRAINT uk_attendance_holiday_date UNIQUE (holiday_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Office holidays for attendance';

CREATE TABLE leave_requests (
    id                 BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id            BIGINT       NOT NULL,
    start_date         DATE         NOT NULL,
    end_date           DATE         NOT NULL,
    half_day           BOOLEAN      NOT NULL DEFAULT FALSE,
    reason             VARCHAR(500) NULL,
    status             VARCHAR(12)  NOT NULL,
    decided_by_user_id BIGINT       NULL,
    decided_by_name    VARCHAR(255) NULL,
    decided_at         DATETIME     NULL,
    decision_note      VARCHAR(255) NULL,
    created_at         DATETIME     NOT NULL,
    INDEX idx_leave_requests_user_start (user_id, start_date),
    INDEX idx_leave_requests_status (status),
    CONSTRAINT fk_leave_requests_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Leave staff ask for, and what the administrator decided';

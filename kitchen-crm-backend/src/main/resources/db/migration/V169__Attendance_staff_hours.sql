-- Separate working hours for a staff member, and staff who work away from the office.
--
-- One row per person who does not keep the office hours of the Settings tab: their own start and
-- end of the day (office clock, India time), and/or "remote", which shows their check-ins as Remote
-- instead of judging them against the office location. The office's late minutes, half-day hours,
-- weekly off and holidays still apply to them. Someone without a row keeps the office hours; the
-- administrator going back to office hours and not remote removes the row. work_start and work_end
-- are set together or not at all, the start before the end (a day never passes midnight).
--
-- Rollback safety: additive only, numbered above V168 (highest applied). A new table the previous
-- jar has no entity for: it validates and runs unchanged and simply judges everyone by the office
-- hours again. The foreign key cascades, so the previous jar's "delete staff for good" still works.

CREATE TABLE attendance_staff_hours (
    id                 BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id            BIGINT       NOT NULL,
    work_start         TIME         NULL,
    work_end           TIME         NULL,
    remote             BOOLEAN      NOT NULL DEFAULT FALSE,
    updated_by_user_id BIGINT       NULL,
    updated_by_name    VARCHAR(255) NULL,
    created_at         DATETIME     NOT NULL,
    updated_at         DATETIME     NOT NULL,
    CONSTRAINT uk_attendance_staff_hours_user UNIQUE (user_id),
    CONSTRAINT fk_attendance_staff_hours_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Own working hours and remote work, per staff member';

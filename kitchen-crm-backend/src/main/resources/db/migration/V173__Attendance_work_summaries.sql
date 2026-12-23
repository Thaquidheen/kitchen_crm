-- The daily work summary: a short note from each staff member on what they did that day, which
-- the administrator (and whoever may see the attendance register) reads per day.
--
-- One row per person per day, kept apart from attendance_records on purpose: a person can write the
-- note on a day without a check-in (forgot to check in, working outside) and the register's reads of
-- hundreds of records never carry the text. It goes with the person when the account is deleted.
--
-- Rollback safety: additive only, numbered above V172 (highest applied). A new table the previous
-- jar does not map: it validates and runs unchanged, and simply shows no notes.

CREATE TABLE attendance_work_summaries (
    id          BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT   NOT NULL,
    work_date   DATE     NOT NULL,
    summary     TEXT     NOT NULL,
    created_at  DATETIME NOT NULL,
    updated_at  DATETIME NOT NULL,
    UNIQUE KEY uk_attendance_work_summaries_user_day (user_id, work_date),
    INDEX idx_attendance_work_summaries_day (work_date),
    CONSTRAINT fk_attendance_work_summaries_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='What each staff member did each day, in their own words';

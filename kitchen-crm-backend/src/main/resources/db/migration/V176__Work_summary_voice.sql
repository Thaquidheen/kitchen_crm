-- A voice message with the daily work summary: staff record what they did instead of (or as well
-- as) typing it, usually when they check out. One per person per day, kept in the database like
-- the check-in photos so the nightly backup holds it.
--
-- A new table only: the jar before this one does not know it and still starts. The text summary is
-- untouched; a day with only a voice message has no text row at all.

CREATE TABLE attendance_work_summary_voices (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    user_id      BIGINT      NOT NULL,
    work_date    DATE        NOT NULL,
    content_type VARCHAR(40) NOT NULL,
    size_bytes   INT         NOT NULL,
    seconds      INT         NULL,
    data         MEDIUMBLOB  NOT NULL,
    created_at   DATETIME    NOT NULL,
    updated_at   DATETIME    NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_work_summary_voices_user_day (user_id, work_date),
    INDEX idx_work_summary_voices_day (work_date),
    CONSTRAINT fk_work_summary_voices_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

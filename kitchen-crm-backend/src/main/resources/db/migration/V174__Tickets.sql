-- Tickets: staff report a bug in the CRM or ask for a new feature; the administrator works on it,
-- sends it back to be checked, and the person who raised it confirms it (or reopens it).
--
-- Only new tables, so the jar before this one still starts on the migrated database (Hibernate
-- validates only the tables it knows). Status, kind and priority are plain text columns, not
-- ENUMs: a later value never needs a column change.
--
-- Screenshots and voice messages are kept in the database (like the check-in photos), so the
-- nightly database backup holds them too.

CREATE TABLE tickets (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    kind             VARCHAR(16)  NOT NULL,           -- BUG | FEATURE
    title            VARCHAR(160) NOT NULL,
    page             VARCHAR(120) NULL,               -- where in the CRM, in the person's words
    priority         VARCHAR(16)  NOT NULL,           -- LOW | NORMAL | HIGH
    status           VARCHAR(20)  NOT NULL,           -- NEW | IN_PROGRESS | TO_VERIFY | REOPENED | CLOSED
    raised_by        BIGINT       NOT NULL,
    closed_how       VARCHAR(16)  NULL,               -- VERIFIED (by who raised it) | CLOSED (by the administrator)
    closed_at        DATETIME     NULL,
    last_activity_at DATETIME     NOT NULL,
    last_activity_by BIGINT       NOT NULL,
    created_at       DATETIME     NOT NULL,
    updated_at       DATETIME     NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_tickets_status (status),
    INDEX idx_tickets_raised_by (raised_by),
    INDEX idx_tickets_activity (last_activity_at),
    CONSTRAINT fk_tickets_raised_by FOREIGN KEY (raised_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- The timeline: the description, every note, and every change of status (with its note, if any).
CREATE TABLE ticket_entries (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    ticket_id   BIGINT      NOT NULL,
    author_id   BIGINT      NOT NULL,
    action      VARCHAR(20) NOT NULL,                 -- RAISED | NOTE | START | SEND_TO_VERIFY | VERIFY | REOPEN | CLOSE
    from_status VARCHAR(20) NULL,
    to_status   VARCHAR(20) NULL,
    body        TEXT        NULL,
    created_at  DATETIME    NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_ticket_entries_ticket (ticket_id, id),
    CONSTRAINT fk_ticket_entries_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_entries_author FOREIGN KEY (author_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Screenshots and voice messages, each on one timeline entry.
CREATE TABLE ticket_attachments (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    ticket_id    BIGINT      NOT NULL,
    entry_id     BIGINT      NOT NULL,
    kind         VARCHAR(8)  NOT NULL,                -- IMAGE | AUDIO
    content_type VARCHAR(40) NOT NULL,
    size_bytes   INT         NOT NULL,
    seconds      INT         NULL,                    -- a voice message's length, as the phone measured it
    data         MEDIUMBLOB  NOT NULL,
    created_at   DATETIME    NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_ticket_attachments_entry (entry_id),
    INDEX idx_ticket_attachments_ticket (ticket_id),
    CONSTRAINT fk_ticket_attachments_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_attachments_entry FOREIGN KEY (entry_id) REFERENCES ticket_entries (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- The newest timeline entry each person has seen on a ticket: entries by others after it are new
-- to them (the bell). An entry id, not a time: two things in the same second stay apart.
CREATE TABLE ticket_reads (
    id            BIGINT   NOT NULL AUTO_INCREMENT,
    ticket_id     BIGINT   NOT NULL,
    user_id       BIGINT   NOT NULL,
    last_entry_id BIGINT   NOT NULL,
    seen_at       DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ticket_reads (ticket_id, user_id),
    INDEX idx_ticket_reads_user (user_id),
    CONSTRAINT fk_ticket_reads_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_reads_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

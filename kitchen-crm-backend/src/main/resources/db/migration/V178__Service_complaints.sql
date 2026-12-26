-- Service: customer complaints after sales. The customer phones (or sends a WhatsApp, or says so on
-- a visit) and a staff member registers it here; it goes OPEN -> IN_PROGRESS -> RESOLVED, and can be
-- reopened. Notes, photos and voice messages build a timeline, as on tickets. No charges.
-- New tables only: the previous jar does not know them and is not bothered by them.
CREATE TABLE service_complaints (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    customer_id      BIGINT       NOT NULL,
    project_type     VARCHAR(16)  NULL,               -- KITCHEN | WARDROBE (null: not said)
    category         VARCHAR(24)  NOT NULL,           -- HARDWARE | SHUTTER | COUNTERTOP | APPLIANCE | WATER | ELECTRICAL | FINISH | OTHER
    title            VARCHAR(160) NOT NULL,           -- what is wrong, in a line
    reported_via     VARCHAR(16)  NOT NULL,           -- PHONE | WHATSAPP | VISIT | OTHER
    status           VARCHAR(16)  NOT NULL,           -- OPEN | IN_PROGRESS | RESOLVED
    registered_by    BIGINT       NOT NULL,
    resolved_at      DATETIME     NULL,
    resolved_by      BIGINT       NULL,
    last_activity_at DATETIME     NOT NULL,
    last_activity_by BIGINT       NOT NULL,
    created_at       DATETIME     NOT NULL,
    updated_at       DATETIME     NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_service_complaints_status (status),
    INDEX idx_service_complaints_customer (customer_id),
    INDEX idx_service_complaints_activity (last_activity_at),
    CONSTRAINT fk_service_complaints_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_service_complaints_registered_by FOREIGN KEY (registered_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE service_complaint_entries (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT      NOT NULL,
    author_id    BIGINT      NOT NULL,
    action       VARCHAR(16) NOT NULL,                -- REGISTERED | NOTE | START | RESOLVE | REOPEN
    from_status  VARCHAR(16) NULL,
    to_status    VARCHAR(16) NULL,
    body         TEXT        NULL,
    created_at   DATETIME    NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_service_complaint_entries (complaint_id, id),
    CONSTRAINT fk_service_complaint_entries_complaint FOREIGN KEY (complaint_id) REFERENCES service_complaints (id) ON DELETE CASCADE,
    CONSTRAINT fk_service_complaint_entries_author FOREIGN KEY (author_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE service_complaint_attachments (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT      NOT NULL,
    entry_id     BIGINT      NOT NULL,
    kind         VARCHAR(8)  NOT NULL,                -- IMAGE | AUDIO
    content_type VARCHAR(40) NOT NULL,
    size_bytes   INT         NOT NULL,
    seconds      INT         NULL,
    data         MEDIUMBLOB  NOT NULL,
    created_at   DATETIME    NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_service_complaint_attachments_entry (entry_id),
    INDEX idx_service_complaint_attachments_complaint (complaint_id),
    CONSTRAINT fk_service_complaint_attachments_complaint FOREIGN KEY (complaint_id) REFERENCES service_complaints (id) ON DELETE CASCADE,
    CONSTRAINT fk_service_complaint_attachments_entry FOREIGN KEY (entry_id) REFERENCES service_complaint_entries (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

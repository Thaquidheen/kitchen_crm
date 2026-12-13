-- A photo taken with the phone's camera at each check-in and check-out.
--
-- attendance_photos keeps the pictures themselves (small JPEGs, tens of kilobytes) in the database
-- and not in the uploads folder: files under /uploads can be opened by anyone who has the address,
-- and these are pictures of staff. They are only given out through the API, to the person and to
-- whoever may see the register. Being rows they are also written together with the check-in, are in
-- the database backup, and go with the day's record or the person when either is deleted (cascade).
--
-- attendance_records points at the day's current photos (check_in_photo_id, check_out_photo_id), or
-- says why there is none (DENIED, UNAVAILABLE ...). All four empty: a day from before photos, or
-- times set by hand. The ids carry no foreign key on purpose, so deleting a record stays one step.
--
-- Rollback safety: additive only, numbered above V170 (highest applied). A new table and nullable
-- columns the previous jar does not map: it validates and runs unchanged, check-ins then simply
-- have no photo.

CREATE TABLE attendance_photos (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    record_id  BIGINT      NOT NULL,
    moment     VARCHAR(3)  NOT NULL COMMENT 'IN or OUT',
    image      MEDIUMBLOB  NOT NULL COMMENT 'JPEG',
    taken_at   DATETIME    NOT NULL,
    INDEX idx_attendance_photos_record (record_id, moment),
    CONSTRAINT fk_attendance_photos_record FOREIGN KEY (record_id) REFERENCES attendance_records (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Photos taken at check-in and check-out';

ALTER TABLE attendance_records
    ADD COLUMN check_in_photo_id     BIGINT      NULL COMMENT 'attendance_photos.id of the check-in',
    ADD COLUMN check_in_photo_issue  VARCHAR(20) NULL COMMENT 'Why the check-in has no photo',
    ADD COLUMN check_out_photo_id    BIGINT      NULL COMMENT 'attendance_photos.id of the last check-out',
    ADD COLUMN check_out_photo_issue VARCHAR(20) NULL COMMENT 'Why the last check-out has no photo';

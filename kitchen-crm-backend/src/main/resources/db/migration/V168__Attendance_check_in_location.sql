-- Where staff were when they checked in and out, from the phone's GPS (the browser's location).
--
-- Never required: a check-in without a location still counts. When the phone gave none, the reason
-- is kept instead (location_issue): DENIED (location refused for the site), UNAVAILABLE (GPS off or
-- no fix), TIMEOUT, UNSUPPORTED (the browser has no location), NOT_SENT (an older screen that does
-- not ask) or INVALID (numbers that are not a place on earth). A row with a location has no issue.
-- Check-out works like its time: checking out again replaces the check-out location.
--
-- Whether a place was the office or outside it is worked out when it is read, against the office
-- location the administrator sets on the Settings tab (system_settings attendance.office_lat,
-- attendance.office_lng, attendance.office_radius_m); it is never stored. Rows from before this
-- change have neither a location nor an issue and are shown without one.
--
-- Rollback safety: additive only, numbered above V167 (highest applied). Nullable columns the
-- previous jar has no field for: it validates, reads and writes attendance_records unchanged
-- (its inserts leave them NULL). Rolled back, the locations stay stored and come back with the jar.

ALTER TABLE attendance_records
    ADD COLUMN check_in_lat             DECIMAL(9, 6) NULL AFTER check_out_note,
    ADD COLUMN check_in_lng             DECIMAL(9, 6) NULL AFTER check_in_lat,
    ADD COLUMN check_in_accuracy_m      INT           NULL AFTER check_in_lng,
    ADD COLUMN check_in_location_issue  VARCHAR(20)   NULL AFTER check_in_accuracy_m,
    ADD COLUMN check_out_lat            DECIMAL(9, 6) NULL AFTER check_in_location_issue,
    ADD COLUMN check_out_lng            DECIMAL(9, 6) NULL AFTER check_out_lat,
    ADD COLUMN check_out_accuracy_m     INT           NULL AFTER check_out_lng,
    ADD COLUMN check_out_location_issue VARCHAR(20)   NULL AFTER check_out_accuracy_m;

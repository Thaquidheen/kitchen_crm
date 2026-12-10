-- Paid leave per month, a staff member's own days off, and the place a check-in was done from.
--
-- attendance_staff_hours (V169) gets two more things a person can have of their own, both NULL for
-- "the office rule": paid_leave_days, how many days of approved leave a month are paid (the office
-- default is the Settings tab's attendance.paid_leave_days, 2 while unset), in whole or half days;
-- and weekly_off, their own days off as day names ("FRIDAY,SATURDAY"), for someone working abroad
-- whose week is not the office's. Which leave days are paid is worked out when a month is read:
-- approved leave on working days, in date order, is paid while the month's paid days last and
-- unpaid (loss of pay) after; never stored.
--
-- attendance_records gets the place of each check-in and check-out in words ("MG Road, Kochi"),
-- looked up from the stored position with OpenStreetMap when it is made, or later by a job while it
-- is missing. NULL when there is no position or the lookup has not succeeded. Positions themselves
-- stay in the V168 columns.
--
-- Rollback safety: additive only, numbered above V169 (highest applied). Nullable columns the
-- previous jar does not map: it validates and runs unchanged (someone's own paid days and days off
-- are then simply not applied, and places are not shown). Nothing is renamed or dropped.

ALTER TABLE attendance_staff_hours
    ADD COLUMN paid_leave_days DECIMAL(4,1) NULL COMMENT 'Own paid leave days a month; NULL = the office rule',
    ADD COLUMN weekly_off      VARCHAR(80)  NULL COMMENT 'Own days off, day names comma-separated; NULL = the office rule';

ALTER TABLE attendance_records
    ADD COLUMN check_in_place  VARCHAR(255) NULL COMMENT 'Where the check-in was done, in words (OpenStreetMap)',
    ADD COLUMN check_out_place VARCHAR(255) NULL COMMENT 'Where the last check-out was done, in words';

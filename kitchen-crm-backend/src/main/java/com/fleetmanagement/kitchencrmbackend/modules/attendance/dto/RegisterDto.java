package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** GET /register: everyone's month, one row per staff member, one cell per day. */
@Getter
@Setter
@NoArgsConstructor
public class RegisterDto {
    /** "2026-12" */
    private String month;
    /** The server's today: the column the screen highlights, whatever the browser's clock says. */
    private LocalDate today;
    /** Every date of the month, in order; each staff member's days line up with these. */
    private List<LocalDate> days = new ArrayList<>();
    /** The office holidays in the month. */
    private List<HolidayDto> holidays = new ArrayList<>();
    private List<Staff> staff = new ArrayList<>();

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Staff {
        private Long userId;
        private String name;
        private String staffTypeLabel;
        /**
         * False for an account made inactive since; it is listed only when it has days in the month,
         * and the days after its last check-in read AFTER_END (a dash), not absent.
         */
        private Boolean active;
        /** Their own hours ("12:00", "21:00"), both null when they keep the office hours. */
        private String workStart;
        private String workEnd;
        /** Works away from the office. */
        private Boolean remote;
        /** Their own days off (DayOfWeek names, may be empty); null when they keep the office's. */
        private List<String> ownWeeklyOff;
        /** Their own paid leave days a month; null when they keep the office's. */
        private BigDecimal ownPaidLeaveDays;
        private List<AttendanceDayDto> days = new ArrayList<>();
        private AttendanceTotalsDto totals;
    }
}

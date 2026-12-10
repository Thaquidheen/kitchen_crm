package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One leave request, for the person who asked and for whoever decides. */
@Getter
@Setter
@NoArgsConstructor
public class LeaveRequestDto {
    private Long id;
    private Long userId;
    private String name;
    private String staffTypeLabel;
    private LocalDate startDate;
    private LocalDate endDate;
    private Boolean halfDay;
    /** Calendar days asked for: end - start + 1, or 0.5 for a half day. */
    private BigDecimal days;
    /** The same without weekly offs and holidays: what the leave takes from working days. */
    private BigDecimal workingDays;
    /**
     * Of those working days, how many are paid and how many are without pay, by the month's paid leave
     * days and the person's other approved leave in date order. For a waiting request: what they would
     * be if it were approved now. Null for a refused or cancelled request.
     */
    private BigDecimal paidDays;
    private BigDecimal unpaidDays;
    private String reason;
    /** PENDING | APPROVED | REFUSED | CANCELLED */
    private String status;
    private String decidedByName;
    private LocalDateTime decidedAt;
    private String decisionNote;
    private LocalDateTime createdAt;
    /** The person who asked may still cancel it (pending, or approved and not started yet). */
    private Boolean canCancel;
}

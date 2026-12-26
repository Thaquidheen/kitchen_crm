package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** One staff member on the "Daily work" page: their check-in and check-out that day and their note. */
@Getter
@Setter
@NoArgsConstructor
public class DailyWorkRowDto {
    private Long userId;
    private String name;
    private String staffTypeLabel;
    private Boolean active;
    /** HH:mm, or null when they did not check in / out. */
    private String checkInAt;
    private String checkOutAt;
    /** Null when they wrote nothing that day. */
    private String summary;
    private LocalDateTime updatedAt;
    /** The day's voice message, when there is one (V176). */
    private Long voiceId;
    private Integer voiceSeconds;
}

package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A staff member's own summary of one day, as their screen shows it. */
@Getter
@Setter
@NoArgsConstructor
public class WorkSummaryDto {
    private LocalDate date;
    /** The server's today, so the screen can offer today and yesterday by the server's calendar. */
    private LocalDate today;
    /** False for the administrator, who does not keep attendance. */
    private Boolean staff;
    /** Empty string when nothing is written yet. */
    private String summary;
    private LocalDateTime updatedAt;
    /** Whether the person may still change this day's summary (today or yesterday). */
    private Boolean editable;
    private Integer maxChars;
    /** The day's voice message (V176), when there is one: its id for playing it, and its length. */
    private Long voiceId;
    private Integer voiceSeconds;
    private LocalDateTime voiceAt;
    /** The longest voice message kept, in seconds. */
    private Integer maxVoiceSeconds;
}

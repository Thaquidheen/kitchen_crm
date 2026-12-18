package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Save one's own summary. date: yyyy-MM-dd, today when left out. An empty summary removes the note. */
@Getter
@Setter
@NoArgsConstructor
public class WorkSummaryRequest {
    private String date;
    private String summary;
}

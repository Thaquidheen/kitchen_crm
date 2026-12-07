package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * PUT /api/v1/attendance/settings/office-location. Latitude and longitude both empty clear the office
 * location (check-ins then show where they were without saying office or outside).
 */
@Getter
@Setter
@NoArgsConstructor
public class OfficeLocationRequest {
    private Double latitude;
    private Double longitude;
    /** How far from that point still counts as the office, metres (50 to 5000; 200 when left out). */
    private Integer radiusMeters;
}

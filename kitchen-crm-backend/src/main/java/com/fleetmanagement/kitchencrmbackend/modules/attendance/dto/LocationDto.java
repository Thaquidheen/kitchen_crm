package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Where a check-in or check-out was done from. Left out (null) when there is nothing to say: a day
 * from before locations were kept, or one set by hand.
 */
@Getter
@Setter
@NoArgsConstructor
public class LocationDto {
    /** Degrees, six decimals; null when done without a location. */
    private Double latitude;
    private Double longitude;
    /** How far off the phone said it might be, metres; null when it did not say. */
    private Integer accuracyMeters;
    /** Metres from the office; null without a location or without an office location set. */
    private Integer distanceMeters;
    /**
     * OFFICE, OUTSIDE, NO_OFFICE (no office location set), NONE (done without a location) or REMOTE
     * (someone who works away from the office; with or without a location, never a distance).
     */
    private String place;
    /** Why there is no location (place NONE): DENIED, UNAVAILABLE, TIMEOUT, UNSUPPORTED, NOT_SENT, INVALID. */
    private String issue;
}

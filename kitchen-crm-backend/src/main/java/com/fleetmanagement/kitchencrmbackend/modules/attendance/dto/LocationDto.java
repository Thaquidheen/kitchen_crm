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
     * (done by someone who works remotely: no location asked for, kept on the check-in).
     */
    private String place;
    /** Why there is no location (place NONE): DENIED, UNAVAILABLE, TIMEOUT, UNSUPPORTED, NOT_SENT, INVALID. */
    private String issue;
    /**
     * The place in words ("MG Road, Kochi, India"), looked up from the position with OpenStreetMap;
     * null without a position or while the lookup has not succeeded.
     */
    private String address;
}

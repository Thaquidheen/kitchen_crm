package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The photo of a check-in or check-out: either its id (GET /attendance/photos/{id} gives the
 * picture) or why there is none. Left out (null) when there is nothing to say: a day from before
 * photos were taken, or one set by hand.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PhotoDto {
    private Long id;
    /** DENIED, UNAVAILABLE, TIMEOUT, UNSUPPORTED, NOT_SENT or INVALID; null with a photo. */
    private String issue;
}

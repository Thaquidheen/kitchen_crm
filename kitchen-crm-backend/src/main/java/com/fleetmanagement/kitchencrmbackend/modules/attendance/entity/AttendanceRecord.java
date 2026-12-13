package com.fleetmanagement.kitchencrmbackend.modules.attendance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One person's attendance on one day (V167): the first check-in and the last check-out, both from
 * the server clock. The person is kept as a plain id: the database removes these rows when the user
 * is deleted for good. A row someone set by hand carries who did it, when and why.
 *
 * <p>Updated column by column (DynamicUpdate): the place in words is written onto the row by a
 * background thread ({@link com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendancePlaces}),
 * and a check-out saved in the meantime must not put the whole row back without it.
 */
@Entity
@DynamicUpdate
@Table(name = "attendance_records")
@Getter
@Setter
@NoArgsConstructor
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "check_in_at")
    private LocalDateTime checkInAt;

    @Column(name = "check_out_at")
    private LocalDateTime checkOutAt;

    @Column(name = "check_in_note")
    private String checkInNote;

    @Column(name = "check_out_note")
    private String checkOutNote;

    // Where the phone was (V168). Either a location or the reason there is none; both empty on
    // rows from before locations were kept, and on days set by hand.
    @Column(name = "check_in_lat", precision = 9, scale = 6)
    private BigDecimal checkInLat;

    @Column(name = "check_in_lng", precision = 9, scale = 6)
    private BigDecimal checkInLng;

    @Column(name = "check_in_accuracy_m")
    private Integer checkInAccuracyM;

    @Column(name = "check_in_location_issue")
    private String checkInLocationIssue;

    @Column(name = "check_out_lat", precision = 9, scale = 6)
    private BigDecimal checkOutLat;

    @Column(name = "check_out_lng", precision = 9, scale = 6)
    private BigDecimal checkOutLng;

    @Column(name = "check_out_accuracy_m")
    private Integer checkOutAccuracyM;

    @Column(name = "check_out_location_issue")
    private String checkOutLocationIssue;

    /** Where the check-in was done, in words ("MG Road, Kochi, India"), looked up from the position (V170). */
    @Column(name = "check_in_place")
    private String checkInPlace;

    @Column(name = "check_out_place")
    private String checkOutPlace;

    // The photo taken at each (V171, attendance_photos), or why there is none; both empty on rows
    // from before photos were taken, and on days set by hand.
    @Column(name = "check_in_photo_id")
    private Long checkInPhotoId;

    @Column(name = "check_in_photo_issue")
    private String checkInPhotoIssue;

    @Column(name = "check_out_photo_id")
    private Long checkOutPhotoId;

    @Column(name = "check_out_photo_issue")
    private String checkOutPhotoIssue;

    @Column(name = "corrected_by_user_id")
    private Long correctedByUserId;

    @Column(name = "corrected_by_name")
    private String correctedByName;

    @Column(name = "corrected_at")
    private LocalDateTime correctedAt;

    @Column(name = "correction_reason")
    private String correctionReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}

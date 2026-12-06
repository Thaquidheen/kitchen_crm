package com.fleetmanagement.kitchencrmbackend.modules.attendance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One person's attendance on one day (V167): the first check-in and the last check-out, both from
 * the server clock. The person is kept as a plain id: the database removes these rows when the user
 * is deleted for good. A row someone set by hand carries who did it, when and why.
 */
@Entity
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

package com.fleetmanagement.kitchencrmbackend.modules.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * The photo of one check-in or check-out (V171), a small JPEG. Deliberately not mapped from
 * AttendanceRecord: a register reads hundreds of records and must never read the pictures with them.
 * The database removes these rows with their record.
 */
@Entity
@Table(name = "attendance_photos")
@Getter
@Setter
@NoArgsConstructor
public class AttendancePhoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    /** IN or OUT */
    @Column(name = "moment", nullable = false, length = 3)
    private String moment;

    @Column(name = "image", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] image;

    @Column(name = "taken_at", nullable = false)
    private LocalDateTime takenAt;
}

package com.fleetmanagement.kitchencrmbackend.modules.attendance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** An office holiday (V167). One per date; the administrator keeps the list on the Settings tab. */
@Entity
@Table(name = "attendance_holidays")
@Getter
@Setter
@NoArgsConstructor
public class AttendanceHoliday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "holiday_date", nullable = false, unique = true)
    private LocalDate holidayDate;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}

package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceWorkSummaryVoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AttendanceWorkSummaryVoiceRepository extends JpaRepository<AttendanceWorkSummaryVoice, Long> {

    /** What a screen shows of a voice message: everything but the bytes. */
    interface Meta {
        Long getId();

        Long getUserId();

        LocalDate getWorkDate();

        Integer getSeconds();

        LocalDateTime getUpdatedAt();
    }

    Optional<AttendanceWorkSummaryVoice> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    @Query("SELECT v.id AS id, v.userId AS userId, v.workDate AS workDate, v.seconds AS seconds, v.updatedAt AS updatedAt "
            + "FROM AttendanceWorkSummaryVoice v WHERE v.userId = :userId AND v.workDate = :day")
    Optional<Meta> findMeta(@Param("userId") Long userId, @Param("day") LocalDate day);

    @Query("SELECT v.id AS id, v.userId AS userId, v.workDate AS workDate, v.seconds AS seconds, v.updatedAt AS updatedAt "
            + "FROM AttendanceWorkSummaryVoice v WHERE v.workDate = :day")
    List<Meta> findMetaByDay(@Param("day") LocalDate day);

    /** Removes the day's voice message without reading it. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AttendanceWorkSummaryVoice v WHERE v.userId = :userId AND v.workDate = :day")
    int deleteDay(@Param("userId") Long userId, @Param("day") LocalDate day);

    /** Whose voice message this is, without reading it. */
    @Query("SELECT v.userId FROM AttendanceWorkSummaryVoice v WHERE v.id = :id")
    Optional<Long> findOwner(@Param("id") Long id);
}

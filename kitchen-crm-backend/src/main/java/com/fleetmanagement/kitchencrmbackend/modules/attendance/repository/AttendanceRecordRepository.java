package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    @Query("SELECT r.id FROM AttendanceRecord r WHERE r.userId = :userId AND r.workDate = :date")
    Long findIdOf(@Param("userId") Long userId, @Param("date") LocalDate date);

    /** The record as it is now, held until the transaction ends (see AttendanceService.held). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM AttendanceRecord r WHERE r.id = :id")
    Optional<AttendanceRecord> findHeldById(@Param("id") Long id);

    /** Everyone's days in a range (a month of the register, or today's board). */
    List<AttendanceRecord> findByWorkDateBetween(LocalDate from, LocalDate to);

    List<AttendanceRecord> findByUserIdAndWorkDateBetween(Long userId, LocalDate from, LocalDate to);

    /** The first day anybody has a record: where attendance started while no start date is set. Null when none. */
    @Query("SELECT MIN(r.workDate) FROM AttendanceRecord r")
    LocalDate findFirstWorkDate();

    /** Recent check-ins and check-outs with a position and no place in words yet, newest first (see AttendancePlaces). */
    @Query("SELECT r FROM AttendanceRecord r WHERE r.workDate >= :since "
            + "AND ((r.checkInLat IS NOT NULL AND r.checkInPlace IS NULL) "
            + "OR (r.checkOutLat IS NOT NULL AND r.checkOutPlace IS NULL)) "
            + "ORDER BY r.workDate DESC, r.id DESC")
    List<AttendanceRecord> findWithoutPlaces(@Param("since") LocalDate since, Pageable page);

    /**
     * Writes the place of the check-in, only while its position is still the one looked up; nothing
     * else on the row is touched, so a check-out or a correction written meanwhile is not undone.
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE AttendanceRecord r SET r.checkInPlace = :place "
            + "WHERE r.id = :id AND r.checkInLat = :lat AND r.checkInLng = :lng")
    int setCheckInPlace(@Param("id") Long id, @Param("lat") BigDecimal lat, @Param("lng") BigDecimal lng,
                        @Param("place") String place);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE AttendanceRecord r SET r.checkOutPlace = :place "
            + "WHERE r.id = :id AND r.checkOutLat = :lat AND r.checkOutLng = :lng")
    int setCheckOutPlace(@Param("id") Long id, @Param("lat") BigDecimal lat, @Param("lng") BigDecimal lng,
                         @Param("place") String place);
}

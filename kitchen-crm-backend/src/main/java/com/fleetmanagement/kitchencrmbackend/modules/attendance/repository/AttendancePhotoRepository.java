package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendancePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AttendancePhotoRepository extends JpaRepository<AttendancePhoto, Long> {

    /** Whose photo it is; null when there is no such photo. Does not read the picture. */
    @Query("SELECT r.userId FROM AttendancePhoto p, AttendanceRecord r WHERE p.id = :id AND r.id = p.recordId")
    Long findOwner(@Param("id") Long id);

    /** Removes one photo without reading it. Runs in the caller's transaction. */
    @Modifying
    @Query("DELETE FROM AttendancePhoto p WHERE p.id = :id")
    int deleteUnread(@Param("id") Long id);
}

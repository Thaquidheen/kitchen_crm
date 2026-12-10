package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceRecordRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Writes the place in words on check-ins and check-outs (attendance_records.check_in_place and
 * check_out_place, V170), after the fact: a check-in is saved and answered at once, then one
 * background thread looks the position up ({@link PlaceLookup}) and writes the name on the record,
 * provided the position is still the one looked up. Every couple of minutes a sweep picks up recent
 * check-ins and check-outs still without a place (a lookup that failed, a restart in between).
 */
@Service
public class AttendancePlaces {

    private static final Logger log = LoggerFactory.getLogger(AttendancePlaces.class);

    /** How far back the sweep looks for places still missing. */
    static final int RECENT_DAYS = 7;
    /** At most this many records a sweep, a second apart each: under a minute of lookups. */
    static final int BATCH = 20;

    @Autowired
    private PlaceLookup lookup;
    @Autowired
    private AttendanceRecordRepository records;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "attendance-places");
        t.setDaemon(true);
        return t;
    });

    /** Looks the place up in the background and writes it on the record's check-in or check-out. */
    public void fillLater(Long recordId, boolean checkIn, BigDecimal latitude, BigDecimal longitude) {
        if (recordId == null || latitude == null || longitude == null || !lookup.enabled()) {
            return;
        }
        try {
            worker.execute(() -> {
                try {
                    fill(recordId, checkIn, latitude, longitude);
                } catch (RuntimeException e) {
                    log.warn("Could not write the place of record {}: {}", recordId, e.toString());
                }
            });
        } catch (RejectedExecutionException e) {
            // Shutting down: the sweep after the next start picks it up.
        }
    }

    private void fill(Long recordId, boolean checkIn, BigDecimal latitude, BigDecimal longitude) {
        String place = lookup.lookup(latitude, longitude);
        if (place == null) {
            return;
        }
        // Only onto the position looked up: a check-out moved since has a new position and no place.
        if (checkIn) {
            records.setCheckInPlace(recordId, latitude, longitude, place);
        } else {
            records.setCheckOutPlace(recordId, latitude, longitude, place);
        }
    }

    /** Recent check-ins and check-outs with a position and no place yet. */
    @Scheduled(fixedDelayString = "PT2M", initialDelayString = "PT1M")
    public void fillMissing() {
        if (!lookup.enabled() || lookup.paused()) {
            return;
        }
        LocalDate since = LocalDate.now().minusDays(RECENT_DAYS);
        for (AttendanceRecord r : records.findWithoutPlaces(since, PageRequest.of(0, BATCH))) {
            try {
                if (r.getCheckInLat() != null && r.getCheckInLng() != null && r.getCheckInPlace() == null) {
                    fill(r.getId(), true, r.getCheckInLat(), r.getCheckInLng());
                }
                if (r.getCheckOutLat() != null && r.getCheckOutLng() != null && r.getCheckOutPlace() == null) {
                    fill(r.getId(), false, r.getCheckOutLat(), r.getCheckOutLng());
                }
            } catch (RuntimeException e) {
                log.warn("Could not write the place of record {}: {}", r.getId(), e.toString());
            }
            if (lookup.paused()) {
                return;
            }
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}

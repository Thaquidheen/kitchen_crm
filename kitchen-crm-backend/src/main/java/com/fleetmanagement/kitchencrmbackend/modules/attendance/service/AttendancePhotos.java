package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendancePhoto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendancePhotoRepository;
import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Keeps the check-in and check-out photos, and decides who may look at one. */
@Service
public class AttendancePhotos {

    public static final String IN = "IN";
    public static final String OUT = "OUT";
    /** Also the answer for a photo someone may not see: which ids exist is nobody else's business. */
    public static final String NOT_FOUND = "Photo not found";

    @Autowired
    private AttendancePhotoRepository repository;
    @Autowired
    private PermissionService permissionService;

    /**
     * Makes this the record's only photo of that moment, and returns its id; with no image the old
     * one is just removed and null returned. Always part of saving the record itself.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long replace(Long recordId, String moment, byte[] image, LocalDateTime at) {
        repository.deleteOf(recordId, moment);
        if (image == null) {
            return null;
        }
        AttendancePhoto photo = new AttendancePhoto();
        photo.setRecordId(recordId);
        photo.setMoment(moment);
        photo.setImage(image);
        photo.setTakenAt(at);
        return repository.save(photo).getId();
    }

    /** The picture, for the person on it and for whoever may see the register; null for anyone else. */
    @Transactional(readOnly = true)
    public byte[] open(Long id, UserPrincipal user) {
        if (user == null) {
            return null;
        }
        Long owner = repository.findOwner(id);
        if (owner == null) {
            return null;
        }
        boolean allowed = owner.equals(user.getId()) || ViewerScope.isSuperAdmin(user)
                || permissionService.can(user, Permission.ATTENDANCE_REGISTER);
        return allowed ? repository.findById(id).map(AttendancePhoto::getImage).orElse(null) : null;
    }
}

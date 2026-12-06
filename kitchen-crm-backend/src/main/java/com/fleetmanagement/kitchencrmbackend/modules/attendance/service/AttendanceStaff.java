package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.auth.entity.Role;
import com.fleetmanagement.kitchencrmbackend.modules.auth.entity.User;
import com.fleetmanagement.kitchencrmbackend.modules.auth.repository.UserRepository;
import com.fleetmanagement.kitchencrmbackend.modules.permission.dto.PersonSummary;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Who attendance is about: every account that is not a super admin. The administrator does not
 * check in and is not in the register. Staff type names come from the Permissions page's own list,
 * so both pages always call a type the same.
 */
@Component
public class AttendanceStaff {

    /**
     * @param since the day the account was created: days before it are a dash, never absent
     */
    public record Person(Long id, String name, String staffTypeLabel, boolean active, LocalDate since) {
    }

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PermissionService permissionService;

    public static boolean isSuperAdmin(User user) {
        return user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> r.getName() == Role.RoleName.ROLE_SUPER_ADMIN);
    }

    /** Every staff member, active or not, by id. */
    @Transactional(readOnly = true)
    public Map<Long, Person> all() {
        Map<Long, String> labels = new HashMap<>();
        for (PersonSummary s : permissionService.people()) {
            labels.put(s.getUserId(), s.getStaffTypeLabel());
        }
        Map<Long, Person> out = new LinkedHashMap<>();
        for (User u : userRepository.findAll()) {
            if (!isSuperAdmin(u)) {
                out.put(u.getId(), person(u, labels.get(u.getId())));
            }
        }
        return out;
    }

    /**
     * One staff member, or null when there is no such account or it is a super admin. Without the
     * staff type's name: the check-in button asks this every few minutes for everyone, and needs no
     * more than the account.
     */
    @Transactional(readOnly = true)
    public Person one(Long userId) {
        User u = userId == null ? null : userRepository.findById(userId).orElse(null);
        return u == null || isSuperAdmin(u) ? null : person(u, null);
    }

    private static Person person(User u, String label) {
        return new Person(u.getId(), u.getName(), label, !Boolean.FALSE.equals(u.getActive()),
                u.getCreatedAt() == null ? null : u.getCreatedAt().toLocalDate());
    }
}

package com.fleetmanagement.kitchencrmbackend.modules.customer.entity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The customer's project types as they travel: a column holding "KITCHEN,WARDROBE" on one side,
 * a list of {@link Customer.ProjectType} on the wire on the other. Kept as a plain string column
 * (like kitchen_types) so the list filter is one LIKE and nothing clever has to be mapped.
 */
public final class ProjectTypes {

    /** What the screens are told when a customer is added or saved without a project type. */
    public static final String REQUIRED = "Choose the project type: Kitchen, Wardrobe or both";

    private ProjectTypes() {
    }

    /** The column value for these types, in enum order; null when nothing is chosen. */
    public static String format(Collection<Customer.ProjectType> types) {
        if (types == null) {
            return null;
        }
        EnumSet<Customer.ProjectType> set = EnumSet.noneOf(Customer.ProjectType.class);
        for (Customer.ProjectType t : types) {
            if (t != null) {
                set.add(t);
            }
        }
        return set.isEmpty() ? null : set.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    /**
     * The types held in a column value, in enum order. Tolerant: spaces, case and words it does not
     * know are ignored, so one odd row cannot stop a list from loading. Null or blank = none.
     */
    public static List<Customer.ProjectType> list(String column) {
        EnumSet<Customer.ProjectType> set = EnumSet.noneOf(Customer.ProjectType.class);
        if (column != null) {
            for (String part : column.split(",")) {
                String word = part.trim().toUpperCase(Locale.ROOT);
                if (word.isEmpty()) {
                    continue;
                }
                try {
                    set.add(Customer.ProjectType.valueOf(word));
                } catch (IllegalArgumentException ignored) {
                    // not a project type: left out
                }
            }
        }
        return new ArrayList<>(set);
    }

    /** True when the list sent with a customer names at least one project type. */
    public static boolean anyChosen(Collection<Customer.ProjectType> types) {
        return format(types) != null;
    }
}

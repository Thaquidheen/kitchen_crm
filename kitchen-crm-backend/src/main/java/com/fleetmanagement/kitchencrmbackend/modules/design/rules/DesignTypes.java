package com.fleetmanagement.kitchencrmbackend.modules.design.rules;

import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.ProjectTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * Which designs a customer has: one per project type (V175). A customer with Kitchen and Wardrobe
 * has a kitchen design and a wardrobe design, each with its own designer, versions and approval.
 * Plain functions, so they are tested without a database.
 */
public final class DesignTypes {

    public static final String KITCHEN = Customer.ProjectType.KITCHEN.name();
    public static final String WARDROBE = Customer.ProjectType.WARDROBE.name();

    public static final String CHOOSE = "Choose the kitchen design or the wardrobe design";

    private DesignTypes() {
    }

    /** The designs a customer should have, Kitchen first. A customer with no type set counts as Kitchen. */
    public static List<String> typesOf(String projectTypesColumn) {
        List<String> out = new ArrayList<>();
        for (Customer.ProjectType t : ProjectTypes.list(projectTypesColumn)) {
            out.add(t.name());
        }
        if (out.isEmpty()) {
            out.add(KITCHEN);
        }
        return out;
    }

    /**
     * The type of a design. A design without one (made by the previous jar during a rollback) is for
     * the customer's first type.
     */
    public static String typeOf(String designType, List<String> customerTypes) {
        String t = parse(designType);
        if (t != null) {
            return t;
        }
        return customerTypes == null || customerTypes.isEmpty() ? KITCHEN : customerTypes.get(0);
    }

    /** KITCHEN or WARDROBE from what a screen sent (any case, spaces), or null. */
    public static String parse(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim().toUpperCase();
        return KITCHEN.equals(t) || WARDROBE.equals(t) ? t : null;
    }

    /**
     * The type a request means: the one it names, or the customer's only one. Null when the
     * customer has both and none (or one they do not have) was named.
     */
    public static String resolve(String raw, List<String> customerTypes) {
        String t = parse(raw);
        if (t != null) {
            return customerTypes.contains(t) ? t : null;
        }
        return customerTypes.size() == 1 ? customerTypes.get(0) : null;
    }

    /** "kitchen" or "wardrobe", for sentences. */
    public static String word(String type) {
        return WARDROBE.equals(type) ? "wardrobe" : "kitchen";
    }

    /** "The design" for a customer with one design, "The wardrobe design" when they have two. */
    public static String theDesign(String type, int designCount) {
        return designCount > 1 ? "The " + word(type) + " design" : "The design";
    }
}

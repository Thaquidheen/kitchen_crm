package com.fleetmanagement.kitchencrmbackend.modules.customer.requirementsheet;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The items of the requirement sheet, from the company's paper checklist, in the order the sheet
 * shows them. The screens only show what this sends, so an item is added or renamed here alone.
 *
 * <p>Item keys are stored with every customer's answers: never change or reuse one. A label can
 * change freely. An item taken out later keeps its saved rows; they are just not shown any more.
 *
 * <p>Options are quick choices, in groups: one choice per group. An item with two sides to it (a
 * burner's size and whether it is built in) has two groups; most have one or none.
 */
public final class RequirementSheetCatalogue {

    public record Item(String key, String label, List<List<String>> options) {
    }

    public record Section(String key, String title, String hint, List<Item> items) {
    }

    /** The prefix of the keys of rows staff add themselves. Never used by a checklist item. */
    public static final String CUSTOM_PREFIX = "custom.";

    private static final List<String> SIZES = List.of("30 cm", "60 cm", "90 cm");
    private static final List<String> FITTING = List.of("Built-in", "Freestanding");

    public static final List<Section> SECTIONS = List.of(
            section("material", "Cabinet / Unit Material", null,
                    item("material.ss", "Stainless Steel (SS)"),
                    item("material.boilo", "Boilo board")),
            section("units", "Kitchen Units", null,
                    item("units.sink", "Sink Unit"),
                    item("units.hob", "Hob Unit"),
                    item("units.tall", "Tall Units"),
                    item("units.crockery", "Crockery Units"),
                    item("units.open", "Open Units"),
                    item("units.loft", "Loft"),
                    item("units.loft_frame", "Loft Frame Structure")),
            section("accessories", "Accessories", null,
                    item("accessories.tall_shutter", "Tall Shutter"),
                    item("accessories.pantry_units", "Pantry Units"),
                    item("accessories.pantry_pullout", "Pantry Pullout"),
                    item("accessories.space_tower", "Space Tower"),
                    item("accessories.ladder_pullout", "Ladder Pullout"),
                    item("accessories.towel_pullout", "Towel Pullout"),
                    item("accessories.bottle_pullout", "Bottle Pullout"),
                    item("accessories.drawers", "Drawers"),
                    item("accessories.normal_shutters", "Normal Shutters"),
                    item("accessories.gtpt", "GTPT"),
                    item("accessories.pullout_waste_bin", "Pullout Waste Bin"),
                    item("accessories.round_waste_bin", "Round Waste Bin"),
                    item("accessories.cutlery_unit", "Cutlery Unit"),
                    item("accessories.canister_set", "Canister Set"),
                    item("accessories.bi_fold", "Bi-Fold"),
                    item("accessories.lift_up", "Lift-Up"),
                    item("accessories.detergent_holder", "Detergent Holder"),
                    item("accessories.detergent_pullout", "Detergent Pullout"),
                    item("accessories.magic_corner", "Magic Corner"),
                    item("accessories.pulldown_gtpt", "Pulldown GTPT"),
                    item("accessories.imove_pulldown", "iMove Pulldown")),
            section("sink", "Sink Type", null,
                    item("sink.single", "Single Bowl"),
                    item("sink.single_drain", "Single Bowl with Drain Board"),
                    item("sink.double", "Double Bowl"),
                    item("sink.double_drain", "Double Bowl with Drain Board"),
                    item("sink.countertop_gtpt", "Countertop GTPT")),
            section("appliances", "Appliances", null,
                    item("appliances.hood", "Hood", List.of("Flat", "Inclined", "Ceiling", "Downdraft")),
                    item("appliances.burner", "Burner", SIZES, FITTING),
                    item("appliances.induction", "Induction", SIZES, FITTING),
                    item("appliances.fridge", "Fridge", List.of("Side-by-Side", "Single Door", "Built-in")),
                    item("appliances.washing_machine", "Washing Machine"),
                    item("appliances.oven", "Oven", FITTING),
                    item("appliances.microwave", "Microwave", FITTING),
                    item("appliances.dishwasher", "Dishwasher", FITTING),
                    item("appliances.purifier", "Purifier", List.of("Countertop", "Bottom Counter"))),
            section("design", "Design", null,
                    item("design.type", "Design Type", List.of("Modern", "Classic"))),
            section("door_material", "Door Material", null,
                    item("door_material.boilo", "Boilo Board"),
                    item("door_material.aluminium_glass", "Aluminium frame with Glass")),
            section("door_finish", "Door Finish", null,
                    item("door_finish.acrylic_15", "Acrylic 1.5 mm"),
                    item("door_finish.laminate", "Laminate"),
                    item("door_finish.luvih", "Luvih"),
                    item("door_finish.acrylic_2", "Acrylic 2 mm"),
                    item("door_finish.acrylic_3", "Acrylic 3 mm"),
                    item("door_finish.pu", "PU"),
                    item("door_finish.framed_laminate", "Framed Shutter with Laminate"),
                    item("door_finish.lacquered_glass", "Lacquered Glass"),
                    item("door_finish.black_glass", "Black Painted Glass"),
                    item("door_finish.ceramic", "Ceramic")),
            section("surface", "Surface Finish", null,
                    item("surface.matt", "Matt"),
                    item("surface.glossy", "Glossy")),
            // Nothing fixed here: whatever else the client asked for is added as custom rows.
            section("special", "Special Requirements", "Anything else the client asked for"));

    /** The kitchen checklist (the sheet every customer had before V177). */
    public static final String KITCHEN = "KITCHEN";
    /** The wardrobe checklist (V177; the owner's list, 2026-12-26). */
    public static final String WARDROBE = "WARDROBE";

    public static final List<Section> WARDROBE_SECTIONS = List.of(
            section("w_type", "Wardrobe Type", null,
                    item("w_type.hinged", "Hinged Doors"),
                    item("w_type.sliding", "Sliding Doors"),
                    item("w_type.walk_in", "Walk-in Wardrobe"),
                    item("w_type.open", "Open Wardrobe")),
            section("w_material", "Carcass Material", null,
                    item("w_material.boilo", "Boilo board"),
                    item("w_material.plywood", "Plywood"),
                    item("w_material.ss", "Stainless Steel (SS)")),
            section("w_fittings", "Internal Fittings", null,
                    item("w_fittings.hanging_rail", "Hanging Rail"),
                    item("w_fittings.shelves", "Shelves"),
                    item("w_fittings.drawers", "Drawers"),
                    item("w_fittings.trouser_pullout", "Trouser Pull-out"),
                    item("w_fittings.tie_belt", "Tie & Belt Organiser"),
                    item("w_fittings.jewellery_tray", "Jewellery Tray"),
                    item("w_fittings.shoe_rack", "Shoe Rack"),
                    item("w_fittings.locker", "Locker"),
                    item("w_fittings.saree_pullout", "Saree Pull-out"),
                    item("w_fittings.mirror_pullout", "Mirror Pull-out"),
                    item("w_fittings.loft", "Loft")),
            section("w_extras", "Extras", null,
                    item("w_extras.shutter_mirror", "Mirror on Shutter"),
                    item("w_extras.dressing_unit", "Dressing Unit"),
                    item("w_extras.study_table", "Study Table"),
                    item("w_extras.tv_unit", "TV Unit"),
                    item("w_extras.profile_led", "Profile LED Light"),
                    item("w_extras.sensor_light", "Sensor Light")),
            section("w_handles", "Handles", null,
                    item("w_handles.profile", "Profile Handle"),
                    item("w_handles.knob", "Knob"),
                    item("w_handles.g_profile", "Handleless (G-profile)"),
                    item("w_handles.concealed", "Concealed Handle")),
            section("w_door_material", "Door Material", null,
                    item("w_door_material.boilo", "Boilo Board"),
                    item("w_door_material.aluminium_glass", "Aluminium frame with Glass")),
            section("w_door_finish", "Door Finish", null,
                    item("w_door_finish.acrylic_15", "Acrylic 1.5 mm"),
                    item("w_door_finish.laminate", "Laminate"),
                    item("w_door_finish.luvih", "Luvih"),
                    item("w_door_finish.acrylic_2", "Acrylic 2 mm"),
                    item("w_door_finish.acrylic_3", "Acrylic 3 mm"),
                    item("w_door_finish.pu", "PU"),
                    item("w_door_finish.framed_laminate", "Framed Shutter with Laminate"),
                    item("w_door_finish.lacquered_glass", "Lacquered Glass"),
                    item("w_door_finish.black_glass", "Black Painted Glass"),
                    item("w_door_finish.ceramic", "Ceramic")),
            section("w_surface", "Surface Finish", null,
                    item("w_surface.matt", "Matt"),
                    item("w_surface.glossy", "Glossy")),
            section("w_special", "Special Requirements", "Anything else the client asked for"));

    /** One kind's checklist, looked up by key. */
    public record Catalogue(List<Section> sections, Map<String, Section> sectionByKey, Map<String, Item> itemByKey,
                            Map<String, String> sectionOfItem) {
        public Section section(String key) {
            return key == null ? null : sectionByKey.get(key);
        }

        public Item item(String key) {
            return key == null ? null : itemByKey.get(key);
        }

        public String sectionOf(String itemKey) {
            return itemKey == null ? null : sectionOfItem.get(itemKey);
        }
    }

    private static Catalogue catalogue(List<Section> sections) {
        Map<String, Section> bySection = new LinkedHashMap<>();
        Map<String, Item> byItem = new LinkedHashMap<>();
        Map<String, String> sectionOf = new LinkedHashMap<>();
        for (Section s : sections) {
            bySection.put(s.key(), s);
            for (Item i : s.items()) {
                if (byItem.put(i.key(), i) != null || i.key().startsWith(CUSTOM_PREFIX)) {
                    throw new IllegalStateException("Requirement sheet item key used twice or reserved: " + i.key());
                }
                sectionOf.put(i.key(), s.key());
            }
        }
        return new Catalogue(sections, bySection, byItem, sectionOf);
    }

    private static final Catalogue KITCHEN_CATALOGUE = catalogue(SECTIONS);
    private static final Catalogue WARDROBE_CATALOGUE = catalogue(WARDROBE_SECTIONS);

    /** The checklist of a kind of sheet: WARDROBE, or the kitchen one for anything else. */
    public static Catalogue of(String kind) {
        return WARDROBE.equals(kind) ? WARDROBE_CATALOGUE : KITCHEN_CATALOGUE;
    }

    private static final Map<String, Section> SECTION_BY_KEY = new LinkedHashMap<>();
    private static final Map<String, Item> ITEM_BY_KEY = new LinkedHashMap<>();
    private static final Map<String, String> SECTION_OF_ITEM = new LinkedHashMap<>();

    static {
        for (Section s : SECTIONS) {
            SECTION_BY_KEY.put(s.key(), s);
            for (Item i : s.items()) {
                if (ITEM_BY_KEY.put(i.key(), i) != null || i.key().startsWith(CUSTOM_PREFIX)) {
                    // A key used twice would make two items share one saved answer.
                    throw new IllegalStateException("Requirement sheet item key used twice or reserved: " + i.key());
                }
                SECTION_OF_ITEM.put(i.key(), s.key());
            }
        }
    }

    private RequirementSheetCatalogue() {
    }

    /** The section with this key, or null. */
    public static Section section(String key) {
        return key == null ? null : SECTION_BY_KEY.get(key);
    }

    /** The checklist item with this key, or null (a custom row is never one). */
    public static Item item(String key) {
        return key == null ? null : ITEM_BY_KEY.get(key);
    }

    /** The section of a checklist item, or null. */
    public static String sectionOf(String itemKey) {
        return itemKey == null ? null : SECTION_OF_ITEM.get(itemKey);
    }

    public static boolean isCustomKey(String key) {
        return key != null && key.startsWith(CUSTOM_PREFIX);
    }

    private static Section section(String key, String title, String hint, Item... items) {
        return new Section(key, title, hint, List.of(items));
    }

    @SafeVarargs
    private static Item item(String key, String label, List<String>... groups) {
        return new Item(key, label, Arrays.stream(groups).map(List::copyOf).toList());
    }
}

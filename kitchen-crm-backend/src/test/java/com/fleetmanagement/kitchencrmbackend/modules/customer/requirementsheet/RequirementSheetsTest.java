package com.fleetmanagement.kitchencrmbackend.modules.customer.requirementsheet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class RequirementSheetsTest {

    @Test
    void theFirstKitchenSheetKeepsItsKeysAsTheyWere() {
        assertNull(RequirementSheetService.sheetIdOf("units.sink"));
        assertNull(RequirementSheetService.sheetIdOf("custom.ab12cd34"));
        assertEquals("units.sink", RequirementSheetService.strip("units.sink"));
    }

    @Test
    void anAddedSheetsRowsCarryItsId() {
        assertEquals(12L, RequirementSheetService.sheetIdOf("s12:units.sink"));
        assertEquals("units.sink", RequirementSheetService.strip("s12:units.sink"));
        assertEquals("custom.ab12cd34", RequirementSheetService.strip("s7:custom.ab12cd34"));
        // Only a real prefix counts.
        assertNull(RequirementSheetService.sheetIdOf("sink:units"));
        assertNull(RequirementSheetService.sheetIdOf("s:units.sink"));
        assertEquals("xs12:units", RequirementSheetService.strip("xs12:units"));
    }

    @Test
    void eachKindHasItsOwnChecklist() {
        RequirementSheetCatalogue.Catalogue kitchen = RequirementSheetCatalogue.of("KITCHEN");
        RequirementSheetCatalogue.Catalogue wardrobe = RequirementSheetCatalogue.of("WARDROBE");
        assertNotNull(kitchen.item("units.sink"));
        assertNull(kitchen.item("w_fittings.shoe_rack"));
        assertNotNull(wardrobe.item("w_fittings.shoe_rack"));
        assertNull(wardrobe.item("units.sink"));
        assertEquals("w_fittings", wardrobe.sectionOf("w_fittings.trouser_pullout"));
        assertEquals("Wardrobe Type", wardrobe.sections().get(0).title());
        assertEquals("Special Requirements", wardrobe.sections().get(wardrobe.sections().size() - 1).title());
        // Anything unknown is the kitchen list (every sheet before V177).
        assertSame(kitchen, RequirementSheetCatalogue.of(null));
        assertSame(kitchen, RequirementSheetCatalogue.of("SOFA"));
    }
}

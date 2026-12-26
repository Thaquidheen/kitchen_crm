package com.fleetmanagement.kitchencrmbackend.modules.design;

import com.fleetmanagement.kitchencrmbackend.modules.design.rules.DesignTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DesignTypesTest {

    @Test
    void oneDesignPerProjectTypeKitchenFirst() {
        assertEquals(List.of("KITCHEN"), DesignTypes.typesOf("KITCHEN"));
        assertEquals(List.of("WARDROBE"), DesignTypes.typesOf("WARDROBE"));
        assertEquals(List.of("KITCHEN", "WARDROBE"), DesignTypes.typesOf("WARDROBE,KITCHEN"));
        // Nothing set (older rows): a kitchen design.
        assertEquals(List.of("KITCHEN"), DesignTypes.typesOf(null));
        assertEquals(List.of("KITCHEN"), DesignTypes.typesOf(""));
    }

    @Test
    void aDesignWithoutTypeIsForTheCustomersFirst() {
        assertEquals("WARDROBE", DesignTypes.typeOf("WARDROBE", List.of("KITCHEN", "WARDROBE")));
        assertEquals("KITCHEN", DesignTypes.typeOf(null, List.of("KITCHEN", "WARDROBE")));
        assertEquals("WARDROBE", DesignTypes.typeOf(null, List.of("WARDROBE")));
        assertEquals("KITCHEN", DesignTypes.typeOf("  kitchen ", List.of("WARDROBE")));
        assertEquals("KITCHEN", DesignTypes.typeOf("sofa", List.of()));
    }

    @Test
    void whichDesignARequestMeans() {
        List<String> both = List.of("KITCHEN", "WARDROBE");
        assertEquals("WARDROBE", DesignTypes.resolve("wardrobe", both));
        assertNull(DesignTypes.resolve(null, both), "a customer with both has to say which");
        assertEquals("WARDROBE", DesignTypes.resolve(null, List.of("WARDROBE")));
        assertNull(DesignTypes.resolve("WARDROBE", List.of("KITCHEN")), "not one of theirs");
        assertNull(DesignTypes.resolve("TV_UNIT", both));
    }

    @Test
    void wordsForSentences() {
        assertEquals("wardrobe", DesignTypes.word("WARDROBE"));
        assertEquals("kitchen", DesignTypes.word("KITCHEN"));
        assertEquals("The design", DesignTypes.theDesign("WARDROBE", 1));
        assertEquals("The wardrobe design", DesignTypes.theDesign("WARDROBE", 2));
    }
}

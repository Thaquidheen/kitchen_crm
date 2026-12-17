package com.fleetmanagement.kitchencrmbackend.modules.customer;

import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer.ProjectType;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.ProjectTypes;
import com.fleetmanagement.kitchencrmbackend.modules.customer.repository.CustomerSpecifications;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a customer's project types are stored, read back and filtered on. */
class ProjectTypesTest {

    @Test
    void storedInEnumOrderWhateverOrderTheyWereTicked() {
        assertEquals("KITCHEN,WARDROBE", ProjectTypes.format(List.of(ProjectType.WARDROBE, ProjectType.KITCHEN)));
        assertEquals("WARDROBE", ProjectTypes.format(List.of(ProjectType.WARDROBE, ProjectType.WARDROBE)));
        assertEquals("KITCHEN", ProjectTypes.format(List.of(ProjectType.KITCHEN)));
    }

    @Test
    void nothingChosenIsStoredAsNothing() {
        assertNull(ProjectTypes.format(null));
        assertNull(ProjectTypes.format(List.of()));
        java.util.List<ProjectType> withNull = new java.util.ArrayList<>();
        withNull.add(null);
        assertNull(ProjectTypes.format(withNull));
        assertFalse(ProjectTypes.anyChosen(List.of()));
        assertTrue(ProjectTypes.anyChosen(List.of(ProjectType.KITCHEN)));
    }

    @Test
    void readBackInOrderAndForgivingOfOddRows() {
        assertEquals(List.of(ProjectType.KITCHEN, ProjectType.WARDROBE), ProjectTypes.list("WARDROBE, kitchen"));
        assertEquals(List.of(ProjectType.WARDROBE), ProjectTypes.list("wardrobe,,PANTRY , "));
        assertEquals(List.of(), ProjectTypes.list(null));
        assertEquals(List.of(), ProjectTypes.list("   "));
        assertEquals(List.of(), ProjectTypes.list("Modular"));
    }

    @Test
    void aWordFromTheScreensIsReadForgivingly() {
        assertEquals(ProjectType.WARDROBE, ProjectType.fromWord(" wardrobe "));
        assertEquals(ProjectType.KITCHEN, ProjectType.fromWord("KITCHEN"));
        assertNull(ProjectType.fromWord("PANTRY"));
        assertNull(ProjectType.fromWord(""));
        assertNull(ProjectType.fromWord(null));
        // ...and a list with only such words counts as nothing chosen, so it is refused with the reason.
        java.util.List<ProjectType> unknown = new java.util.ArrayList<>();
        unknown.add(ProjectType.fromWord("PANTRY"));
        assertFalse(ProjectTypes.anyChosen(unknown));
    }

    @Test
    void roundTrip() {
        String column = ProjectTypes.format(List.of(ProjectType.KITCHEN, ProjectType.WARDROBE));
        assertEquals(List.of(ProjectType.KITCHEN, ProjectType.WARDROBE), ProjectTypes.list(column));
    }

    @Test
    void theFilterWordsTheScreensSend() {
        assertEquals(CustomerSpecifications.ProjectTypeFilter.KITCHEN, CustomerSpecifications.projectTypeFilter("KITCHEN"));
        assertEquals(CustomerSpecifications.ProjectTypeFilter.WARDROBE, CustomerSpecifications.projectTypeFilter(" wardrobe "));
        assertEquals(CustomerSpecifications.ProjectTypeFilter.BOTH, CustomerSpecifications.projectTypeFilter("BOTH"));
        assertEquals(CustomerSpecifications.ProjectTypeFilter.NONE, CustomerSpecifications.projectTypeFilter("NONE"));
        // Anything else, or nothing, is no filter at all: the list must not come back empty over a typo.
        assertNull(CustomerSpecifications.projectTypeFilter(null));
        assertNull(CustomerSpecifications.projectTypeFilter(""));
        assertNull(CustomerSpecifications.projectTypeFilter("ALL"));
        assertNull(CustomerSpecifications.projectTypeFilter("PANTRY"));
    }
}

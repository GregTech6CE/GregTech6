package gregtech.compat.common.dynamic.families;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import org.junit.jupiter.api.Test;

/**
 * Registry-free checks for {@link ManualToolRecipeFamily}. Rows, summaries and recipe transfer need the
 * GT item registries and are covered by {@code ManualToolRecipeFamilyTests} (GameTest).
 */
final class ManualToolRecipeFamilyTest {
    private final ManualToolRecipeFamily family = new ManualToolRecipeFamily();

    @Test
    void identifiesAsFocusExactManualToolFamily() {
        assertEquals("manual_tools", family.familyId());
        assertEquals(ManualToolRecipeFamily.FAMILY_ID, family.familyId());
        assertEquals(DynamicRecipeFamily.Tier.TIER_2_FOCUS_EXACT, family.tier());
    }

    @Test
    void emptyFocusesResolveNothingInEitherDirection() {
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).isEmpty());
        assertFalse(
                family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).replaceStaticSummaries());
    }
}

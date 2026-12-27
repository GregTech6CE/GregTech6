package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.compat.common.dynamic.families.ManualToolRecipeFamily;
import java.util.List;
import org.junit.jupiter.api.Test;

final class DynamicViewerFamiliesTest {
    @Test
    void registersBothToolFamiliesOnce() {
        var registry = new DynamicLookupRegistry();
        DynamicViewerFamilies.ensureRegistered(registry);
        var manual = registry.family(ManualToolRecipeFamily.FAMILY_ID);
        var electric = registry.family(ElectricToolRecipeFamily.FAMILY_ID);

        DynamicViewerFamilies.ensureRegistered(registry);
        DynamicViewerFamilies.ensureRegistered(registry);

        assertEquals(
                List.of(ManualToolRecipeFamily.FAMILY_ID, ElectricToolRecipeFamily.FAMILY_ID),
                registry.families().stream().map(DynamicRecipeFamily::familyId).toList());
        assertSame(manual, registry.family(ManualToolRecipeFamily.FAMILY_ID), "reloads keep the manual instance");
        assertSame(electric, registry.family(ElectricToolRecipeFamily.FAMILY_ID), "reloads keep the electric instance");
    }
}

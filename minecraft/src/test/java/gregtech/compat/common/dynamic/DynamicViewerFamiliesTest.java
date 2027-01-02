package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.compat.common.dynamic.families.FormConversionRecipeFamily;
import gregtech.compat.common.dynamic.families.HandMaterialRecipeFamily;
import gregtech.compat.common.dynamic.families.ManualToolRecipeFamily;
import gregtech.compat.common.dynamic.families.OriginalHandCraftingRecipeFamily;
import gregtech.compat.common.dynamic.families.StoneCraftingRecipeFamily;
import gregtech.compat.common.dynamic.families.ToolRepairRecipeFamily;
import gregtech.compat.common.dynamic.families.WireSizeRecipeFamily;
import gregtech.compat.common.dynamic.families.WoodenBucketLookupFamily;
import java.util.List;
import org.junit.jupiter.api.Test;

final class DynamicViewerFamiliesTest {
    @Test
    void registersAllBuiltInFamiliesOnce() {
        var registry = new DynamicLookupRegistry();
        DynamicViewerFamilies.ensureRegistered(registry);
        var manual = registry.family(ManualToolRecipeFamily.FAMILY_ID);
        var electric = registry.family(ElectricToolRecipeFamily.FAMILY_ID);
        var wireSize = registry.family(WireSizeRecipeFamily.FAMILY_ID);
        var formConversion = registry.family(FormConversionRecipeFamily.FAMILY_ID);
        var handMaterial = registry.family(HandMaterialRecipeFamily.FAMILY_ID);
        var originalHand = registry.family(OriginalHandCraftingRecipeFamily.FAMILY_ID);
        var stoneCrafting = registry.family(StoneCraftingRecipeFamily.FAMILY_ID);
        var woodenBucket = registry.family(WoodenBucketLookupFamily.FAMILY_ID);
        var toolRepair = registry.family(ToolRepairRecipeFamily.FAMILY_ID);

        DynamicViewerFamilies.ensureRegistered(registry);
        DynamicViewerFamilies.ensureRegistered(registry);

        assertEquals(
                List.of(
                        ManualToolRecipeFamily.FAMILY_ID,
                        ElectricToolRecipeFamily.FAMILY_ID,
                        WireSizeRecipeFamily.FAMILY_ID,
                        FormConversionRecipeFamily.FAMILY_ID,
                        HandMaterialRecipeFamily.FAMILY_ID,
                        OriginalHandCraftingRecipeFamily.FAMILY_ID,
                        StoneCraftingRecipeFamily.FAMILY_ID,
                        WoodenBucketLookupFamily.FAMILY_ID,
                        ToolRepairRecipeFamily.FAMILY_ID),
                registry.families().stream().map(DynamicRecipeFamily::familyId).toList());
        assertSame(manual, registry.family(ManualToolRecipeFamily.FAMILY_ID), "reloads keep the manual instance");
        assertSame(electric, registry.family(ElectricToolRecipeFamily.FAMILY_ID), "reloads keep the electric instance");
        assertSame(wireSize, registry.family(WireSizeRecipeFamily.FAMILY_ID), "reloads keep the wire-size instance");
        assertSame(
                formConversion,
                registry.family(FormConversionRecipeFamily.FAMILY_ID),
                "reloads keep the form-conversion instance");
        assertSame(
                handMaterial,
                registry.family(HandMaterialRecipeFamily.FAMILY_ID),
                "reloads keep the hand-material instance");
        assertSame(
                originalHand,
                registry.family(OriginalHandCraftingRecipeFamily.FAMILY_ID),
                "reloads keep the original-hand-crafting instance");
        assertSame(
                stoneCrafting,
                registry.family(StoneCraftingRecipeFamily.FAMILY_ID),
                "reloads keep the stone-crafting instance");
        assertSame(
                woodenBucket,
                registry.family(WoodenBucketLookupFamily.FAMILY_ID),
                "reloads keep the wooden-bucket instance");
        assertSame(
                toolRepair, registry.family(ToolRepairRecipeFamily.FAMILY_ID), "reloads keep the tool-repair instance");
    }
}

package gregtech.compat.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gregtech.compat.dynamic.crafting.DynamicCraftingFamily;
import gregtech.compat.dynamic.crafting.families.ElectricToolCraftingFamily;
import gregtech.compat.dynamic.crafting.families.FormConversionCraftingFamily;
import gregtech.compat.dynamic.crafting.families.HandMaterialCraftingFamily;
import gregtech.compat.dynamic.crafting.families.ManualToolCraftingFamily;
import gregtech.compat.dynamic.crafting.families.OriginalHandCraftingFamily;
import gregtech.compat.dynamic.crafting.families.ToolRepairCraftingFamily;
import gregtech.compat.dynamic.crafting.families.WireSizeCraftingFamily;
import gregtech.compat.dynamic.crafting.families.WoodenBucketLookupCraftingFamily;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.compat.dynamic.machine.families.ArcWelderMachineFamily;
import java.util.List;
import org.junit.jupiter.api.Test;

final class DynamicViewerFamiliesTest {
    @Test
    void registersAllBuiltInFamiliesOnce() {
        var registry = new DynamicLookupRegistry();
        DynamicViewerFamilies.ensureRegistered(registry);
        var manual = registry.family(ManualToolCraftingFamily.FAMILY_ID);
        var electric = registry.family(ElectricToolCraftingFamily.FAMILY_ID);
        var wireSize = registry.family(WireSizeCraftingFamily.FAMILY_ID);
        var formConversion = registry.family(FormConversionCraftingFamily.FAMILY_ID);
        var handMaterial = registry.family(HandMaterialCraftingFamily.FAMILY_ID);
        var originalHand = registry.family(OriginalHandCraftingFamily.FAMILY_ID);
        var woodenBucket = registry.family(WoodenBucketLookupCraftingFamily.FAMILY_ID);
        var toolRepair = registry.family(ToolRepairCraftingFamily.FAMILY_ID);
        var arcWelder = registry.machineFamily(ArcWelderMachineFamily.FAMILY_ID);

        DynamicViewerFamilies.ensureRegistered(registry);
        DynamicViewerFamilies.ensureRegistered(registry);

        assertEquals(
                List.of(
                        ManualToolCraftingFamily.FAMILY_ID,
                        ElectricToolCraftingFamily.FAMILY_ID,
                        WireSizeCraftingFamily.FAMILY_ID,
                        FormConversionCraftingFamily.FAMILY_ID,
                        HandMaterialCraftingFamily.FAMILY_ID,
                        OriginalHandCraftingFamily.FAMILY_ID,
                        WoodenBucketLookupCraftingFamily.FAMILY_ID,
                        ToolRepairCraftingFamily.FAMILY_ID),
                registry.families().stream()
                        .map(DynamicCraftingFamily::familyId)
                        .toList());
        assertEquals(
                List.of(ArcWelderMachineFamily.FAMILY_ID),
                registry.machineFamilies().stream()
                        .map(DynamicMachineFamily::familyId)
                        .toList());
        assertSame(manual, registry.family(ManualToolCraftingFamily.FAMILY_ID), "reloads keep the manual instance");
        assertSame(
                electric, registry.family(ElectricToolCraftingFamily.FAMILY_ID), "reloads keep the electric instance");
        assertSame(wireSize, registry.family(WireSizeCraftingFamily.FAMILY_ID), "reloads keep the wire-size instance");
        assertSame(
                formConversion,
                registry.family(FormConversionCraftingFamily.FAMILY_ID),
                "reloads keep the form-conversion instance");
        assertSame(
                handMaterial,
                registry.family(HandMaterialCraftingFamily.FAMILY_ID),
                "reloads keep the hand-material instance");
        assertSame(
                originalHand,
                registry.family(OriginalHandCraftingFamily.FAMILY_ID),
                "reloads keep the original-hand-crafting instance");
        assertSame(
                woodenBucket,
                registry.family(WoodenBucketLookupCraftingFamily.FAMILY_ID),
                "reloads keep the wooden-bucket instance");
        assertSame(
                toolRepair,
                registry.family(ToolRepairCraftingFamily.FAMILY_ID),
                "reloads keep the tool-repair instance");
        assertSame(
                arcWelder,
                registry.machineFamily(ArcWelderMachineFamily.FAMILY_ID),
                "reloads keep the arc-welder machine instance");
    }
}

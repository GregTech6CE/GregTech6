package gregtech.compat.dynamic;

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
import java.util.function.Supplier;

/**
 * Registers the built-in dynamic crafting and machine families into
 * {@link DynamicLookupRegistry#global()}.
 *
 * <p>Both viewer plugins call {@link #ensureRegistered()} on every reload. Families already present
 * keep their existing instance, so repeated reloads never duplicate or reset a family.</p>
 */
public final class DynamicViewerFamilies {
    private DynamicViewerFamilies() {}

    /** Registers every built-in family that {@link DynamicLookupRegistry#global()} does not hold yet. */
    public static void ensureRegistered() {
        ensureRegistered(DynamicLookupRegistry.global());
    }

    static void ensureRegistered(DynamicLookupRegistry registry) {
        registerCrafting(registry, ManualToolCraftingFamily.FAMILY_ID, ManualToolCraftingFamily::new);
        registerCrafting(registry, ElectricToolCraftingFamily.FAMILY_ID, ElectricToolCraftingFamily::new);
        registerCrafting(registry, WireSizeCraftingFamily.FAMILY_ID, WireSizeCraftingFamily::new);
        registerCrafting(registry, FormConversionCraftingFamily.FAMILY_ID, FormConversionCraftingFamily::new);
        registerCrafting(registry, HandMaterialCraftingFamily.FAMILY_ID, HandMaterialCraftingFamily::new);
        registerCrafting(registry, OriginalHandCraftingFamily.FAMILY_ID, OriginalHandCraftingFamily::new);
        registerCrafting(registry, WoodenBucketLookupCraftingFamily.FAMILY_ID, WoodenBucketLookupCraftingFamily::new);
        registerCrafting(registry, ToolRepairCraftingFamily.FAMILY_ID, ToolRepairCraftingFamily::new);

        registerMachine(registry, ArcWelderMachineFamily.FAMILY_ID, ArcWelderMachineFamily::new);
    }

    private static void registerCrafting(
            DynamicLookupRegistry registry, String familyId, Supplier<DynamicCraftingFamily> factory) {
        synchronized (registry) {
            if (registry.family(familyId) == null) registry.registerFamily(factory.get());
        }
    }

    private static void registerMachine(
            DynamicLookupRegistry registry, String familyId, Supplier<DynamicMachineFamily> factory) {
        synchronized (registry) {
            if (registry.machineFamily(familyId) == null) registry.registerMachineFamily(factory.get());
        }
    }
}

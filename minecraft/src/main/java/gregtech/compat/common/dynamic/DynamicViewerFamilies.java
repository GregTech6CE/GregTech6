package gregtech.compat.common.dynamic;

import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.compat.common.dynamic.families.FormConversionRecipeFamily;
import gregtech.compat.common.dynamic.families.HandMaterialRecipeFamily;
import gregtech.compat.common.dynamic.families.ManualToolRecipeFamily;
import gregtech.compat.common.dynamic.families.OriginalHandCraftingRecipeFamily;
import gregtech.compat.common.dynamic.families.StoneCraftingRecipeFamily;
import gregtech.compat.common.dynamic.families.ToolRepairRecipeFamily;
import gregtech.compat.common.dynamic.families.WireSizeRecipeFamily;
import gregtech.compat.common.dynamic.families.WoodenBucketLookupFamily;
import java.util.function.Supplier;

/**
 * Registers the built-in dynamic crafting families into {@link DynamicLookupRegistry#global()}.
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
        register(registry, ManualToolRecipeFamily.FAMILY_ID, ManualToolRecipeFamily::new);
        register(registry, ElectricToolRecipeFamily.FAMILY_ID, ElectricToolRecipeFamily::new);
        register(registry, WireSizeRecipeFamily.FAMILY_ID, WireSizeRecipeFamily::new);
        register(registry, FormConversionRecipeFamily.FAMILY_ID, FormConversionRecipeFamily::new);
        register(registry, HandMaterialRecipeFamily.FAMILY_ID, HandMaterialRecipeFamily::new);
        register(registry, OriginalHandCraftingRecipeFamily.FAMILY_ID, OriginalHandCraftingRecipeFamily::new);
        register(registry, StoneCraftingRecipeFamily.FAMILY_ID, StoneCraftingRecipeFamily::new);
        register(registry, WoodenBucketLookupFamily.FAMILY_ID, WoodenBucketLookupFamily::new);
        register(registry, ToolRepairRecipeFamily.FAMILY_ID, ToolRepairRecipeFamily::new);
    }

    private static void register(
            DynamicLookupRegistry registry, String familyId, Supplier<DynamicRecipeFamily> factory) {
        synchronized (registry) {
            if (registry.family(familyId) == null) registry.registerFamily(factory.get());
        }
    }
}

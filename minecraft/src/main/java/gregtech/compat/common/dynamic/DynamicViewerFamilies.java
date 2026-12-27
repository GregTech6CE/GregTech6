package gregtech.compat.common.dynamic;

import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.compat.common.dynamic.families.ManualToolRecipeFamily;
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
    }

    private static void register(
            DynamicLookupRegistry registry, String familyId, Supplier<DynamicRecipeFamily> factory) {
        synchronized (registry) {
            if (registry.family(familyId) == null) registry.registerFamily(factory.get());
        }
    }
}

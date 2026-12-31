package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.api.addon.recipe.SelectorTags;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.MaterialForm;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * GregTech material forms and programmed circuits as item stacks.
 * An unknown prefix or material is {@link ItemStack#EMPTY}, never null.
 * A selector outside 0..24, or one that is not registered, throws {@link IllegalArgumentException},
 * the same exception {@link AddonRecipes#map(String)} throws for an unknown map.
 */
public final class AddonItems {
    private AddonItems() {}

    public static ItemStack stack(String prefix, String material, int count) {
        return AddonPlatform.get().stack(prefix, material, count);
    }

    public static ItemStack stack(String prefix, String material) {
        return stack(prefix, material, 1);
    }

    /**
     * Looks up the current catalog identity after form freeze, without reading a stack.
     * @param item registered item
     * @return the base form, or empty if unbound
     */
    public static Optional<MaterialForm> formOf(Item item) {
        return AddonPlatform.get().formOf(item);
    }

    /**
     * Reads stack-dependent roles. Damage, renaming and the explicit Empty material do not erase identity.
     * @param stack actual input
     * @return the intrinsic form, or empty for an empty, unbound or structurally invalid stack
     */
    public static Optional<MaterialForm> formOf(ItemStack stack) {
        return AddonPlatform.get().formOf(stack);
    }

    /**
     * Checks structural usability only; it does not prove sufficient material or safe substitution.
     * @param stack actual input
     * @return the usable identity; also excludes damaged stacks and explicit Empty placeholders
     */
    public static Optional<MaterialForm> usableFormOf(ItemStack stack) {
        return AddonPlatform.get().usableFormOf(stack);
    }

    /**
     * Checks the declaration's origin, not the item's namespace or capabilities.
     * @param item registered item
     * @return true only for GT's native form implementations
     */
    public static boolean isNative(Item item) {
        return AddonPlatform.get().isNative(item);
    }

    /**
     * Prefix projection and material units GregTech already stores for this stack.
     * Use {@link #formOf(ItemStack)} for identity rather than inferring it from this projection.
     * An unknown stack is empty. The stack count is not multiplied in.
     */
    public static GregTechMaterials.StackComposition composition(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return GregTechMaterials.StackComposition.EMPTY;
        return AddonPlatform.get().composition(stack);
    }

    /** Built-in and addon material products, with their canonical material and a detached stack. */
    public static void visitMaterialProducts(java.util.function.BiConsumer<MaterialKey, ItemStack> visitor) {
        java.util.Objects.requireNonNull(visitor);
        AddonPlatform.get().visitMaterialProducts(visitor);
    }

    /** Programmed circuit {@code n} ({@code integrated_circuit_n}), count 1. Outside 0..24 fails. */
    public static ItemStack selectorTag(int n) {
        SelectorTags.require(n);
        ItemStack stack = AddonPlatform.get().selectorTag(n);
        if (stack.isEmpty())
            throw new IllegalArgumentException("Selector tag " + n + " is not registered");
        return stack;
    }
}

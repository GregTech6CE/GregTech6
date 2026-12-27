package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import gregtech.compat.common.dynamic.TransferPolicy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

/**
 * Generic EMI crafting transfer handler for transferable non-BoM {@link UnifiedCraftingEmiRecipe}
 * specs ({@link TransferPolicy#FILL_ONLY_NO_BOM}, and {@link TransferPolicy#FULL_CRAFTING_AND_PATTERN}
 * specs whose {@code supportsRecipeTree()} is {@code false}).
 *
 * <p>EMI's built-in {@code CraftingRecipeHandler} skips recipes where
 * {@link EmiRecipe#supportsRecipeTree()} is {@code false}; this handler restores {@code +} fill on
 * vanilla crafting tables and 2x2 player inventory grids (when {@code canFit(2, 2)} holds) while
 * keeping {@link TransferPolicy#DISPLAY_ONLY} summaries non-transferable and BoM trees disabled.</p>
 */
final class DynamicFillTransferHandler<T extends AbstractContainerMenu> implements StandardRecipeHandler<T> {
    private final Class<T> menuClass;
    private final int craftingSlots;
    private final int gridSide;
    private final int inventoryStart;

    DynamicFillTransferHandler(Class<T> menuClass, int craftingSlots, int gridSide, int inventoryStart) {
        this.menuClass = menuClass;
        this.craftingSlots = craftingSlots;
        this.gridSide = gridSide;
        this.inventoryStart = inventoryStart;
    }

    static void register(EmiRegistry registry) {
        registry.addRecipeHandler(MenuType.CRAFTING, new DynamicFillTransferHandler<>(CraftingMenu.class, 9, 3, 10));
        registry.addRecipeHandler(null, new DynamicFillTransferHandler<>(InventoryMenu.class, 4, 2, 9));
    }

    static boolean supportsDynamicFill(EmiRecipe recipe) {
        return recipe instanceof UnifiedCraftingEmiRecipe unified
                && unified.spec().transferPolicy() != TransferPolicy.DISPLAY_ONLY
                && !unified.supportsRecipeTree();
    }

    private boolean accepts(AbstractContainerMenu handler) {
        return menuClass.isInstance(handler) && handler.slots.size() >= inventoryStart + 36;
    }

    @Override
    public List<Slot> getInputSources(T handler) {
        if (!accepts(handler)) return List.of();
        var slots = new ArrayList<Slot>(craftingSlots + 36);
        for (int i = 1; i <= craftingSlots; i++) slots.add(handler.getSlot(i));
        for (int i = inventoryStart; i < inventoryStart + 36; i++) slots.add(handler.getSlot(i));
        return slots;
    }

    @Override
    public List<Slot> getCraftingSlots(T handler) {
        if (!accepts(handler)) return List.of();
        var slots = new ArrayList<Slot>(craftingSlots);
        for (int i = 1; i <= craftingSlots; i++) slots.add(handler.getSlot(i));
        return slots;
    }

    @Override
    public List<Slot> getCraftingSlots(EmiRecipe recipe, T handler) {
        if (!accepts(handler)) return List.of();
        if (gridSide == 2
                && recipe instanceof UnifiedCraftingEmiRecipe unified
                && !unified.spec().shape().shapeless()) {
            // Shaped UnifiedCraftingEmiRecipe inputs are always 9-element row-major 3x3; pad the
            // 2x2 player grid to match EMI's InventoryRecipeHandler slot alignment.
            var slots = new ArrayList<Slot>(9);
            slots.add(handler.getSlot(1));
            slots.add(handler.getSlot(2));
            slots.add(null);
            slots.add(handler.getSlot(3));
            slots.add(handler.getSlot(4));
            slots.add(null);
            slots.add(null);
            slots.add(null);
            slots.add(null);
            return slots;
        }
        return getCraftingSlots(handler);
    }

    @Override
    public @Nullable Slot getOutputSlot(T handler) {
        return accepts(handler) ? handler.getSlot(0) : null;
    }

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        if (!supportsDynamicFill(recipe)) return false;
        return ((UnifiedCraftingEmiRecipe) recipe).canFit(gridSide, gridSide);
    }
}

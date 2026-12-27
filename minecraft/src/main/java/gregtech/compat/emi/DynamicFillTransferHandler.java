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
 * specs ({@link TransferPolicy#FULL_CRAFTING_AND_PATTERN} specs whose {@code supportsRecipeTree()}
 * is {@code false}).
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
                && EmiDynamicSupport.supportsDynamicFillSpec(unified.spec());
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
        boolean shapeless = !(recipe instanceof UnifiedCraftingEmiRecipe unified)
                || unified.spec().shape().shapeless();
        return EmiDynamicSupport.alignCraftingSlots(gridSide, shapeless, getCraftingSlots(handler));
    }

    @Override
    public @Nullable Slot getOutputSlot(T handler) {
        return accepts(handler) ? handler.getSlot(0) : null;
    }

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        return recipe instanceof UnifiedCraftingEmiRecipe unified
                && supportsDynamicFill(unified)
                && unified.canFit(gridSide, gridSide);
    }
}

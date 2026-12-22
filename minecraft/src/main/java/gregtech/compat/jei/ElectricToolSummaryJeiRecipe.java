package gregtech.compat.jei;

import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.recipe.CraftingGridView;
import gregtech.content.recipe.GTCustomCraftingRecipe;
import gregtech.content.tool.ElectricToolAssembly;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Client-only JEI crafting recipe shell representing an aggregated, material-cycling electric tool
 * assembly view (used when querying non-head inputs such as empty chassis, batteries, screwdrivers,
 * or motors so JEI shows one cycling recipe per tool rather than expanding all 168 materials).
 */
public final class ElectricToolSummaryJeiRecipe extends GTCustomCraftingRecipe {
    private final ElectricToolAssembly assembly;
    private final boolean modular;
    private final @Nullable ChemicalBatteryItem focusedBattery;

    public ElectricToolSummaryJeiRecipe(
            ResourceLocation id,
            ElectricToolAssembly assembly,
            boolean modular,
            @Nullable ChemicalBatteryItem focusedBattery) {
        super(id, CraftingBookCategory.EQUIPMENT);
        this.assembly = assembly;
        this.modular = modular;
        this.focusedBattery = focusedBattery;
    }

    public ElectricToolAssembly assembly() {
        return assembly;
    }

    public boolean modular() {
        return modular;
    }

    public @Nullable ChemicalBatteryItem focusedBattery() {
        return focusedBattery;
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return false;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return modular ? width * height >= assembly.headInputCount() + 2 : width >= 3 && height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return modular
                ? gregtech.content.recipe.ElectricToolModularRecipe.SERIALIZER
                : gregtech.content.recipe.ElectricToolDirectAssemblyRecipe.SERIALIZER;
    }
}

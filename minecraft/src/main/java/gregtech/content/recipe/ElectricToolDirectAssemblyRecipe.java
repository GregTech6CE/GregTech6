package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ElectricToolWear;
import gregtech.engine.tool.GTToolEnchantments;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic 3x3 unmirrored direct-assembly recipe for all electric tools.
 *
 * <p>Retains the classic single-step 3x3 crafting layout while using chassis-material screws
 * ({@code 'T'}), recording {@code gt.battery}, and preserving the input battery's current EU.</p>
 */
public final class ElectricToolDirectAssemblyRecipe extends GTCustomCraftingRecipe {
    public static final RecipeSerializer<ElectricToolDirectAssemblyRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(ElectricToolDirectAssemblyRecipe::new);

    public ElectricToolDirectAssemblyRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return match(grid) != null;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        var matched = match(grid);
        if (matched == null) return ItemStack.EMPTY;
        var result = matched.assembly
                .item()
                .assembled(matched.headMaterial, matched.battery, matched.battery.stored(matched.batteryStack));
        GTToolEnchantments.apply(result, access);
        return result;
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        var remaining = super.onGetRemainingItems(grid);
        var matched = match(grid);
        if (matched == null) return remaining;
        var rows = matched.assembly.rows();
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (!matched.assembly.isCraftingToolSymbol(symbol)) continue;
            var original = grid.getItem(i);
            if (original.getItem() instanceof ElectricToolItem electric) {
                var copy = original.copyWithCount(1);
                electric.consumeInteractionEnergy(copy, ElectricToolWear.craftEnergy(electric), null);
                if (ElectricToolWear.broken(electric, copy)) {
                    copy = electric.normalizedHeadless(copy);
                }
                remaining.set(i, copy);
                continue;
            }
            int cost = GTToolHelper.craftDamage(original);
            if (cost <= 0) continue;
            var copy = original.copyWithCount(1);
            long damage = (long) copy.getDamageValue() + cost;
            if (damage >= copy.getMaxDamage()) {
                remaining.set(i, ItemStack.EMPTY);
            } else {
                copy.setDamageValue((int) damage);
                remaining.set(i, copy);
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= 3 && height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    private record DirectMatch(
            ElectricToolAssembly assembly,
            GTMaterial headMaterial,
            ChemicalBatteryItem battery,
            ItemStack batteryStack) {}

    private static @Nullable DirectMatch match(CraftingGridView grid) {
        if (grid.width() != 3 || grid.height() != 3 || grid.occupiedCount() != 9) return null;
        for (var assembly : ElectricToolAssembly.values()) {
            var matched = matchAssembly(assembly, grid);
            if (matched != null) return matched;
        }
        return null;
    }

    private static @Nullable DirectMatch matchAssembly(ElectricToolAssembly assembly, CraftingGridView grid) {
        var rows = assembly.rows();
        GTMaterial headMaterial = null;
        ChemicalBatteryItem battery = null;
        ItemStack batteryStack = ItemStack.EMPTY;
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            var stack = grid.getItem(i);
            if (symbol == 'A' || symbol == 'S') {
                var candidate = assembly.matchHeadInput(stack);
                if (candidate == null || (headMaterial != null && headMaterial != candidate)) return null;
                headMaterial = candidate;
            } else if (symbol == 'V') {
                var candidate = assembly.matchBattery(stack);
                if (candidate == null) return null;
                battery = candidate;
                batteryStack = stack;
            } else if (!assembly.matchesFixedSlot(symbol, stack)) {
                return null;
            }
        }
        if (headMaterial == null || battery == null) return null;
        return new DirectMatch(assembly, headMaterial, battery, batteryStack);
    }
}

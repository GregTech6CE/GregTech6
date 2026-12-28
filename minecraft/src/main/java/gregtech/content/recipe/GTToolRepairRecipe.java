package gregtech.content.recipe;

import gregtech.GregTechConfig;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.content.item.GTToolItem;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Optional vanilla-style grid repair, preserving GT head/handle and intrinsic enchantments. */
public final class GTToolRepairRecipe extends GTCustomCraftingRecipe {
    public static final ResourceLocation RECIPE_ID = Mc.gregtechId("tools/repair");
    public static final RecipeSerializer<GTToolRepairRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(GTToolRepairRecipe::new);

    public GTToolRepairRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    /** True when two single tool stacks satisfy GT's tool-merging preconditions. */
    public static boolean canMergePair(ItemStack first, ItemStack second) {
        if (first.isEmpty() || second.isEmpty()) return false;
        if (first.getCount() != 1 || second.getCount() != 1) return false;
        if (!(first.getItem() instanceof GTToolItem) || !first.isDamageableItem()) return false;
        return first.getItem() == second.getItem()
                && first.getMaxDamage() == second.getMaxDamage()
                && GTToolHelper.getHead(first) == GTToolHelper.getHead(second)
                && GTToolHelper.getHandle(first) == GTToolHelper.getHandle(second);
    }

    /**
     * Computes the exact merged output for two matching GT tools using the vanilla +5% bonus,
     * applying intrinsic material enchantments (when {@code lookup} is provided) and preserving curses.
     */
    public static ItemStack mergePair(ItemStack first, ItemStack second, @Nullable HolderLookup.Provider lookup) {
        if (!canMergePair(first, second)) return ItemStack.EMPTY;
        var result = GTToolItem.create(
                GTToolHelper.getType(first), GTToolHelper.getHead(first), GTToolHelper.getHandle(first));
        int max = first.getMaxDamage();
        long remaining = (long) max - first.getDamageValue() + max - second.getDamageValue() + max * 5L / 100L;
        result.setDamageValue((int) Math.max(0L, max - remaining));
        // Vanilla grid repair removes acquired enchantments, but retains curses. Material bonuses stay.
        if (lookup != null) {
            gregtech.engine.tool.GTToolEnchantments.apply(result, lookup);
        }
        gregtech.bridge.stack.EnchantmentCompat.copyCurses(first, result);
        gregtech.bridge.stack.EnchantmentCompat.copyCurses(second, result);
        return result;
    }

    private static java.util.List<ItemStack> inputs(CraftingGridView grid) {
        int size = grid.size();
        if (!GregTechConfig.Rule.TOOL_MERGING.enabled()) return java.util.List.of();
        var tools = new java.util.ArrayList<ItemStack>(2);
        for (int i = 0; i < size; i++) {
            var stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (tools.size() == 2
                    || stack.getCount() != 1
                    || !(stack.getItem() instanceof GTToolItem)
                    || !stack.isDamageableItem()) return java.util.List.of();
            tools.add(stack);
        }
        if (tools.size() != 2 || !canMergePair(tools.get(0), tools.get(1))) return java.util.List.of();
        return tools;
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        return !inputs(grid).isEmpty();
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
        var tools = inputs(grid);
        if (tools.isEmpty()) return ItemStack.EMPTY;
        return mergePair(tools.get(0), tools.get(1), lookup);
    }

    @Override
    protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView grid) {
        return NonNullList.withSize(grid.size(), ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}

package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.content.book.GTBooks;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.MaterialEquivalence;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Dynamic crafting recipe turning {@code minecraft:book} plus any GT {@code rockGt} into {@code gt6ce:guide_book}. */
public final class GuideBookCraftingRecipe extends GTCustomCraftingRecipe {
    public static final ResourceLocation RECIPE_ID = Mc.gregtechId("guide_book");
    public static final RecipeSerializer<GuideBookCraftingRecipe> SERIALIZER =
            CraftingRecipeCompat.simpleCustomSerializer(GuideBookCraftingRecipe::new);

    public GuideBookCraftingRecipe(@Nullable ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    public static boolean isRock(ItemStack stack) {
        var form = MaterialEquivalence.form(stack);
        return form != null && form.prefix() == MaterialPrefix.rockGt;
    }

    /** Bound {@code rockGt} stacks sorted with {@code Stone} first for single-recipe EMI/JEI display. */
    public static List<ItemStack> displayRocks() {
        return GTItems.creativeEntries(MaterialPrefix.rockGt).stream()
                .sorted(Comparator.comparing(
                        entry -> !entry.material().getName().equals("Stone")))
                .filter(entry -> entry.item().isPresent())
                .map(entry -> new ItemStack(entry.item().get()))
                .filter(stack -> !stack.isEmpty())
                .toList();
    }

    @Override
    protected boolean onMatches(CraftingGridView grid, Level level) {
        if (grid.occupiedCount() != 2) return false;
        boolean hasBook = false;
        boolean hasRock = false;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (!hasBook && stack.is(Items.BOOK)) {
                hasBook = true;
            } else if (!hasRock && isRock(stack)) {
                hasRock = true;
            } else {
                return false;
            }
        }
        return hasBook && hasRock;
    }

    @Override
    protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
        return GTBooks.guideStack();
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

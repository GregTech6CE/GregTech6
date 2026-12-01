package gregtech.content.recipe;

import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
*///?} else {
import net.minecraft.world.inventory.CraftingContainer;
//?}

/**
 * Unified read-only view over the crafting grid ({@code CraftingInput} on 1.21.1,
 * {@code CraftingContainer} on 1.20.1), including uncropped form-conversion slot metadata.
 */
public final class CraftingGridView {
    /** Physical position of a shaped recipe in a crafting grid. */
    public record ShapedPlacement(int left, int top, boolean mirrored) {
        public int gridSlot(int x, int y, int recipeWidth, int gridWidth) {
            return left + (mirrored ? recipeWidth - 1 - x : x) + (top + y) * gridWidth;
        }

        public static @Nullable ShapedPlacement find(ShapedRecipe recipe, int width, int height, IntFunction<ItemStack> grid) {
            boolean mirrors = !(recipe instanceof ToolShapedRecipe tool) || tool.allowMirror();
            for (int left = 0; left <= width - recipe.getWidth(); left++) {
                for (int top = 0; top <= height - recipe.getHeight(); top++) {
                    if (mirrors && matchesAt(recipe, grid, width, height, left, top, true))
                        return new ShapedPlacement(left, top, true);
                    if (matchesAt(recipe, grid, width, height, left, top, false))
                        return new ShapedPlacement(left, top, false);
                }
            }
            return null;
        }

        private static boolean matchesAt(ShapedRecipe recipe, IntFunction<ItemStack> grid,
                int width, int height, int left, int top, boolean mirrored) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int dx = x - left, dy = y - top;
                    var ingredient = Ingredient.EMPTY;
                    if (dx >= 0 && dy >= 0 && dx < recipe.getWidth() && dy < recipe.getHeight()) {
                        int column = mirrored ? recipe.getWidth() - 1 - dx : dx;
                        ingredient = recipe.getIngredients().get(column + dy * recipe.getWidth());
                    }
                    if (!ingredient.test(grid.apply(x + y * width))) return false;
                }
            }
            return true;
        }
    }

//? if >=1.21.1 {
    /*private final CraftingInput grid;

    private CraftingGridView(CraftingInput grid) {
        this.grid = grid;
    }

    public static CraftingGridView of(CraftingInput grid) {
        return new CraftingGridView(grid);
    }

    CraftingInput raw() {
        return grid;
    }

    public int size() {
        return grid.size();
    }

    public int width() {
        return grid.width();
    }

    public int height() {
        return grid.height();
    }

    public ItemStack getItem(int slot) {
        return grid.getItem(slot);
    }

    public List<ItemStack> items() {
        return grid.items();
    }

    public int formGridSize() {
        return ((CraftingFormPosition) grid).gregtech$formGridSize();
    }

    public int formFirstSlot() {
        return ((CraftingFormPosition) grid).gregtech$formFirstSlot();
    }

    public int occupiedCount() {
        return grid.ingredientCount();
    }
*///?} else {
    private final CraftingContainer grid;

    private CraftingGridView(CraftingContainer grid) {
        this.grid = grid;
    }

    public static CraftingGridView of(CraftingContainer grid) {
        return new CraftingGridView(grid);
    }

    CraftingContainer raw() {
        return grid;
    }

    public int size() {
        return grid.getContainerSize();
    }

    public int width() {
        return grid.getWidth();
    }

    public int height() {
        return grid.getHeight();
    }

    public ItemStack getItem(int slot) {
        return grid.getItem(slot);
    }

    public List<ItemStack> items() {
        return grid.getItems();
    }

    public int formGridSize() {
        return grid.getContainerSize();
    }

    public int formFirstSlot() {
        for (int i = 0; i < grid.getContainerSize(); i++) {
            if (!grid.getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    public int occupiedCount() {
        int occupied = 0;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            if (!grid.getItem(i).isEmpty()) occupied++;
        }
        return occupied;
    }
//?}
}

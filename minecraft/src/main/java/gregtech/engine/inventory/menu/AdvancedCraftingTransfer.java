package gregtech.engine.inventory.menu;

import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.recipe.CraftingGridView.ShapedPlacement;
import gregtech.content.recipe.FiniteFluidCraftingIngredient;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.recipe.IngredientAllocation;
import gregtech.engine.stack.StackCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.RecipeMatcher;
*///?} else {
import net.minecraftforge.common.util.RecipeMatcher;
//?}

/** Plans recipe-viewer transfers from real stacks, including capability and component payloads. */
public final class AdvancedCraftingTransfer {
    private static final int SIZE = 9;
    private AdvancedCraftingTransfer() {}

    public static @Nullable Recipe find(Level level, ResourceLocation id) {
        return find(level, id, ItemStack.EMPTY);
    }

    /** Without recorded ghost cells ordinary recipes keep their viewer's native transfer handling. */
    public static @Nullable Recipe find(Level level, ResourceLocation id, ItemStack blueprint) {
        var entry = level.getRecipeManager().byKey(id).orElse(null);
//? if >=1.21.1 {
        /*var value = entry == null ? null : entry.value();
*///?} else {
        var value = entry;
//?}
        if (!(value instanceof CraftingRecipe recipe) || !recipe.canCraftInDimensions(3, 3)
                || !(recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe)
                || recipe.getIngredients().isEmpty() || recipe.getIngredients().size() > SIZE) return null;
        boolean finiteIngredients = usesFiniteIngredients(recipe);
        if (!finiteIngredients) {
            if (blueprint.isEmpty() || Arrays.stream(CraftingBlueprintData.readItem(level, blueprint))
                    .allMatch(ItemStack::isEmpty)) return null;
            // Preserve the viewer role for positioned conversions. The native recipe checks the final cell.
            if (recipe instanceof ToolShapelessRecipe tool) {
                var positioned = FormConversionDisplay.layout(tool);
                if (positioned.isPresent()) return new Recipe(recipe, positioned.get());
            } else if (recipe.getClass() != ShapedRecipe.class && recipe.getClass() != ShapelessRecipe.class
                    && recipe.getClass() != ToolShapedRecipe.class) {
                // Some tool-pattern subclasses expose only a display material in their ingredients.
                return null;
            }
        }
        var layout = new ArrayList<Ingredient>(java.util.Collections.nCopies(SIZE, Ingredient.EMPTY));
        if (recipe instanceof ShapedRecipe shaped && (shaped.getWidth() <= 0 || shaped.getWidth() > 3
                || shaped.getHeight() <= 0 || shaped.getHeight() > 3)) return null;
        for (int index = 0; index < recipe.getIngredients().size(); index++) {
            int slot = index;
            if (recipe instanceof ShapedRecipe shaped)
                slot = index % shaped.getWidth() + index / shaped.getWidth() * 3;
            layout.set(slot, recipe.getIngredients().get(index));
        }
        return new Recipe(recipe, List.copyOf(layout), !finiteIngredients && recipe instanceof ToolShapelessRecipe);
    }

    static boolean usesFiniteIngredients(CraftingRecipe recipe) {
        return recipe.getIngredients().stream().anyMatch(FiniteFluidCraftingIngredient::contains);
    }

    public record Recipe(CraftingRecipe recipe, List<Ingredient> ingredients, boolean requiresToolShapelessSupport) {
        public Recipe(CraftingRecipe recipe, List<Ingredient> ingredients) {
            this(recipe, ingredients, false);
        }

        public boolean requiresToolShapedSupport() {
            return recipe.getClass() == ToolShapedRecipe.class && !usesFiniteIngredients(recipe);
        }
    }

    /** Maps recipe-viewer slots to the physical cells of a pattern the recipe already matches. */
    private static int[] targetSlots(Recipe recipe, ItemStack[] pattern) {
        int[] targets = IntStream.range(0, SIZE).toArray();
        if (pattern.length == 0) return targets;
        if (recipe.recipe() instanceof ShapelessRecipe) {
            int[] matched = RecipeMatcher.findMatches(Arrays.asList(pattern), recipe.ingredients());
            if (matched != null) {
                for (int cell = 0; cell < SIZE; cell++) targets[matched[cell]] = cell;
            }
        } else if (recipe.recipe() instanceof ShapedRecipe shaped) {
            var placement = ShapedPlacement.find(shaped, 3, 3, cell -> pattern[cell]);
            if (placement != null) {
                for (int y = 0; y < shaped.getHeight(); y++) {
                    for (int x = 0; x < shaped.getWidth(); x++)
                        targets[3 * y + x] = placement.gridSlot(x, y, shaped.getWidth(), 3);
                }
            }
        }
        return targets;
    }

    public enum Destination { FILL, CURSOR, INVENTORY }

    public record Selection(List<Boolean> available, @Nullable Placement placement, boolean blueprintConflict) {}

    public record Placement(List<ItemStack> sourcesAfter) {}

    private static final class SourceGroup {
        final ItemStack sample;
        final List<Integer> slots = new ArrayList<>();
        int count;
        int gridLimit;

        SourceGroup(ItemStack sample) {
            this.sample = sample;
        }
    }

    public static Selection select(Recipe recipe, Level level, Player player, AdvancedCraftingMenu menu, int amount) {
        var sources = menu.transferInputSources();
        var stacks = sources.stream().map(Slot::getItem).toList();
        var groups = new ArrayList<SourceGroup>();
        for (int slot = 0; slot < sources.size(); slot++) {
            var stack = stacks.get(slot);
            if (stack.isEmpty() || !sources.get(slot).mayPickup(player)) continue;
            var group = groups.stream().filter(candidate -> StackCompat.sameItem(candidate.sample, stack))
                    .findFirst().orElse(null);
            if (group == null) {
                group = new SourceGroup(stack.copyWithCount(1));
                groups.add(group);
            }
            group.count += stack.getCount();
            group.slots.add(slot);
        }

        var blueprint = CraftingBlueprintData.readItem(level, menu.blueprint());
        var current = CraftingBlueprintData.worktablePattern(blueprint, stacks::get);
        boolean currentMatches = matches(recipe.recipe(), level, menu, current);
        int[] preferred = targetSlots(recipe, currentMatches ? current : matchesBlueprint(recipe, level, menu, blueprint));
        var planner = new TransferPlanner(recipe, level, menu, sources, stacks, groups, blueprint);
        int[] oneBatchSupply = groups.stream().mapToInt(group -> group.count).toArray();
        var oneBatch = IngredientAllocation.planMixedPartial(oneBatchSupply, planner.demand,
                accepts(planner.capacities, groups.size(), 1));
        var available = available(oneBatch, planner.demand);
        if (available.contains(false)) return new Selection(available, null, false);

        int existing = currentMatches
                ? IntStream.range(0, SIZE).filter(slot -> !current[slot].isEmpty())
                        .map(slot -> stacks.get(slot).getCount()).min().orElse(0) : 0;
        boolean lockedGrid = IntStream.range(0, SIZE)
                .anyMatch(cell -> !stacks.get(cell).isEmpty() && !sources.get(cell).mayPickup(player));
        // Material assignment gives an upper bound. Actual placement need not be monotone in
        // batch size: taking one more item can empty a slot needed for a displaced stack.
        int low = 2;
        int gridLimit = groups.stream().mapToInt(group -> group.gridLimit).max().orElse(0);
        int high = (int) Math.min(gridLimit, (long) amount + existing);
        int batches = 1;
        while (low <= high) {
            int candidate = (low + high) / 2;
            var plan = allocate(groups, planner.capacities, planner.demand, candidate);
            if (plan == null) high = candidate - 1;
            else {
                batches = candidate;
                low = candidate + 1;
            }
        }
        // Choose a matching grid before trying to return its displaced stacks.
        boolean foundMatchingGrid = false;
        for (int batch = batches; !lockedGrid && batch > existing; batch--) {
            var selected = planner.selectGrid(preferred, batch);
            if (selected == null) continue;
            foundMatchingGrid = true;
            var placement = placeInCopies(groups, sources, stacks, selected, batch);
            if (placement != null) return new Selection(available, placement, false);
        }
        if (existing > 0) return new Selection(available, new Placement(stacks.stream().map(ItemStack::copy).toList()), false);
        return new Selection(available, null, !lockedGrid && planner.ghostCells != 0 && !foundMatchingGrid);
    }

    private static ItemStack[] matchesBlueprint(Recipe recipe, Level level, AdvancedCraftingMenu menu, ItemStack[] blueprint) {
        return blueprint.length > 0 && matches(recipe.recipe(), level, menu, blueprint) ? blueprint : new ItemStack[0];
    }

    private static List<Boolean> available(int[][] allocated, long[] demand) {
        var result = new ArrayList<Boolean>(SIZE);
        for (int slot = 0; slot < SIZE; slot++) {
            boolean filled = demand[slot] == 0;
            for (int count : allocated[slot]) filled |= count > 0;
            result.add(filled);
        }
        return result;
    }

    private static int[][] allocate(List<SourceGroup> groups, int[][] capacities, long[] demand, int batches) {
        // A target needs one identity. Splitting each identity into whole batches allows flow to
        // complete all requirements without merging two distinct payloads in the same grid slot.
        int[] supply = groups.stream().mapToInt(group -> group.count / batches).toArray();
        return IngredientAllocation.planMixed(supply, demand, accepts(capacities, groups.size(), batches));
    }

    private static boolean[][] accepts(int[][] capacities, int groups, int batches) {
        boolean[][] accepts = new boolean[SIZE][groups];
        for (int slot = 0; slot < SIZE; slot++) {
            for (int group = 0; group < groups; group++) {
                accepts[slot][group] = capacities[slot][group] >= batches;
            }
        }
        return accepts;
    }

    private static final class TransferPlanner {
        private final Recipe recipe;
        private final Level level;
        private final AdvancedCraftingMenu menu;
        private final List<Slot> sources;
        private final List<ItemStack> stacks;
        private final List<SourceGroup> groups;
        private final ItemStack[] blueprint;
        private final int[] requirements;
        private final int[] originalGroups = new int[SIZE];
        private final boolean[][] ghostFits = new boolean[SIZE][SIZE];
        private final int[][] capacities;
        private final long[] demand = new long[SIZE];
        private int ghostCells;

        TransferPlanner(Recipe recipe, Level level, AdvancedCraftingMenu menu, List<Slot> sources,
                List<ItemStack> stacks, List<SourceGroup> groups, ItemStack[] blueprint) {
            this.recipe = recipe;
            this.level = level;
            this.menu = menu;
            this.sources = sources;
            this.stacks = stacks;
            this.groups = groups;
            this.blueprint = blueprint;
            requirements = IntStream.range(0, SIZE).filter(role -> !recipe.ingredients().get(role).isEmpty()).toArray();
            capacities = new int[SIZE][groups.size()];
            Arrays.fill(originalGroups, -1);
            for (int group = 0; group < groups.size(); group++) {
                var source = groups.get(group);
                for (int cell = 0; cell < SIZE; cell++) {
                    var target = sources.get(cell);
                    if (target.mayPlace(source.sample)) {
                        source.gridLimit = Math.max(source.gridLimit, target.getMaxStackSize(source.sample));
                    }
                }
                for (int slot : source.slots) {
                    if (slot < SIZE) originalGroups[slot] = group;
                }
            }
            for (int cell = 0; cell < blueprint.length; cell++) {
                if (!blueprint[cell].isEmpty()) ghostCells |= 1 << cell;
            }
            for (int role : requirements) {
                demand[role] = 1;
                var ingredient = recipe.ingredients().get(role);
                for (int cell = 0; cell < SIZE; cell++) {
                    ghostFits[role][cell] = (ghostCells & 1 << cell) == 0 || ingredient.test(blueprint[cell]);
                }
                for (int group = 0; group < groups.size(); group++) {
                    var stack = groups.get(group).sample;
                    if (!ingredient.test(stack)
                            || recipe.recipe() instanceof ToolShapedRecipe shaped && !shaped.allowsGridItem(stack)
                            || recipe.recipe() instanceof ToolShapelessRecipe shapeless && !shapeless.allowsGridItem(stack)) continue;
                    capacities[role][group] = groups.get(group).gridLimit;
                }
            }
        }

        private int @Nullable [] selectGrid(int[] preferred, int batches) {
            if (Integer.bitCount(ghostCells) > requirements.length) return null;
            var selected = selectForLayout(preferred, batches);
            if (selected != null) return selected;

            var cells = preferred.clone();
            if (recipe.recipe() instanceof ShapedRecipe shaped) {
                boolean allowMirror = !(shaped instanceof ToolShapedRecipe tool) || tool.allowMirror();
                for (int top = 0; top <= 3 - shaped.getHeight(); top++) {
                    for (int left = 0; left <= 3 - shaped.getWidth(); left++) {
                        for (int mirror = 0; mirror <= (allowMirror ? 1 : 0); mirror++) {
                            var offset = new ShapedPlacement(left, top, mirror == 1);
                            for (int role : requirements)
                                cells[role] = offset.gridSlot(role % 3, role / 3, shaped.getWidth(), 3);
                            if (sameLayout(cells, preferred)) continue;
                            selected = selectForLayout(cells, batches);
                            if (selected != null) return selected;
                        }
                    }
                }
                return null;
            }
            return shapelessLayout(cells, preferred, 0, 0, batches);
        }

        private boolean sameLayout(int[] cells, int[] preferred) {
            for (int role : requirements) if (cells[role] != preferred[role]) return false;
            return true;
        }

        private int @Nullable [] shapelessLayout(int[] cells, int[] preferred, int index, int used, int batches) {
            int unassignedGhosts = ghostCells & ~used;
            if (Integer.bitCount(unassignedGhosts) > requirements.length - index) return null;
            if (index == requirements.length)
                return sameLayout(cells, preferred) ? null : selectForLayout(cells, batches);

            int role = requirements[index];
            // Identical ingredients may use their cells in ascending order.
            int first = 0;
            for (int previous = index - 1; previous >= 0; previous--) {
                if (recipe.ingredients().get(requirements[previous]).equals(recipe.ingredients().get(role))) {
                    first = cells[requirements[previous]] + 1;
                    break;
                }
            }
            boolean triedEmptyCell = false;
            for (int cell = first; cell < SIZE; cell++) {
                int flag = 1 << cell;
                if ((used & flag) != 0 || !canUseCell(role, cell, batches)) continue;
                if ((ghostCells & flag) == 0 && stacks.get(cell).isEmpty()) {
                    // Unmarked empty worktable cells are interchangeable for shapeless recipes.
                    if (triedEmptyCell) continue;
                    triedEmptyCell = true;
                }
                cells[role] = cell;
                var selected = shapelessLayout(cells, preferred, index + 1, used | flag, batches);
                if (selected != null) return selected;
            }
            return null;
        }

        private boolean canUseCell(int role, int cell, int batches) {
            if (ghostFits[role][cell]) return true;
            int original = originalGroups[cell];
            return original >= 0 && capacities[role][original] >= batches;
        }

        private int @Nullable [] selectForLayout(int[] cells, int batches) {
            int used = 0;
            for (int role : requirements) {
                int cell = cells[role];
                if (!canUseCell(role, cell, batches)) return null;
                used |= 1 << cell;
            }
            if ((used & ghostCells) != ghostCells) return null;

            var choices = new boolean[SIZE][groups.size()];
            for (int role : requirements) {
                int cell = cells[role];
                var target = sources.get(cell);
                for (int group = 0; group < groups.size(); group++) {
                    var source = groups.get(group);
                    if (capacities[role][group] < batches || source.count < batches
                            || !ghostFits[role][cell] && group != originalGroups[cell]
                            || !target.mayPlace(source.sample) || target.getMaxStackSize(source.sample) < batches) continue;
                    choices[role][group] = true;
                }
            }
            int[] supply = groups.stream().mapToInt(group -> group.count / batches).toArray();
            var allocation = IngredientAllocation.planMixed(supply, demand, choices);
            if (allocation == null) return null;
            int[] selected = new int[SIZE];
            Arrays.fill(selected, -1);
            for (int role : requirements) {
                for (int group = 0; group < groups.size(); group++) {
                    if (allocation[role][group] > 0) selected[cells[role]] = group;
                }
            }
            if (recipe.recipe() instanceof ToolShapedRecipe shaped && !shaped.constructionColor().isEmpty()
                    && !selectConstructionColor(shaped, cells, choices, selected)) return null;
            var pattern = CraftingBlueprintData.worktablePattern(blueprint,
                    cell -> selected[cell] < 0 ? ItemStack.EMPTY : groups.get(selected[cell]).sample);
            return matches(recipe.recipe(), level, menu, pattern) ? selected : null;
        }

        private boolean selectConstructionColor(ToolShapedRecipe recipe, int[] cells, boolean[][] choices, int[] selected) {
            for (int group : selected) {
                if (group >= 0 && recipe.matchesConstructionColor(groups.get(group).sample)) return true;
            }
            // No correctly colored group was allocated. Any eligible one can supply a single cell.
            for (int group = 0; group < groups.size(); group++) {
                if (!recipe.matchesConstructionColor(groups.get(group).sample)) continue;
                for (int role : requirements) {
                    if (choices[role][group]) {
                        selected[cells[role]] = group;
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static @Nullable Placement placeInCopies(List<SourceGroup> groups, List<Slot> sources, List<ItemStack> stacks,
            int[] selected, int batches) {
        var grid = new ArrayList<ItemStack>(java.util.Collections.nCopies(SIZE, ItemStack.EMPTY));
        var remaining = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) remaining.add(stack.copy());

        int[] needed = new int[groups.size()];
        for (int cell = 0; cell < SIZE; cell++) {
            int group = selected[cell];
            if (group < 0) continue;
            var sample = groups.get(group).sample;
            var present = remaining.get(cell);
            int retained = StackCompat.sameItem(present, sample) ? Math.min(batches, present.getCount()) : 0;
            present.shrink(retained);
            needed[group] += batches - retained;
            grid.set(cell, sample.copyWithCount(batches));
        }
        for (int index = 0; index < groups.size(); index++) {
            for (int source : groups.get(index).slots) {
                if (needed[index] == 0) break;
                var stack = remaining.get(source);
                int taken = Math.min(needed[index], stack.getCount());
                stack.shrink(taken);
                needed[index] -= taken;
            }
        }
        for (int slot = 0; slot < SIZE; slot++) {
            var target = grid.get(slot);
            var leftover = remaining.get(slot);
            if (!leftover.isEmpty() && StackCompat.sameItem(target, leftover)) {
                int kept = Math.min(leftover.getCount(), sources.get(slot).getMaxStackSize(target) - target.getCount());
                target.grow(kept);
                leftover.shrink(kept);
            }
            int displaced = storeDisplacedGridItems(sources, remaining, leftover, leftover.getCount(), false);
            if (storeDisplacedGridItems(sources, remaining, leftover, displaced, true) > 0) return null;
            remaining.set(slot, target);
        }
        return new Placement(List.copyOf(remaining));
    }

    private static int storeDisplacedGridItems(
            List<Slot> sources, List<ItemStack> next, ItemStack stack, int remaining, boolean empty) {
        for (int slot = sources.size() - 1; slot >= SIZE && remaining > 0; slot--) {
            var target = sources.get(slot);
            var present = next.get(slot);
            if (present.isEmpty() != empty || !target.mayPlace(stack)
                    || !empty && !StackCompat.sameItem(present, stack)) continue;
            int moved = Math.min(remaining, target.getMaxStackSize(stack) - present.getCount());
            if (moved <= 0) continue;
            next.set(slot, stack.copyWithCount(present.getCount() + moved));
            remaining -= moved;
        }
        return remaining;
    }

    private static boolean matches(CraftingRecipe recipe, Level level, AdvancedCraftingMenu menu, ItemStack[] pattern) {
        var grid = grid(menu, pattern);
//? if >=1.21.1 {
        /*return recipe.matches(grid.asCraftInput(), level);
*///?} else {
        return recipe.matches(grid, level);
//?}
    }

    private static TransientCraftingContainer grid(AdvancedCraftingMenu menu, ItemStack[] pattern) {
        return new TransientCraftingContainer(menu, 3, 3, NonNullList.of(ItemStack.EMPTY, pattern));
    }
}

package gregtech.engine.inventory.menu;

import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.recipe.CraftingGridView.ShapedPlacement;
import gregtech.content.recipe.FiniteFluidCraftingIngredient;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.recipe.IngredientAllocation;
import gregtech.engine.stack.StackCompat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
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

    public record Placement(List<ItemStack> sourcesAfter) {
        public List<ItemStack> grid() {
            return sourcesAfter.subList(0, SIZE);
        }
    }

    private static final class SourceGroup {
        final ItemStack sample;
        final List<Integer> slots = new ArrayList<>();
        int count;
        int gridLimit;
        int storageLimit;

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
        for (int batch = batches; !lockedGrid && batch > existing; batch--) {
            var placement = planner.plan(preferred, batch);
            if (placement != null) return new Selection(available, placement, false);
        }
        if (existing > 0) return new Selection(available, new Placement(stacks.stream().map(ItemStack::copy).toList()), false);
        return new Selection(available, null, !lockedGrid && planner.ghostCells != 0 && !planner.hasCompatibleLayout);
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
        private final int[] originalGridCounts;
        private final int storageSlots;
        private int ghostCells;
        private int[][] storageByUses;
        private boolean canReturnDisplaced;
        private boolean hasCompatibleLayout;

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
            originalGridCounts = new int[groups.size()];
            int removableStorageSlots = (int) stacks.subList(SIZE, stacks.size()).stream().filter(ItemStack::isEmpty).count();
            Arrays.fill(originalGroups, -1);
            for (int group = 0; group < groups.size(); group++) {
                var source = groups.get(group);
                for (int slot = 0; slot < sources.size(); slot++) {
                    var target = sources.get(slot);
                    if (!target.mayPlace(source.sample)) continue;
                    int limit = target.getMaxStackSize(source.sample);
                    if (slot < SIZE) source.gridLimit = Math.max(source.gridLimit, limit);
                    else source.storageLimit = Math.max(source.storageLimit, limit);
                }
                for (int slot : source.slots) {
                    if (slot < SIZE) {
                        originalGroups[slot] = group;
                        originalGridCounts[group] += stacks.get(slot).getCount();
                    } else {
                        removableStorageSlots++;
                        // Existing over-limit stacks may remain where they are.
                        source.storageLimit = Math.max(source.storageLimit, stacks.get(slot).getCount());
                    }
                }
            }
            storageSlots = removableStorageSlots;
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

        private @Nullable Placement plan(int[] preferred, int batches) {
            if (Integer.bitCount(ghostCells) > requirements.length) return null;
            storageByUses = minimumStorageSlots(batches);
            int[] possibleUses = new int[groups.size()];
            for (int group = 0; group < groups.size(); group++) {
                for (int role : requirements) if (capacities[role][group] >= batches) possibleUses[group]++;
                possibleUses[group] = Math.min(possibleUses[group], groups.get(group).count / batches);
            }
            canReturnDisplaced = storageCanFit(requirements.length, possibleUses, possibleUses, new int[groups.size()]);
            if (!canReturnDisplaced && (ghostCells == 0 || hasCompatibleLayout)) return null;
            var placement = tryLayout(preferred, batches);
            if (placement != null || hasCompatibleLayout && !canReturnDisplaced) return placement;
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
                            placement = tryLayout(cells, batches);
                            if (placement != null || hasCompatibleLayout && !canReturnDisplaced) return placement;
                        }
                    }
                }
                return null;
            }
            return shapelessLayout(cells, preferred, 0, 0, batches);
        }

        /** Lower bound on storage slots needed after assigning a number of grid cells to each item. */
        private int[][] minimumStorageSlots(int batches) {
            int[][] required = new int[groups.size()][requirements.length + 1];
            for (int group = 0; group < groups.size(); group++) {
                var source = groups.get(group);
                // The most permissive real slot gives an optimistic bound for heterogeneous storage.
                int limit = Math.max(1, source.storageLimit);
                required[group][0] = originalGridCounts[group] == 0 ? source.slots.size()
                        : (source.count + limit - 1) / limit;
                for (int uses = 1; uses <= Math.min(requirements.length, source.count / batches); uses++) {
                    int onGrid = Math.max(uses * batches, Math.min(originalGridCounts[group], uses * source.gridLimit));
                    required[group][uses] = (source.count - onGrid + limit - 1) / limit;
                }
            }
            return required;
        }

        private boolean storageCanFit(int freeCells, int[] supply, int[] remainingChoices, int[] uses) {
            int unavailable = storageSlots + 1;
            int[] best = new int[freeCells + 1];
            int[] next = new int[freeCells + 1];
            Arrays.fill(best, unavailable);
            best[0] = 0;
            int fixedSlots = 0;
            for (int group = 0; group < groups.size(); group++) {
                int used = uses[group];
                int maxAdded = Math.min(freeCells, Math.min(supply[group], remainingChoices[group]));
                int[] requiredSlots = storageByUses[group];
                if (maxAdded == 0) {
                    fixedSlots += requiredSlots[used];
                    continue;
                }
                // Each saving consumes the number of recipe cells needed to achieve it.
                // This remains optimistic because different identities can count the same eligible cell.
                Arrays.fill(next, unavailable);
                for (int assigned = 0; assigned <= freeCells; assigned++) {
                    if (best[assigned] == unavailable) continue;
                    int limit = Math.min(maxAdded, freeCells - assigned);
                    for (int added = 0; added <= limit; added++) {
                        int occupied = best[assigned] + requiredSlots[used + added];
                        next[assigned + added] = Math.min(next[assigned + added], occupied);
                    }
                }
                int[] swap = best;
                best = next;
                next = swap;
            }
            return best[freeCells] + fixedSlots <= storageSlots;
        }

        private boolean sameLayout(int[] cells, int[] preferred) {
            for (int role : requirements) if (cells[role] != preferred[role]) return false;
            return true;
        }

        private @Nullable Placement shapelessLayout(int[] cells, int[] preferred, int index, int used, int batches) {
            int unassignedGhosts = ghostCells & ~used;
            if (Integer.bitCount(unassignedGhosts) > requirements.length - index) return null;
            if (index == requirements.length)
                return sameLayout(cells, preferred) ? null : tryLayout(cells, batches);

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
                var placement = shapelessLayout(cells, preferred, index + 1, used | flag, batches);
                if (placement != null || hasCompatibleLayout && !canReturnDisplaced) return placement;
            }
            return null;
        }

        private boolean canUseCell(int role, int cell, int batches) {
            if (ghostFits[role][cell]) return true;
            int original = originalGroups[cell];
            return original >= 0 && capacities[role][original] >= batches;
        }

        private @Nullable Placement tryLayout(int[] cells, int batches) {
            int used = 0;
            for (int role : requirements) {
                int cell = cells[role];
                if (!canUseCell(role, cell, batches)) return null;
                used |= 1 << cell;
            }
            if ((used & ghostCells) != ghostCells) return null;

            var choices = new boolean[SIZE][groups.size()];
            int[] choiceCounts = new int[SIZE];
            for (int role : requirements) {
                int cell = cells[role];
                var target = sources.get(cell);
                for (int group = 0; group < groups.size(); group++) {
                    var source = groups.get(group);
                    if (capacities[role][group] < batches || source.count < batches
                            || !ghostFits[role][cell] && group != originalGroups[cell]
                            || !target.mayPlace(source.sample) || target.getMaxStackSize(source.sample) < batches) continue;
                    choices[role][group] = true;
                    choiceCounts[role]++;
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
            var placement = place(selected, batches);
            if (placement != null || hasCompatibleLayout && !canReturnDisplaced) return placement;
            // One complete ingredient allocation can still fail to return displaced items.
            // Try the remaining eligible identities, starting with the most constrained ingredient.
            int[] order = Arrays.stream(requirements).boxed()
                    .sorted(Comparator.comparingInt(role -> choiceCounts[role])).mapToInt(Integer::intValue).toArray();
            int[][] remainingChoices = new int[order.length + 1][groups.size()];
            for (int i = order.length - 1; i >= 0; i--) {
                for (int group = 0; group < groups.size(); group++)
                    remainingChoices[i][group] = remainingChoices[i + 1][group] + (choices[order[i]][group] ? 1 : 0);
            }
            return chooseSources(cells, batches, choices, supply, order, 0, selected.clone(), selected,
                    remainingChoices, new int[groups.size()]);
        }

        private @Nullable Placement chooseSources(int[] cells, int batches, boolean[][] choices, int[] supply,
                int[] order, int at, int[] selected, int[] firstChoice, int[][] remainingChoices, int[] uses) {
            if (hasCompatibleLayout && !storageCanFit(order.length - at, supply, remainingChoices[at], uses)) return null;
            if (at == order.length) return Arrays.equals(selected, firstChoice) ? null : place(selected, batches);
            int role = order[at];
            for (int group = 0; group < groups.size(); group++) {
                if (!choices[role][group] || supply[group] == 0) continue;
                selected[cells[role]] = group;
                supply[group]--;
                uses[group]++;
                var placement = chooseSources(cells, batches, choices, supply, order, at + 1, selected, firstChoice,
                        remainingChoices, uses);
                uses[group]--;
                supply[group]++;
                if (placement != null) return placement;
            }
            return null;
        }

        private @Nullable Placement place(int[] selected, int batches) {
            var pattern = CraftingBlueprintData.worktablePattern(blueprint,
                    cell -> selected[cell] < 0 ? ItemStack.EMPTY : groups.get(selected[cell]).sample);
            if (!matches(recipe.recipe(), level, menu, pattern)) return null;
            hasCompatibleLayout = true;
            if (!canReturnDisplaced) return null;
            var retained = placement(groups, sources, stacks, selected, batches);
            return retained != null ? retained : packDisplaced(selected, batches);
        }

        private @Nullable Placement packDisplaced(int[] selected, int batches) {
            var remaining = new ArrayList<>(stacks.stream().map(ItemStack::copy).toList());
            int[] storageCounts = new int[groups.size()];
            for (int cell = 0; cell < SIZE; cell++) {
                if (selected[cell] >= 0) storageCounts[selected[cell]] += batches;
            }
            for (int group = 0; group < groups.size(); group++) {
                if (storageCounts[group] == 0 && originalGridCounts[group] == 0) continue;
                var source = groups.get(group);
                int extraGrid = Math.max(0, originalGridCounts[group] - storageCounts[group]);
                storageCounts[group] = source.count - storageCounts[group];
                for (int cell = 0; cell < SIZE; cell++) {
                    if (selected[cell] != group) continue;
                    int kept = Math.min(extraGrid, sources.get(cell).getMaxStackSize(source.sample) - batches);
                    remaining.set(cell, source.sample.copyWithCount(batches + kept));
                    extraGrid -= kept;
                    storageCounts[group] -= kept;
                }
                for (int slot : source.slots) {
                    if (slot >= SIZE) remaining.set(slot, ItemStack.EMPTY);
                }
            }
            for (int cell = 0; cell < SIZE; cell++) {
                if (selected[cell] < 0) remaining.set(cell, ItemStack.EMPTY);
            }
            return new StoragePacking(sources, stacks, remaining).pack(groups, storageCounts);
        }
    }

    private static final class StoragePacking {
        private final List<Slot> sources;
        private final List<ItemStack> before;
        private final List<ItemStack> after;
        private final List<Integer> table = new ArrayList<>();
        private final List<Integer> player = new ArrayList<>();

        private StoragePacking(List<Slot> sources, List<ItemStack> before, List<ItemStack> after) {
            this.sources = sources;
            this.before = before;
            this.after = after;
            for (int slot = sources.size() - 1; slot >= SIZE; slot--) {
                if (after.get(slot).isEmpty()) {
                    var area = sources.get(slot).index < AdvancedCraftingMenu.PLAYER_START ? table : player;
                    area.add(slot);
                }
            }
        }

        private @Nullable Placement pack(List<SourceGroup> groups, int[] counts) {
            var returns = new ArrayList<StorageReturn>();
            for (int group = 0; group < groups.size(); group++) {
                int count = counts[group];
                if (count == 0) continue;
                var source = groups.get(group);
                var tableSlots = capacity(source, table);
                var playerSlots = capacity(source, player);
                var options = new ArrayList<StorageOption>();
                for (int t = 0; t < tableSlots.total().length && t <= count; t++) {
                    for (int p = 0; p < playerSlots.total().length && p <= count - t; p++) {
                        int tableCapacity = tableSlots.total()[t];
                        int playerCapacity = playerSlots.total()[p];
                        if (tableCapacity + playerCapacity < count) continue;
                        // An extra slot that adds no retained stack and is not needed for capacity is dominated.
                        if ((t > tableSlots.originals().size() && tableSlots.total()[t - 1] + playerCapacity >= count)
                                || (p > playerSlots.originals().size() && tableCapacity + playerSlots.total()[p - 1] >= count)) {
                            continue;
                        }
                        int retained = Math.min(t, tableSlots.originals().size()) + Math.min(p, playerSlots.originals().size());
                        // Preserve the greatest number of occupied slots, then use the fewest slots overall.
                        options.add(new StorageOption(t, p, retained * (sources.size() + 1) - t - p));
                    }
                }
                if (options.isEmpty()) return null;
                returns.add(new StorageReturn(source.sample, count, tableSlots.originals(), playerSlots.originals(), options));
            }
            var plan = chooseSlots(returns);
            if (plan == null) return null;
            var assigned = new ArrayList<List<Integer>>();
            for (int i = 0; i < returns.size(); i++) {
                var items = returns.get(i);
                var option = plan.get(i);
                var slots = new ArrayList<Integer>();
                reserveOriginals(items.sample(), items.originalTable(), option.table(), slots);
                reserveOriginals(items.sample(), items.originalPlayer(), option.player(), slots);
                assigned.add(slots);
            }
            var freeTable = freeSlots(table);
            var freePlayer = freeSlots(player);
            for (int i = 0; i < returns.size(); i++) {
                var items = returns.get(i);
                var option = plan.get(i);
                var slots = assigned.get(i);
                for (int t = items.originalTable().size(); t < option.table(); t++) slots.add(freeTable.removeFirst());
                for (int p = items.originalPlayer().size(); p < option.player(); p++) slots.add(freePlayer.removeFirst());
                if (!writeStacks(items, slots)) return null;
            }
            return new Placement(List.copyOf(after));
        }

        private AreaCapacity capacity(SourceGroup source, List<Integer> area) {
            var originals = source.slots.stream().filter(area::contains)
                    .sorted(Comparator.comparingInt((Integer slot) -> before.get(slot).getCount()).reversed()).toList();
            // Table storage slots share one limit and player slots share another, for this item.
            // A pre-existing over-limit stack can contribute its extra capacity only in its own slot.
            int limit = area.isEmpty() ? 0 : limit(area.get(0), source.sample);
            int[] total = new int[(limit == 0 ? originals.size() : area.size()) + 1];
            for (int i = 0; i < total.length - 1; i++) {
                int original = i < originals.size() ? before.get(originals.get(i)).getCount() : 0;
                total[i + 1] = total[i] + Math.max(limit, original);
            }
            return new AreaCapacity(originals, total);
        }

        private @Nullable List<StorageOption> chooseSlots(List<StorageReturn> returns) {
            int tableSlots = table.size();
            int playerSlots = player.size();
            var choices = new StorageOption[returns.size()][tableSlots + 1][playerSlots + 1];
            // Each state scores the remaining identities given the two available slot counts.
            int[][] next = new int[tableSlots + 1][playerSlots + 1];
            for (int i = returns.size() - 1; i >= 0; i--) {
                int[][] current = new int[tableSlots + 1][playerSlots + 1];
                var options = returns.get(i).options();
                for (int t = 0; t <= tableSlots; t++) {
                    for (int p = 0; p <= playerSlots; p++) {
                        int best = Integer.MIN_VALUE;
                        for (var option : options) {
                            if (option.table() > t || option.player() > p) continue;
                            int rest = next[t - option.table()][p - option.player()];
                            if (rest == Integer.MIN_VALUE || option.score() + rest <= best) continue;
                            best = option.score() + rest;
                            choices[i][t][p] = option;
                        }
                        current[t][p] = best;
                    }
                }
                next = current;
            }
            if (next[tableSlots][playerSlots] == Integer.MIN_VALUE) return null;
            var plan = new ArrayList<StorageOption>();
            for (int i = 0; i < returns.size(); i++) {
                var option = choices[i][tableSlots][playerSlots];
                plan.add(option);
                tableSlots -= option.table();
                playerSlots -= option.player();
            }
            return plan;
        }

        private void reserveOriginals(ItemStack sample, List<Integer> originals, int count, List<Integer> assigned) {
            for (int i = 0; i < Math.min(count, originals.size()); i++) {
                int slot = originals.get(i);
                after.set(slot, sample.copy());
                assigned.add(slot);
            }
        }

        private ArrayDeque<Integer> freeSlots(List<Integer> area) {
            var slots = new ArrayDeque<Integer>();
            for (int slot : area) if (after.get(slot).isEmpty()) slots.addLast(slot);
            return slots;
        }

        private boolean writeStacks(StorageReturn items, List<Integer> slots) {
            var sample = items.sample();
            int left = items.count();
            for (int i = 0; i < slots.size(); i++) {
                int slot = slots.get(i);
                var original = before.get(slot);
                boolean sameStack = StackCompat.sameItem(original, sample);
                if (!sameStack && limit(slot, sample) <= 0) return false;
                int kept = sameStack ? original.getCount() : 1;
                kept = Math.min(kept, left - (slots.size() - i - 1));
                after.set(slot, sample.copyWithCount(kept));
                left -= kept;
            }
            for (int slot : slots) {
                if (left == 0) break;
                var stack = after.get(slot);
                int added = Math.min(left, Math.max(0, limit(slot, sample) - stack.getCount()));
                stack.grow(added);
                left -= added;
            }
            return left == 0;
        }

        private int limit(int slot, ItemStack sample) {
            var target = sources.get(slot);
            return target.mayPlace(sample) ? target.getMaxStackSize(sample) : 0;
        }

        private record AreaCapacity(List<Integer> originals, int[] total) {}
        private record StorageOption(int table, int player, int score) {}
        private record StorageReturn(ItemStack sample, int count, List<Integer> originalTable,
                List<Integer> originalPlayer, List<StorageOption> options) {}
    }

    private static @Nullable Placement placement(List<SourceGroup> groups, List<Slot> sources, List<ItemStack> stacks,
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

package gregtech.content.recipe;

import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.engine.energy.WireSpec;
import gregtech.platform.Mc;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for bare electric wire size merging and splitting.
 *
 * <p>Any two or more bare wires of the same family whose combined size does not exceed
 * {@value WireRecipePatterns#MAX_SIZE} merge into that size; any single bare wire larger than 1x
 * splits into its exact count of 1x bare wires. Insulated cables and 1x-only signal wires are
 * excluded.</p>
 */
public final class WireSizeRules {
    public static final ResourceLocation MERGE_RECIPE_ID = Mc.gregtechId("wires/merge");
    public static final ResourceLocation SPLIT_RECIPE_ID = Mc.gregtechId("wires/split");

    private static volatile Map<String, Map<Integer, Item>> cachedFamilies;

    private WireSizeRules() {}

    /** Active status of the built-in dynamic bare-wire merge and split recipes in a recipe table. */
    public record ActiveDynamicRecipes(boolean mergeActive, boolean splitActive) {
        public static final ActiveDynamicRecipes BOTH = new ActiveDynamicRecipes(true, true);

        public boolean anyActive() {
            return mergeActive || splitActive;
        }

        public static <T> ActiveDynamicRecipes detect(
                Iterable<T> entries,
                Function<T, ResourceLocation> idExtractor,
                Function<T, Recipe<?>> recipeExtractor) {
            boolean merge = false;
            boolean split = false;
            for (T entry : entries) {
                ResourceLocation id = idExtractor.apply(entry);
                Recipe<?> recipe = recipeExtractor.apply(entry);
                if (isActiveBareWireMerge(id, recipe)) merge = true;
                if (isActiveBareWireSplit(id, recipe)) split = true;
                if (merge && split) return BOTH;
            }
            return new ActiveDynamicRecipes(merge, split);
        }
    }

    /** True when the recipe entry is the active built-in dynamic bare-wire merge recipe. */
    public static boolean isActiveBareWireMerge(@Nullable ResourceLocation id, @Nullable Recipe<?> recipe) {
        return MERGE_RECIPE_ID.equals(id) && recipe instanceof WireMergeCraftingRecipe;
    }

    /** True when the recipe entry is the active built-in dynamic bare-wire split recipe. */
    public static boolean isActiveBareWireSplit(@Nullable ResourceLocation id, @Nullable Recipe<?> recipe) {
        return SPLIT_RECIPE_ID.equals(id) && recipe instanceof WireSplitCraftingRecipe;
    }

    /** Returns the bare electric wire spec for {@code stack}, or null for insulated/non-wire items. */
    public static @Nullable WireSpec bareWireSpec(ItemStack stack) {
        if (stack.isEmpty()) return null;
        return bareWireSpec(stack.getItem());
    }

    /** Returns the bare electric wire spec for {@code item}, or null for insulated/non-wire items. */
    public static @Nullable WireSpec bareWireSpec(Item item) {
        if (item instanceof BlockItem blockItem && blockItem.getBlock() instanceof ElectricWireBlock wire) {
            WireSpec spec = wire.spec();
            return spec.insulated() ? null : spec;
        }
        return null;
    }

    /** Looks up the registered bare electric wire item for {@code (familyId, size)}. */
    public static @Nullable Item wireItem(String familyId, int size) {
        if (familyId == null || size < WireRecipePatterns.MIN_SIZE || size > WireRecipePatterns.MAX_SIZE) return null;
        var sizes = bareWireFamilies().get(familyId);
        return sizes == null ? null : sizes.get(size);
    }

    /** All registered bare electric wire families keyed by {@link WireSpec#id()} and sorted by size. */
    public static Map<String, Map<Integer, Item>> bareWireFamilies() {
        var existing = cachedFamilies;
        if (existing != null) return existing;
        synchronized (WireSizeRules.class) {
            if (cachedFamilies != null) return cachedFamilies;
            var families = new LinkedHashMap<String, Map<Integer, Item>>();
            for (var item : BuiltInRegistries.ITEM) {
                WireSpec spec = bareWireSpec(item);
                if (spec == null) continue;
                families.computeIfAbsent(spec.id(), ignored -> new TreeMap<>()).put(spec.size(), item);
            }
            if (families.isEmpty()) return Map.of();
            var frozen = new LinkedHashMap<String, Map<Integer, Item>>(families.size());
            families.forEach((family, sizes) -> frozen.put(family, Collections.unmodifiableMap(sizes)));
            cachedFamilies = Collections.unmodifiableMap(frozen);
            return cachedFamilies;
        }
    }

    /** Matches a grid containing 2..9 bare wires of the same family whose sum is {@code <= 16}. */
    public static ItemStack matchMerge(CraftingGridView grid) {
        return matchMerge(grid.items());
    }

    /** Matches a list of grid slots for bare wire merging. */
    public static ItemStack matchMerge(List<ItemStack> slots) {
        String family = null;
        int occupied = 0;
        int totalSize = 0;
        for (var stack : slots) {
            if (stack.isEmpty()) continue;
            WireSpec spec = bareWireSpec(stack);
            if (spec == null) return ItemStack.EMPTY;
            if (family == null) {
                family = spec.id();
            } else if (!family.equals(spec.id())) {
                return ItemStack.EMPTY;
            }
            if (++occupied > WireRecipePatterns.MAX_GRID_SLOTS) return ItemStack.EMPTY;
            totalSize += spec.size();
            if (totalSize > WireRecipePatterns.MAX_SIZE) return ItemStack.EMPTY;
        }
        if (occupied < 2 || family == null) return ItemStack.EMPTY;
        Item output = wireItem(family, totalSize);
        return output == null ? ItemStack.EMPTY : new ItemStack(output, 1);
    }

    /** Matches a grid containing exactly one bare wire larger than 1x, splitting it into 1x wires. */
    public static ItemStack matchSplit(CraftingGridView grid) {
        return matchSplit(grid.items());
    }

    /** Matches a list of grid slots for bare wire splitting to 1x. */
    public static ItemStack matchSplit(List<ItemStack> slots) {
        WireSpec found = null;
        for (var stack : slots) {
            if (stack.isEmpty()) continue;
            if (found != null) return ItemStack.EMPTY;
            WireSpec spec = bareWireSpec(stack);
            if (spec == null || spec.size() <= WireRecipePatterns.MIN_SIZE || spec.size() > WireRecipePatterns.MAX_SIZE)
                return ItemStack.EMPTY;
            found = spec;
        }
        if (found == null) return ItemStack.EMPTY;
        Item oneX = wireItem(found.id(), WireRecipePatterns.MIN_SIZE);
        return oneX == null ? ItemStack.EMPTY : new ItemStack(oneX, found.size());
    }
}

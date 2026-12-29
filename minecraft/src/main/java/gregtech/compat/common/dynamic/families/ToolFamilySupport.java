package gregtech.compat.common.dynamic.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.CraftingToolIngredient;
import gregtech.content.recipe.CraftingTools;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;

/** Shared helpers for dynamic crafting {@code DynamicRecipeFamily} implementations. */
final class ToolFamilySupport {
    private ToolFamilySupport() {}

    /**
     * Returns the focused item stack when {@code query} targets a single concrete item (rejecting
     * empty queries, fluid queries, and multi-item tag/ingredient focuses), or {@code null}.
     */
    static @Nullable ItemStack singleItemFocus(@Nullable FocusQuery query) {
        if (query == null || !query.isItem()) return null;
        ItemStack focus = query.item();
        for (var candidate : query.candidateItems()) {
            if (!candidate.isEmpty() && candidate.getItem() != focus.getItem()) return null;
        }
        return focus;
    }

    /** Builds a synthetic viewer recipe id with EMI's leading-slash convention. */
    static ResourceLocation syntheticId(String path) {
        return Mc.gregtechId(path.startsWith("/") ? path : "/" + path);
    }

    /** Copies all non-empty stacks from {@code stacks}. */
    static List<ItemStack> copyNonEmpty(List<ItemStack> stacks) {
        var copies = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) {
            if (!stack.isEmpty()) copies.add(stack.copy());
        }
        return copies;
    }

    /** Converts explicit item candidates into an empty, exact, or multi-candidate {@link SlotSpec}. */
    static SlotSpec slotOf(List<ItemStack> options, boolean returnsRemainder) {
        var copies = copyNonEmpty(options);
        if (copies.isEmpty()) return SlotSpec.EMPTY;
        return copies.size() == 1
                ? new SlotSpec.Exact(copies.get(0), returnsRemainder)
                : new SlotSpec.Candidates(copies, returnsRemainder);
    }

    /**
     * Converts a vanilla or custom {@link Ingredient} into a viewer-neutral {@link SlotSpec},
     * preserving single-tag identity for pattern fuzzy matching, normalizing GT crafting-tool
     * previews, and filtering out empty/barrier placeholders.
     */
    static SlotSpec slotFromIngredient(@Nullable Ingredient ingredient, boolean forceRemainder) {
        if (ingredient == null || ingredient == Ingredient.EMPTY || ingredient.isEmpty()) {
            return SlotSpec.EMPTY;
        }
        boolean toolCustom = CraftingRecipeCompat.customIngredientOf(ingredient) instanceof CraftingToolIngredient;
        if (toolCustom) {
            var normalized = distinctValidStacks(ingredient.getItems(), true, true);
            return slotOf(normalized, true);
        }
        var plainKind = CraftingRecipeCompat.inspectPlainIngredient(ingredient, id -> false);
        if (plainKind instanceof CraftingRecipeCompat.PlainIngredientKind.SingleTag singleTag) {
            var previews = distinctValidStacks(ingredient.getItems(), false, false);
            return new SlotSpec.Tag(ItemTags.create(singleTag.tagId()), previews, forceRemainder);
        }
        var stacks = distinctValidStacks(ingredient.getItems(), true, false);
        boolean returnsRemainder = forceRemainder || containsGtTool(stacks);
        return slotOf(stacks, returnsRemainder);
    }

    /** Collects non-empty, non-barrier item stacks deduplicated by item (and monkey-wrench mode for tool slots). */
    static List<ItemStack> distinctValidStacks(ItemStack[] raw, boolean normalizeTools, boolean preserveToolModes) {
        if (raw == null || raw.length == 0) return List.of();
        var stacks = new ArrayList<ItemStack>(raw.length);
        var seenItems = new HashSet<Item>(raw.length);
        var seenMonkeyWrenches = new HashSet<Item>(4);
        for (ItemStack candidate : raw) {
            if (candidate == null || candidate.isEmpty() || candidate.is(Items.BARRIER)) continue;
            ItemStack normalized = normalizeTools ? CraftingTools.displayStackFor(candidate) : candidate.copy();
            if (normalized.isEmpty() || normalized.is(Items.BARRIER)) continue;
            Item item = normalized.getItem();
            if (preserveToolModes
                    && item instanceof ElectricToolItem electric
                    && electric.monkeyWrenchMode(normalized)) {
                if (seenMonkeyWrenches.add(item)) {
                    stacks.add(normalized);
                }
                continue;
            }
            if (seenItems.add(item)) {
                stacks.add(normalized);
            }
        }
        return stacks;
    }

    private static boolean containsGtTool(List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            if (stack.getItem() instanceof GTToolItem || stack.getItem() instanceof ElectricToolItem) {
                return true;
            }
        }
        return false;
    }

    /** Reads {@code recipe.getResultItem} using the caller's non-null {@link HolderLookup.Provider}. */
    static ItemStack resultItem(@Nullable Recipe<?> recipe, HolderLookup.Provider registries) {
        if (recipe == null) return ItemStack.EMPTY;
        ItemStack out = RecipeLookupCompat.resultItem(recipe, registries);
        return out == null ? ItemStack.EMPTY : out;
    }

    /** Allocates a 9-cell row-major shaped grid pre-filled with {@link SlotSpec#EMPTY}. */
    static ArrayList<SlotSpec> nineGrid() {
        return GridShape.emptyNineGrid(SlotSpec.EMPTY);
    }

    /**
     * Narrows non-cycled multi-candidate slots containing {@code focus} (e.g. dyes, handle sticks,
     * or tool catalysts) and updates matching exact tool slots so both JEI and EMI display the
     * queried item (including the focused tool's material) instead of cycling unrelated
     * alternatives or falling back to a default steel tool representative.
     */
    static CraftingDisplaySpec pinFocusedSlot(CraftingDisplaySpec spec, ItemStack focus) {
        if (focus == null || focus.isEmpty()) return spec;
        List<SlotSpec> inputs = spec.inputs();
        List<SlotSpec> pinned = null;
        for (int i = 0; i < inputs.size(); i++) {
            SlotSpec slot = inputs.get(i);
            if (slot instanceof SlotSpec.Candidates candidates
                    && candidates.stacks().size() > 1) {
                ItemStack match = null;
                for (ItemStack candidate : candidates.stacks()) {
                    if (matchesFocusedCandidate(candidate, focus)) {
                        match = candidate;
                        break;
                    }
                }
                if (match == null) continue;
                ItemStack pinnedStack = resolvePinnedStack(focus, match);
                if (pinned == null) pinned = new ArrayList<>(inputs);
                pinned.set(i, new SlotSpec.Exact(pinnedStack, candidates.returnsRemainder()));
            } else if (slot instanceof SlotSpec.Exact exact && matchesFocusedCandidate(exact.stack(), focus)) {
                ItemStack pinnedStack = resolvePinnedStack(focus, exact.stack());
                if (ItemStack.matches(exact.stack(), pinnedStack)) continue;
                if (pinned == null) pinned = new ArrayList<>(inputs);
                pinned.set(i, new SlotSpec.Exact(pinnedStack, exact.returnsRemainder()));
            }
        }
        if (pinned == null) return spec;
        return spec.withInputs(pinned);
    }

    /**
     * Stable cache key for the material/data component retained by {@link #pinFocusedSlot} when
     * {@code focus} is a GT manual or electric tool; {@code null} for plain non-tool items.
     */
    static @Nullable Object pinCacheKey(ItemStack focus) {
        if (focus == null || focus.isEmpty()) return null;
        if (focus.getItem() instanceof GTToolItem) {
            if (!GTToolHelper.isUsable(focus)) return null;
            ItemStack normalized = focus.copyWithCount(1);
            if (normalized.isDamaged()) normalized.setDamageValue(0);
            return StackData.dataKey(normalized);
        }
        if (focus.getItem() instanceof ElectricToolItem electric) {
            if (!electric.hasHead(focus)) return null;
            ItemStack normalized = focus.copyWithCount(1);
            if (normalized.isDamaged()) normalized.setDamageValue(0);
            return StackData.dataKey(normalized);
        }
        return null;
    }

    private static boolean matchesFocusedCandidate(ItemStack candidate, ItemStack focus) {
        if (!candidate.is(focus.getItem())) return false;
        if (focus.getItem() instanceof ElectricToolItem electric) {
            return electric.monkeyWrenchMode(candidate) == electric.monkeyWrenchMode(focus);
        }
        return true;
    }

    private static ItemStack resolvePinnedStack(ItemStack focus, ItemStack candidate) {
        if (focus.getItem() instanceof GTToolItem) {
            if (GTToolHelper.isUsable(focus)) {
                ItemStack copy = focus.copyWithCount(1);
                if (copy.isDamaged()) copy.setDamageValue(0);
                return copy;
            }
            return candidate.copyWithCount(1);
        }
        if (focus.getItem() instanceof ElectricToolItem electric) {
            if (electric.hasHead(focus)) {
                ItemStack copy = focus.copyWithCount(1);
                if (copy.isDamaged()) copy.setDamageValue(0);
                return copy;
            }
            return candidate.copyWithCount(1);
        }
        return candidate.copy();
    }
}

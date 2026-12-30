package gregtech.compat.emi;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.compat.common.dynamic.ViewerCycleClock;
import gregtech.compat.common.dynamic.ViewerSubtypeSpecs;
import gregtech.content.recipe.GuideBookCraftingRecipe;
import gregtech.engine.tool.ToolRepairGuard;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Pure-Minecraft helpers backing EMI crafting adaptation, transfer slot alignment, GuideBook
 * backing synthesis, and fault-isolated dynamic batch replacement.
 *
 * <p>Kept free of {@code dev.emi.*} imports so unit tests can exercise the exact production logic
 * without requiring the EMI runtime jar on {@code testRuntimeClasspath}.</p>
 */
public final class EmiDynamicSupport {
    private EmiDynamicSupport() {}

    static @Nullable RecipeLookupCompat.CraftingEntry resolveBackingFor(CraftingDisplaySpec spec) {
        if (spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY) {
            // Return an uncraftable marker recipe whose canCraftInDimensions(3, 3) == false so
            // external crafting/pattern handlers (including AE2's EmiEncodePatternHandler) reject
            // transfer rather than falling back to processing-pattern encoding.
            return new RecipeLookupCompat.CraftingEntry(
                    spec.id(), SyntheticRecipeFactory.createDisplayOnlyMarker(spec.id()));
        }
        CraftingRecipe backing = SyntheticRecipeFactory.create(spec);
        return backing == null ? null : new RecipeLookupCompat.CraftingEntry(spec.id(), backing);
    }

    static List<ItemStack> exposedOutputStacks(CraftingDisplaySpec spec, boolean staticSummary) {
        if (!spec.exposeInOutputIndex()) {
            return List.of();
        }
        if (!staticSummary) {
            return spec.output().isEmpty() ? List.of() : List.of(spec.output());
        }
        var raw = spec.effectiveIndexOutputs();
        var result = new ArrayList<ItemStack>(raw.size());
        for (ItemStack stack : raw) {
            if (!stack.isEmpty()) {
                result.add(stack);
            }
        }
        return result.isEmpty() ? List.of() : List.copyOf(result);
    }

    static boolean shouldAttachRecipeContext(CraftingDisplaySpec spec, boolean staticSummary) {
        return spec.effectiveSupportsRecipeTree()
                && !exposedOutputStacks(spec, staticSummary).isEmpty();
    }

    static boolean supportsDynamicFillSpec(CraftingDisplaySpec spec) {
        return spec.transferPolicy() != TransferPolicy.DISPLAY_ONLY && !spec.effectiveSupportsRecipeTree();
    }

    static <S> List<S> alignCraftingSlots(int gridSide, boolean shapeless, List<S> rawSlots) {
        if (gridSide == 2 && !shapeless && rawSlots.size() == 4) {
            // Shaped UnifiedCraftingEmiRecipe inputs are always 9-element row-major 3x3; pad the
            // 2x2 player grid to match EMI's InventoryRecipeHandler slot alignment.
            var slots = new ArrayList<S>(9);
            slots.add(rawSlots.get(0));
            slots.add(rawSlots.get(1));
            slots.add(null);
            slots.add(rawSlots.get(2));
            slots.add(rawSlots.get(3));
            slots.add(null);
            slots.add(null);
            slots.add(null);
            slots.add(null);
            return slots;
        }
        return rawSlots;
    }

    static RecipeLookupCompat.CraftingEntry guideBookBacking(List<ItemStack> rocks, ItemStack output) {
        NonNullList<Ingredient> backingIngredients = NonNullList.create();
        backingIngredients.add(Ingredient.of(Items.BOOK));
        backingIngredients.add(Ingredient.of(rocks.toArray(ItemStack[]::new)));
        return new RecipeLookupCompat.CraftingEntry(
                GuideBookCraftingRecipe.RECIPE_ID,
                RecipeLookupCompat.shapeless(
                        GuideBookCraftingRecipe.RECIPE_ID,
                        "gt.guide_book",
                        CraftingBookCategory.MISC,
                        output,
                        backingIngredients));
    }

    static <R> List<R> applyCraftingBatch(
            List<R> current,
            DynamicLookupRegistry.CraftingLookupBatch batch,
            Predicate<R> isStaticSummary,
            Function<R, @Nullable String> familyIdOf,
            Function<R, @Nullable ResourceLocation> idOf,
            Function<CraftingDisplaySpec, @Nullable R> recipeFactory,
            BiConsumer<CraftingDisplaySpec, Throwable> onFailure) {
        var survivingStaticIds = new HashSet<ResourceLocation>();
        for (R recipe : current) {
            if (isStaticSummary.test(recipe)) {
                ResourceLocation id = idOf.apply(recipe);
                if (id != null) {
                    survivingStaticIds.add(id);
                }
            }
        }

        var liveRecipes = new ArrayList<R>(batch.specs().size());
        var replacedWholeFamilies = new HashSet<String>();
        var replacedTemplateIds = new HashSet<ResourceLocation>();
        for (CraftingDisplaySpec spec : batch.specs()) {
            ResourceLocation requiredTemplate = spec.requiredStaticSummaryId();
            if (requiredTemplate != null && !survivingStaticIds.contains(requiredTemplate)) {
                continue;
            }
            try {
                R built = recipeFactory.apply(spec);
                if (built != null) {
                    liveRecipes.add(built);
                    if (batch.replacedFamilyIds().contains(spec.familyId())) {
                        if (requiredTemplate != null) {
                            replacedTemplateIds.add(requiredTemplate);
                        } else {
                            replacedWholeFamilies.add(spec.familyId());
                        }
                    }
                }
            } catch (RuntimeException | LinkageError failure) {
                onFailure.accept(spec, failure);
            }
        }
        if (liveRecipes.isEmpty()) {
            return current;
        }

        var merged = new ArrayList<R>(current.size() + liveRecipes.size());
        var existingIds = new HashSet<ResourceLocation>(current.size());
        int insertIndex = -1;
        boolean removedAny = false;
        for (R recipe : current) {
            ResourceLocation id = idOf.apply(recipe);
            boolean replaceSummary = isStaticSummary.test(recipe)
                    && (replacedWholeFamilies.contains(familyIdOf.apply(recipe))
                            || (id != null && replacedTemplateIds.contains(id)));
            if (replaceSummary) {
                if (insertIndex < 0) {
                    insertIndex = merged.size();
                }
                removedAny = true;
                continue;
            }
            merged.add(recipe);
            if (id != null) {
                existingIds.add(id);
            }
        }

        var toInsert = new ArrayList<R>(liveRecipes.size());
        for (R live : liveRecipes) {
            ResourceLocation id = idOf.apply(live);
            if (id == null || existingIds.add(id)) {
                toInsert.add(live);
            }
        }

        if (!removedAny && toInsert.isEmpty()) {
            return current;
        }
        if (!toInsert.isEmpty()) {
            if (insertIndex >= 0) {
                merged.addAll(insertIndex, toInsert);
            } else {
                merged.addAll(toInsert);
            }
        }
        return merged;
    }

    /** Matches two finite fluid-vessel stacks by item identity and semantic subtype key. */
    static boolean matchesVesselStack(ItemStack candidate, ItemStack focused) {
        if (candidate.isEmpty() || focused.isEmpty() || candidate.getItem() != focused.getItem()) {
            return false;
        }
        var extractor = ViewerSubtypeSpecs.extractorFor(candidate.getItem());
        if (extractor != null) {
            return Objects.equals(extractor.extract(candidate), extractor.extract(focused));
        }
        return Objects.equals(StackData.read(candidate), StackData.read(focused));
    }

    /**
     * Appends {@code extra} recipes to {@code base} without duplicating existing object references
     * or non-null recipe IDs.
     */
    static <R> List<R> mergeUniqueRecipes(List<R> base, List<R> extra, Function<R, @Nullable ResourceLocation> idOf) {
        if (extra.isEmpty()) {
            return base;
        }
        var seenRefs = Collections.newSetFromMap(new IdentityHashMap<R, Boolean>());
        var seenIds = new HashSet<ResourceLocation>(base.size() + extra.size());
        for (R recipe : base) {
            seenRefs.add(recipe);
            ResourceLocation id = idOf.apply(recipe);
            if (id != null) {
                seenIds.add(id);
            }
        }
        List<R> merged = null;
        for (R recipe : extra) {
            if (!seenRefs.add(recipe)) {
                continue;
            }
            ResourceLocation id = idOf.apply(recipe);
            if (id != null && !seenIds.add(id)) {
                continue;
            }
            if (merged == null) {
                merged = new ArrayList<>(base.size() + extra.size());
                merged.addAll(base);
            }
            merged.add(recipe);
        }
        return merged == null ? base : merged;
    }

    /**
     * Pure predicate deciding whether a synthesized EMI recipe in the {@code emi} namespace is a
     * vanilla crafting-grid repair, anvil repair, or grindstone recipe blocked by
     * {@link ToolRepairGuard}.
     */
    public static boolean isBlockedVanillaToolRecipe(
            @Nullable ResourceLocation id,
            boolean patternRepair,
            boolean anvilRepair,
            boolean grinding,
            List<ItemStack> outputs) {
        if (id == null || !"emi".equals(id.getNamespace())) {
            return false;
        }
        if (!patternRepair && !anvilRepair && !grinding) {
            return false;
        }
        for (ItemStack output : outputs) {
            if (output == null || output.isEmpty()) {
                continue;
            }
            if (ToolRepairGuard.isGtTool(output) || (grinding && ToolRepairGuard.blocksDisenchant(output))) {
                return true;
            }
        }
        return false;
    }

    /** Integer rectangle matching EMI's scaled slot hitbox bounds. */
    record FittedBounds(int x, int y, int width, int height) {}

    /** Scales a slot's unscaled bounds by {@code scale} and horizontal {@code offsetX}. */
    static FittedBounds scaleBounds(int rawX, int rawY, int rawWidth, int rawHeight, float scale, float offsetX) {
        if (scale <= 0f) {
            return new FittedBounds(rawX, rawY, rawWidth, rawHeight);
        }
        int left = (int) Math.floor(offsetX + rawX * scale);
        int top = (int) Math.floor(rawY * scale);
        int right = (int) Math.ceil(offsetX + (rawX + rawWidth) * scale);
        int bottom = (int) Math.ceil((rawY + rawHeight) * scale);
        return new FittedBounds(left, top, right - left, bottom - top);
    }

    /** Maps a screen-space X coordinate into the scaled slot's local coordinate space. */
    static int unscaleMouseX(int mouseX, float scale, float offsetX) {
        return scale <= 0f ? mouseX : (int) Math.floor((mouseX - offsetX) / scale);
    }

    /** Maps a screen-space Y coordinate into the scaled slot's local coordinate space. */
    static int unscaleMouseY(int mouseY, float scale) {
        return scale <= 0f ? mouseY : (int) Math.floor(mouseY / scale);
    }

    /** Value key distinguishing stacks by exact item/key, full data payload, and display count. */
    record VisualStackKey(Object key, @Nullable Object data, long amount) {}

    /** Builds a data-exact visual identity key that ignores coarse EMI default comparisons. */
    static VisualStackKey itemVisualKey(ItemStack stack, long amount) {
        return new VisualStackKey(stack.getItem(), StackData.dataKey(stack), amount);
    }

    /** A native EMI tag may include items that crafting rejected, or enumerate the same items in another order. */
    static <T> boolean sameTagCandidates(
            List<ItemStack> candidates, List<T> nativeStacks, Function<T, ItemStack> asItemStack) {
        if (candidates.size() != nativeStacks.size()) return false;
        if (candidates.size() == 1) return ItemStack.matches(candidates.get(0), asItemStack.apply(nativeStacks.get(0)));
        var remaining = new HashSet<VisualStackKey>();
        for (var stack : candidates) remaining.add(itemVisualKey(stack, stack.getCount()));
        for (var nativeStack : nativeStacks) {
            var stack = asItemStack.apply(nativeStack);
            if (!remaining.remove(itemVisualKey(stack, stack.getCount()))) return false;
        }
        return remaining.isEmpty();
    }

    /** Returns ordered distinct non-empty elements from {@code items} keyed by {@code keyExtractor}. */
    static <T> List<T> distinctNonEmpty(List<T> items, Predicate<T> isEmpty, Function<T, Object> keyExtractor) {
        if (items.isEmpty()) {
            return List.of();
        }
        var unique = new LinkedHashMap<Object, T>(items.size());
        for (T item : items) {
            if (item != null && !isEmpty.test(item)) {
                unique.putIfAbsent(keyExtractor.apply(item), item);
            }
        }
        return unique.isEmpty() ? List.of() : List.copyOf(unique.values());
    }

    /** Multi-option corner cycling badge is shown only when at least two distinct entries cycle. */
    static boolean shouldShowCyclingBadge(int distinctCount) {
        return distinctCount > 1;
    }

    /** Accepts-list tooltip header and icon grid are shown only on eligible multi-option slots. */
    static boolean shouldShowAcceptsTooltip(boolean allowAccepts, int distinctCount) {
        return allowAccepts && distinctCount > 1;
    }

    /** Groups {@code items} into insertion-ordered buckets keyed by {@code keyExtractor}. */
    static <T> List<List<T>> groupByKey(List<T> items, Function<T, Object> keyExtractor) {
        var groups = new LinkedHashMap<Object, List<T>>();
        for (T item : items) {
            groups.computeIfAbsent(keyExtractor.apply(item), ignored -> new ArrayList<>())
                    .add(item);
        }
        var immutable = new ArrayList<List<T>>(groups.size());
        for (var group : groups.values()) {
            immutable.add(List.copyOf(group));
        }
        return List.copyOf(immutable);
    }

    /** Selects the active element for {@code step} using 2D round-robin across {@code groups}. */
    static <T> T pickGrouped(List<List<T>> groups, long step) {
        var group = groups.get(ViewerCycleClock.groupIndex(step, groups.size()));
        return group.get(ViewerCycleClock.groupedMemberIndex(step, groups.size(), group.size()));
    }

    /** Selects one representative element per group for the current round at {@code step}. */
    static <T> List<T> currentGroupRound(List<List<T>> groups, long step) {
        long round = ViewerCycleClock.groupRound(step, groups.size());
        var row = new ArrayList<T>(groups.size());
        for (var group : groups) {
            row.add(group.get(ViewerCycleClock.indexFor(round, group.size())));
        }
        return List.copyOf(row);
    }
}

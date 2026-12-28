package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.RemainderSpec;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified dynamic crafting family for material form conversions ({@link FormConversionRules}) and
 * any legacy slot-positioned {@link ToolShapelessRecipe} datapack overrides.
 *
 * <p>Because material form conversions have genuine automatic recipe-tree (BoM) value (e.g.
 * nuggets &harr; ingots &harr; blocks, dust piles, ore &rarr; raw ore), {@link #staticEmiSpecs}
 * preloads all exact deterministic entries with {@code allowBomTree = true} and declares
 * {@link #staticSpecsAreComplete()} so EMI preserves static BoM identity and resource-pack ID
 * filtering, while JEI queries {@link #lookup} lazily per focus.</p>
 */
public final class FormConversionRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "form_conversion";

    private record LegacyPositioned(
            ResourceLocation id, ToolShapelessRecipe recipe, List<Ingredient> layout, ItemStack output) {}

    private record LegacyIndex(
            WeakReference<RecipeManager> owner,
            WeakReference<HolderLookup.Provider> registries,
            long generation,
            List<LegacyPositioned> entries) {}

    private final AtomicLong cacheGeneration = new AtomicLong();
    private volatile @Nullable LegacyIndex legacyIndex;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean staticSpecsAreComplete() {
        return true;
    }

    @Override
    public long stateVersion() {
        return FormConversionRules.filterRevision();
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        legacyIndex = null;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        if (manager == null) {
            return false;
        }
        if (FormConversionRules.RECIPE_ID.equals(id)) {
            return FormConversionRules.isActive(manager);
        }
        return RecipeLookupCompat.byKey(manager, id) instanceof ToolShapelessRecipe conversion
                && FormConversionDisplay.hasLayout(conversion);
    }

    @Override
    public boolean hidesNativeRecipeInJei(ResourceLocation id, @Nullable RecipeManager manager) {
        // JEI renders positioned ToolShapelessRecipe entries (such as minecraft:white_dye) natively
        // through ToolCraftingDisplay; hiding and re-emitting under the same RecipeHolder ID would
        // drop both entries after JEI's distinct + hidden-set filtering on 1.21.1.
        return manager != null && FormConversionRules.RECIPE_ID.equals(id) && FormConversionRules.isActive(manager);
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        return staticEmiSpecs(manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager, HolderLookup.Provider registries) {
        if (manager == null) {
            return List.of();
        }
        var specs = new ArrayList<CraftingDisplaySpec>();
        var seenIds = new LinkedHashSet<ResourceLocation>();

        for (LegacyPositioned legacy : legacyPositionedEntries(manager, registries)) {
            CraftingDisplaySpec spec = fromLegacyPositioned(legacy);
            if (spec != null && seenIds.add(spec.id())) {
                specs.add(spec);
            }
        }

        if (FormConversionRules.isActive(manager)) {
            Map<ItemMaterialForm, List<Item>> aliases = ItemMaterialForms.aliases();
            Map<ItemMaterialForm, SlotSpec> slotCache = new HashMap<>();
            for (FormConversionRules.Entry entry : FormConversionRules.allEntries()) {
                CraftingDisplaySpec spec = fromRuleEntry(entry, aliases, slotCache);
                if (spec != null && seenIds.add(spec.id())) {
                    specs.add(spec);
                }
            }
        }

        return specs.isEmpty() ? List.of() : List.copyOf(specs);
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        return lookup(query, manager, DynamicLookupRegistry.nonNullRegistries(null));
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager, HolderLookup.Provider registries) {
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null || manager == null || !FormConversionRules.isActive(manager)) {
            return LookupResult.EMPTY;
        }

        List<FormConversionRules.Entry> entries = query.isOutput()
                ? FormConversionRules.entriesForOutput(focus)
                : FormConversionRules.entriesForInput(focus);
        if (entries.isEmpty()) {
            return LookupResult.EMPTY;
        }

        var specs = new ArrayList<CraftingDisplaySpec>(entries.size());
        var seenIds = new LinkedHashSet<ResourceLocation>(entries.size());
        Map<ItemMaterialForm, List<Item>> aliases = ItemMaterialForms.aliases();
        Map<ItemMaterialForm, SlotSpec> slotCache = new HashMap<>();
        for (FormConversionRules.Entry entry : entries) {
            CraftingDisplaySpec spec = fromRuleEntry(entry, aliases, slotCache);
            if (spec != null && seenIds.add(spec.id())) {
                specs.add(spec);
            }
        }

        return LookupResult.exact(specs);
    }

    private static @Nullable CraftingDisplaySpec fromRuleEntry(
            FormConversionRules.Entry entry,
            Map<ItemMaterialForm, List<Item>> aliases,
            Map<ItemMaterialForm, SlotSpec> slotCache) {
        ItemStack output = entry.output();
        if (output.isEmpty()) {
            return null;
        }
        SlotSpec inputSlot = slotCache.computeIfAbsent(entry.inputForm(), ignored -> {
            Ingredient ingredient = FormConversionRules.inputIngredient(entry, aliases);
            return ToolFamilySupport.slotFromIngredient(ingredient, false);
        });
        if (inputSlot.isEmpty()) {
            return null;
        }

        // EMI reserves leading '/' for synthetic recipes outside vanilla RecipeManager.
        ResourceLocation id = ToolFamilySupport.syntheticId(entry.id().getPath());
        if (entry.selector().variants() > 1
                && entry.selector().offset() < 9
                && entry.conversion().inputCount() == 1) {
            var grid = ToolFamilySupport.nineGrid();
            grid.set(entry.selector().offset(), inputSlot);
            return new CraftingDisplaySpec(
                    id,
                    FAMILY_ID,
                    GridShape.shapedFullGrid(),
                    grid,
                    output.copy(),
                    List.of(),
                    TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                    true,
                    true,
                    null,
                    null);
        }

        int count = entry.conversion().inputCount();
        if (count < 1 || count > 9) {
            return null;
        }
        return new CraftingDisplaySpec(
                id,
                FAMILY_ID,
                GridShape.shapeless(count),
                Collections.nCopies(count, inputSlot),
                output.copy(),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                true,
                true,
                null,
                null);
    }

    private static @Nullable CraftingDisplaySpec fromLegacyPositioned(LegacyPositioned legacy) {
        if (legacy.output().isEmpty() || legacy.layout().size() != 9) {
            return null;
        }
        var grid = ToolFamilySupport.nineGrid();
        boolean anyNonEmpty = false;
        for (int i = 0; i < 9; i++) {
            SlotSpec slot = ToolFamilySupport.slotFromIngredient(legacy.layout().get(i), false);
            grid.set(i, slot);
            if (!slot.isEmpty()) anyNonEmpty = true;
        }
        if (!anyNonEmpty) {
            return null;
        }
        return new CraftingDisplaySpec(
                legacy.id(),
                FAMILY_ID,
                GridShape.shapedFullGrid(),
                grid,
                legacy.output().copy(),
                List.of(),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                true,
                true,
                null,
                RemainderSpec.ofBacking(legacy.recipe()));
    }

    private List<LegacyPositioned> legacyPositionedEntries(RecipeManager manager, HolderLookup.Provider registries) {
        HolderLookup.Provider activeRegistries = DynamicLookupRegistry.nonNullRegistries(registries);
        long generation = cacheGeneration.get();
        LegacyIndex cached = legacyIndex;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.registries().get() == activeRegistries) {
            return cached.entries();
        }
        var collected = new ArrayList<LegacyPositioned>();
        for (var entry : RecipeLookupCompat.craftingEntries(manager)) {
            if (!(entry.recipe() instanceof ToolShapelessRecipe conversion)) continue;
            var layout = FormConversionDisplay.layout(conversion);
            if (layout.isEmpty()) continue;
            ItemStack output = ToolFamilySupport.resultItem(conversion, activeRegistries);
            if (output.isEmpty()) continue;
            collected.add(new LegacyPositioned(entry.id(), conversion, layout.get(), output.copy()));
        }
        List<LegacyPositioned> frozen = collected.isEmpty() ? List.of() : List.copyOf(collected);
        if (cacheGeneration.get() == generation) {
            legacyIndex = new LegacyIndex(
                    new WeakReference<>(manager), new WeakReference<>(activeRegistries), generation, frozen);
        }
        return frozen;
    }
}

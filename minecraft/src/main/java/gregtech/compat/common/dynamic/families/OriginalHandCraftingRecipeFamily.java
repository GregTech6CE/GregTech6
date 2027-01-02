package gregtech.compat.common.dynamic.families;

import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.families.TemplateCraftingViewerSupport.EntryAdapter;
import gregtech.compat.common.dynamic.families.TemplateCraftingViewerSupport.TemplateIndex;
import gregtech.content.recipe.CraftingTemplateSlots.SlotMatcher;
import gregtech.content.recipe.OriginalHandCraftingRecipe;
import gregtech.content.recipe.OriginalHandCraftingRules;
import gregtech.content.recipe.OriginalHandCraftingRules.Entry;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified dynamic crafting family for {@link OriginalHandCraftingRules}
 * ({@code gt6ce:original_hand_crafting/*}).
 *
 * <p>EMI pre-registers one compact synchronized {@code DISPLAY_ONLY} summary per active template
 * (~36 templates) instead of ~5,150 per-material runtime recipes. Both EMI and JEI resolve concrete
 * material outputs and inputs to exact {@code FULL_CRAFTING_AND_PATTERN} specs backed by transient
 * vanilla recipes (preserving single consumer tags for AE2 fuzzy encoding and live backend tool
 * remainders), while shared inputs (tools, steel groups, crafting tables, chests, circuits, gold
 * cables) resolve to compact template summaries bound to their static summary IDs with focused-slot
 * pinning and electric tool mode validation.</p>
 */
public final class OriginalHandCraftingRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "original_hand_crafting";

    private static final EntryAdapter<Entry> ADAPTER = new EntryAdapter<>() {
        @Override
        public String familyId() {
            return FAMILY_ID;
        }

        @Override
        public ResourceLocation exactId(Entry entry) {
            return exactRecipeId(entry);
        }

        @Override
        public ResourceLocation summaryId(String templateId) {
            return OriginalHandCraftingRecipeFamily.summaryId(templateId);
        }

        @Override
        public String templateId(Entry entry) {
            return entry.templateId();
        }

        @Override
        public boolean shapeless(Entry entry) {
            return false;
        }

        @Override
        public int width(Entry entry) {
            return entry.width();
        }

        @Override
        public int height(Entry entry) {
            return entry.height();
        }

        @Override
        public List<SlotMatcher> slots(Entry entry) {
            return entry.slots();
        }

        @Override
        public boolean hasToolSlot(Entry entry) {
            return entry.hasToolSlot();
        }

        @Override
        public ItemStack output(Entry entry) {
            return entry.output();
        }

        @Override
        public Ingredient toolIngredient(SlotMatcher.Tool tool) {
            return OriginalHandCraftingRules.toolIngredient(tool);
        }
    };

    private record CachedIndex(
            long generation,
            WeakReference<RecipeManager> owner,
            Map<String, List<Entry>> templateSnapshot,
            Map<String, Set<String>> activeDisabledSets,
            TemplateIndex<Entry> index) {}

    private final AtomicLong cacheGeneration = new AtomicLong();
    private volatile @Nullable CachedIndex cachedIndex;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return OriginalHandCraftingRules.isTemplateRecipe(manager, id);
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        cachedIndex = null;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        Map<String, OriginalHandCraftingRecipe> activeTemplates = OriginalHandCraftingRules.activeTemplates(manager);
        if (activeTemplates.isEmpty()) {
            return List.of();
        }
        TemplateIndex<Entry> index = viewerIndex(manager, activeTemplates);
        return index.summaries().isEmpty()
                ? List.of()
                : List.copyOf(index.summaries().values());
    }

    @Override
    public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
        ItemStack focus = ToolFamilySupport.singleItemFocus(query);
        if (focus == null) {
            return LookupResult.EMPTY;
        }
        if (query.isOutput()) {
            return TemplateCraftingViewerSupport.lookupOutput(
                    OriginalHandCraftingRules.entriesForOutput(focus.getItem()),
                    entry -> {
                        OriginalHandCraftingRecipe backing =
                                OriginalHandCraftingRules.activeRecipe(manager, entry.templateId());
                        return backing != null && !backing.isMaterialDisabled(entry.material()) ? backing : null;
                    },
                    ADAPTER);
        }
        Map<String, OriginalHandCraftingRecipe> activeTemplates = OriginalHandCraftingRules.activeTemplates(manager);
        if (activeTemplates.isEmpty()) {
            return LookupResult.EMPTY;
        }
        TemplateIndex<Entry> index = viewerIndex(manager, activeTemplates);
        return TemplateCraftingViewerSupport.lookupInput(
                focus,
                index,
                entry -> {
                    OriginalHandCraftingRecipe backing = activeTemplates.get(entry.templateId());
                    return backing != null && !backing.isMaterialDisabled(entry.material()) ? backing : null;
                },
                activeTemplates::get,
                ADAPTER);
    }

    /** Deterministic static summary ID for {@code templateId} (used for EMI filter binding). */
    public static ResourceLocation summaryId(String templateId) {
        return ToolFamilySupport.syntheticId("original_hand_crafting/summary/" + templateId);
    }

    /** Returns the canonical synthetic viewer ID shared by exact lookups and MaterialAtlas previews. */
    public static ResourceLocation exactRecipeId(Entry entry) {
        return ToolFamilySupport.syntheticId("original_hand_crafting/" + entry.path());
    }

    private TemplateIndex<Entry> viewerIndex(
            @Nullable RecipeManager manager, Map<String, OriginalHandCraftingRecipe> activeTemplates) {
        long generation = cacheGeneration.get();
        Map<String, List<Entry>> templateSnapshot = OriginalHandCraftingRules.entriesByTemplate();
        var activeDisabledSets = new LinkedHashMap<String, Set<String>>(activeTemplates.size());
        for (var entry : activeTemplates.entrySet()) {
            activeDisabledSets.put(entry.getKey(), entry.getValue().disabledHeadMaterialSet());
        }
        CachedIndex cached = cachedIndex;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.templateSnapshot() == templateSnapshot
                && cached.activeDisabledSets().equals(activeDisabledSets)) {
            return cached.index();
        }
        var filteredByTemplate = new LinkedHashMap<String, List<Entry>>(activeDisabledSets.size());
        for (var activeEntry : activeDisabledSets.entrySet()) {
            String templateId = activeEntry.getKey();
            Set<String> disabled = activeEntry.getValue();
            List<Entry> rawEntries = templateSnapshot.get(templateId);
            if (rawEntries == null || rawEntries.isEmpty()) continue;
            if (disabled.isEmpty()) {
                filteredByTemplate.put(templateId, rawEntries);
            } else {
                var filtered = new ArrayList<Entry>(rawEntries.size());
                for (Entry entry : rawEntries) {
                    if (!OriginalHandCraftingRules.isMaterialDisabled(entry.material(), disabled)) {
                        filtered.add(entry);
                    }
                }
                if (!filtered.isEmpty()) {
                    filteredByTemplate.put(templateId, List.copyOf(filtered));
                }
            }
        }
        TemplateIndex<Entry> built = TemplateCraftingViewerSupport.buildIndex(filteredByTemplate, ADAPTER);
        if (cacheGeneration.get() == generation) {
            cachedIndex = new CachedIndex(
                    generation,
                    new WeakReference<>(manager),
                    templateSnapshot,
                    Collections.unmodifiableMap(activeDisabledSets),
                    built);
        }
        return built;
    }
}

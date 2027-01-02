package gregtech.compat.common.dynamic.families;

import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.families.TemplateCraftingViewerSupport.EntryAdapter;
import gregtech.compat.common.dynamic.families.TemplateCraftingViewerSupport.TemplateIndex;
import gregtech.content.recipe.CraftingTemplateSlots.SlotMatcher;
import gregtech.content.recipe.StoneCraftingRules;
import gregtech.content.recipe.StoneCraftingRules.Entry;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified dynamic crafting family for {@link StoneCraftingRules} ({@code gt6ce:stone_crafting/*}).
 *
 * <p>EMI pre-registers one compact synchronized {@code DISPLAY_ONLY} summary per active template
 * (20 templates) instead of ~605 per-rock masonry rows. Both EMI and JEI resolve concrete stone
 * blocks, slabs, rock items, and outputs to exact {@code FULL_CRAFTING_AND_PATTERN} specs backed
 * by transient vanilla shaped/shapeless recipes, while shared inputs (saw, file, chisel, hammer,
 * redstone, vine) resolve to compact template summaries bound to their static summary IDs with
 * focused-slot pinning.</p>
 */
public final class StoneCraftingRecipeFamily implements DynamicRecipeFamily {
    public static final String FAMILY_ID = "stone_crafting";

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
            return StoneCraftingRecipeFamily.summaryId(templateId);
        }

        @Override
        public String templateId(Entry entry) {
            return entry.templateId();
        }

        @Override
        public boolean shapeless(Entry entry) {
            return entry.shapeless();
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
            return StoneCraftingRules.toolIngredient(tool);
        }
    };

    private record CachedIndex(
            long generation,
            WeakReference<RecipeManager> owner,
            Map<String, List<Entry>> templateSnapshot,
            Set<String> activeTemplateIds,
            TemplateIndex<Entry> index) {}

    private final AtomicLong cacheGeneration = new AtomicLong();
    private volatile @Nullable CachedIndex cachedIndex;

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return StoneCraftingRules.isTemplateRecipe(manager, id);
    }

    @Override
    public void invalidateCache() {
        cacheGeneration.incrementAndGet();
        cachedIndex = null;
    }

    @Override
    public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
        Map<String, CraftingRecipe> activeTemplates = StoneCraftingRules.activeTemplates(manager);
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
                    StoneCraftingRules.entriesForOutput(focus.getItem()),
                    entry -> StoneCraftingRules.activeRecipe(manager, entry.templateId()),
                    ADAPTER);
        }
        Map<String, CraftingRecipe> activeTemplates = StoneCraftingRules.activeTemplates(manager);
        if (activeTemplates.isEmpty()) {
            return LookupResult.EMPTY;
        }
        TemplateIndex<Entry> index = viewerIndex(manager, activeTemplates);
        return TemplateCraftingViewerSupport.lookupInput(
                focus, index, entry -> activeTemplates.get(entry.templateId()), activeTemplates::get, ADAPTER);
    }

    /** Deterministic static summary ID for {@code templateId} (used for EMI filter binding). */
    public static ResourceLocation summaryId(String templateId) {
        return ToolFamilySupport.syntheticId("stone_crafting/summary/" + templateId);
    }

    /** Canonical synthetic viewer ID shared by exact lookups and MaterialAtlas previews. */
    public static ResourceLocation exactRecipeId(Entry entry) {
        return ToolFamilySupport.syntheticId("stone_crafting/" + entry.path());
    }

    private TemplateIndex<Entry> viewerIndex(
            @Nullable RecipeManager manager, Map<String, CraftingRecipe> activeTemplates) {
        long generation = cacheGeneration.get();
        Map<String, List<Entry>> templateSnapshot = StoneCraftingRules.entriesByTemplate();
        Set<String> activeTemplateIds = Set.copyOf(activeTemplates.keySet());
        CachedIndex cached = cachedIndex;
        if (cached != null
                && cached.generation() == generation
                && cached.owner().get() == manager
                && cached.templateSnapshot() == templateSnapshot
                && cached.activeTemplateIds().equals(activeTemplateIds)) {
            return cached.index();
        }
        var activeEntriesByTemplate = new LinkedHashMap<String, List<Entry>>(activeTemplates.size());
        for (String templateId : activeTemplates.keySet()) {
            List<Entry> entries = templateSnapshot.get(templateId);
            if (entries != null && !entries.isEmpty()) {
                activeEntriesByTemplate.put(templateId, entries);
            }
        }
        TemplateIndex<Entry> built = TemplateCraftingViewerSupport.buildIndex(activeEntriesByTemplate, ADAPTER);
        if (cacheGeneration.get() == generation) {
            cachedIndex = new CachedIndex(
                    generation, new WeakReference<>(manager), templateSnapshot, activeTemplateIds, built);
        }
        return built;
    }
}

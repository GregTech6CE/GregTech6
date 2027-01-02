package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.behavior.BehaviorLighter;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for GT6 {@code BlockStones} masonry crafting rows across all
 * {@link StoneType} rock families and {@link StoneVariant} slab/block pairs.
 *
 * <p>Shared by per-template {@link StoneShapedCraftingRecipe} / {@link StoneShapelessCraftingRecipe}
 * backends (20 templates in {@code RecipeManager} replacing ~605 per-rock runtime recipes) and the
 * unified EMI/JEI {@code StoneCraftingRecipeFamily}, keeping O(1) per-template anchor indexing,
 * exact {@code allowMirror} fidelity, native AE2 substitution ingredients, and tool wear intact.</p>
 */
public final class StoneCraftingRules {
    public static final String RECIPE_ID_PREFIX = "stone_crafting/";

    private StoneCraftingRules() {}

    /** Declarative slot matcher shared between backend crafting matching and viewer specs. */
    public sealed interface SlotMatcher
            permits SlotMatcher.Empty,
                    SlotMatcher.ExactItem,
                    SlotMatcher.Tag,
                    SlotMatcher.TagWithExtras,
                    SlotMatcher.Items,
                    SlotMatcher.Tool {
        Empty EMPTY = new Empty();

        record Empty() implements SlotMatcher {}

        record ExactItem(Item item) implements SlotMatcher {}

        record Tag(TagKey<Item> tag, @Nullable Item representative) implements SlotMatcher {}

        /** Canonical consumer tag plus explicit external alias items absent from the bound tag. */
        record TagWithExtras(
                TagKey<Item> tag,
                List<Item> extraItems,
                @Nullable Item representative) implements SlotMatcher {
            public TagWithExtras {
                extraItems = List.copyOf(extraItems);
            }
        }

        /** Explicit multi-item union (e.g. unbound external rock aliases). */
        record Items(List<Item> items) implements SlotMatcher {
            public Items {
                items = List.copyOf(items);
            }
        }

        /** GT crafting tool slot resolved via {@link CraftingTools#expand(Ingredient)}. */
        record Tool(GTToolType type, Item toolItem) implements SlotMatcher {
            static @Nullable Tool ofType(GTToolType type) {
                Item item = GTToolItems.get(type);
                return item == null || item == net.minecraft.world.item.Items.AIR ? null : new Tool(type, item);
            }
        }
    }

    /** One compiled masonry crafting rule entry (shaped or shapeless). */
    public record Entry(
            ResourceLocation id,
            String path,
            String templateId,
            StoneType stoneType,
            boolean shapeless,
            boolean allowMirror,
            int width,
            int height,
            List<SlotMatcher> slots,
            int nonEmptyCount,
            int anchorSlotIndex,
            boolean hasToolSlot,
            ItemStack output) {
        public Entry {
            slots = List.copyOf(slots);
            output = output.copy();
        }

        public SlotMatcher anchorSlot() {
            return slots.get(anchorSlotIndex);
        }
    }

    private record CacheKey(ItemMaterialRegistry.CompositionState compositionState, boolean tagsBound) {}

    private static final class TemplateGroup {
        final String templateId;
        final boolean shapeless;
        final boolean allowMirror;
        final int width;
        final int height;
        final int nonEmptyCount;
        final List<Entry> entries;
        final Map<Item, List<Entry>> byAnchor;
        final List<Entry> unbound;
        volatile @Nullable NonNullList<Ingredient> defaultIngredients;

        TemplateGroup(
                String templateId,
                boolean shapeless,
                boolean allowMirror,
                int width,
                int height,
                int nonEmptyCount,
                List<Entry> entries,
                Map<Item, List<Entry>> byAnchor,
                List<Entry> unbound) {
            this.templateId = templateId;
            this.shapeless = shapeless;
            this.allowMirror = allowMirror;
            this.width = width;
            this.height = height;
            this.nonEmptyCount = nonEmptyCount;
            this.entries = entries;
            this.byAnchor = byAnchor;
            this.unbound = unbound;
        }
    }

    private record Snapshot(
            CacheKey key,
            List<Entry> allEntries,
            Map<String, Entry> byPath,
            Map<Item, List<Entry>> byOutput,
            Map<String, List<Entry>> byTemplate,
            Map<String, TemplateGroup> templates,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {}

    private static volatile @Nullable Snapshot cachedSnapshot;

    /** Clears cached stone rule snapshots on reload. */
    public static void invalidateCache() {
        cachedSnapshot = null;
    }

    /** Deterministic {@code RecipeManager} ID for one dynamic stone template (e.g. {@code gt6ce:stone_crafting/rocks_to_cobble}). */
    public static ResourceLocation templateRecipeId(String templateId) {
        return Mc.gregtechId(RECIPE_ID_PREFIX + templateId);
    }

    /** Extracts the template ID from a dynamic stone template recipe ID, or {@code null} for unrelated IDs. */
    public static @Nullable String templateIdFromRecipeId(@Nullable ResourceLocation id) {
        if (id == null || !GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())) return null;
        String path = id.getPath();
        return path.startsWith(RECIPE_ID_PREFIX) ? path.substring(RECIPE_ID_PREFIX.length()) : null;
    }

    /** Registers all per-template shaped and shapeless stone crafting recipes into {@code sink}. */
    public static int registerTemplates(GeneratedCraftingSink sink, @Nullable Consumer<ResourceLocation> onAdded) {
        int added = 0;
        for (TemplateGroup group : snapshot().templates().values()) {
            ResourceLocation recipeId = templateRecipeId(group.templateId);
            CraftingRecipe recipe = group.shapeless
                    ? new StoneShapelessCraftingRecipe(
                            recipeId, CraftingBookCategory.BUILDING, group.templateId, group.nonEmptyCount)
                    : new StoneShapedCraftingRecipe(
                            recipeId,
                            CraftingBookCategory.BUILDING,
                            group.templateId,
                            group.width,
                            group.height,
                            group.allowMirror);
            sink.custom(recipeId, recipe);
            if (onAdded != null) onAdded.accept(recipeId);
            added++;
        }
        return added;
    }

    /** Returns the active template recipe for {@code templateId} in {@code manager}, or {@code null}. */
    public static @Nullable CraftingRecipe activeRecipe(@Nullable RecipeManager manager, String templateId) {
        if (manager == null || templateId == null) return null;
        var raw = RecipeLookupCompat.byKey(manager, templateRecipeId(templateId));
        if (raw instanceof StoneShapedCraftingRecipe shaped && templateId.equals(shaped.templateId())) {
            return shaped;
        }
        if (raw instanceof StoneShapelessCraftingRecipe shapeless && templateId.equals(shapeless.templateId())) {
            return shapeless;
        }
        return null;
    }

    /** Returns all active template recipes currently present in {@code manager} in deterministic order. */
    public static Map<String, CraftingRecipe> activeTemplates(@Nullable RecipeManager manager) {
        if (manager == null) return Map.of();
        var active = new LinkedHashMap<String, CraftingRecipe>();
        for (String templateId : snapshot().templates().keySet()) {
            CraftingRecipe recipe = activeRecipe(manager, templateId);
            if (recipe != null) active.put(templateId, recipe);
        }
        return active.isEmpty() ? Map.of() : Collections.unmodifiableMap(active);
    }

    /** True when {@code id} is one of this family's active native template recipes in {@code manager}. */
    public static boolean isTemplateRecipe(@Nullable RecipeManager manager, @Nullable ResourceLocation id) {
        String templateId = templateIdFromRecipeId(id);
        return templateId != null && activeRecipe(manager, templateId) != null;
    }

    /** All compiled entries in deterministic registration order. */
    public static List<Entry> allEntries() {
        return snapshot().allEntries();
    }

    /** Entries grouped by template ID in deterministic registration order. */
    public static Map<String, List<Entry>> entriesByTemplate() {
        return snapshot().byTemplate();
    }

    /** Compiled entries belonging to {@code templateId}, or an empty list if unknown. */
    public static List<Entry> entriesForTemplate(String templateId) {
        if (templateId == null) return List.of();
        return snapshot().byTemplate().getOrDefault(templateId, List.of());
    }

    /** Entries producing {@code outputItem} (for O(1) output focus lookups). */
    public static List<Entry> entriesForOutput(Item outputItem) {
        if (outputItem == null || outputItem == Items.AIR) return List.of();
        return snapshot().byOutput().getOrDefault(outputItem, List.of());
    }

    /** Looks up one entry by relative path (e.g. {@code "stone_marble/rocks_to_cobble"}), or {@code null}. */
    public static @Nullable Entry entryByPath(String path) {
        return snapshot().byPath().get(path);
    }

    /** Expands a tool slot matcher into its live catalytic GT crafting-tool {@link Ingredient}. */
    public static Ingredient toolIngredient(SlotMatcher.Tool tool) {
        Ingredient cached = snapshot().toolIngredients().get(tool);
        return cached != null ? cached : resolveToolIngredient(tool);
    }

    /**
     * Builds the live per-slot {@link Ingredient} list for one shaped stone template so native
     * ingredient indexing and AE2 substitution lookups accept every craftable input while cross-slot
     * rock identity remains enforced by {@link #matchShapedTemplate}.
     */
    public static NonNullList<Ingredient> shapedTemplateIngredients(String templateId, int width, int height) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || group.shapeless || group.width != width || group.height != height) {
            return NonNullList.withSize(Math.max(1, width * height), Ingredient.EMPTY);
        }
        NonNullList<Ingredient> cached = group.defaultIngredients;
        if (cached != null) return cached;
        NonNullList<Ingredient> built = buildTemplateIngredients(group, current);
        group.defaultIngredients = built;
        return built;
    }

    /**
     * Builds the live per-slot {@link Ingredient} list for one shapeless stone template.
     */
    public static NonNullList<Ingredient> shapelessTemplateIngredients(String templateId, int ingredientCount) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || !group.shapeless || group.nonEmptyCount != ingredientCount) {
            return NonNullList.withSize(Math.max(1, ingredientCount), Ingredient.EMPTY);
        }
        NonNullList<Ingredient> cached = group.defaultIngredients;
        if (cached != null) return cached;
        NonNullList<Ingredient> built = buildTemplateIngredients(group, current);
        group.defaultIngredients = built;
        return built;
    }

    /**
     * Builds a concrete transient {@link CraftingRecipe} for {@code entry} (used by MaterialAtlas
     * crafting preview cards).
     */
    public static @Nullable CraftingRecipe displayRecipe(
            Entry entry, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (entry == null || entry.output().isEmpty()) return null;
        if (entry.shapeless()) {
            NonNullList<Ingredient> ingredients =
                    NonNullList.createWithCapacity(entry.slots().size());
            for (SlotMatcher matcher : entry.slots()) {
                Ingredient ingredient = matcherToIngredient(matcher, toolCache, tagCache);
                if (ingredient == Ingredient.EMPTY) return null;
                ingredients.add(ingredient);
            }
            if (ingredients.isEmpty()) return null;
            return RecipeLookupCompat.shapeless(
                    entry.id(),
                    "gt.stone",
                    CraftingBookCategory.BUILDING,
                    entry.output().copy(),
                    ingredients);
        }
        int slotCount = entry.width() * entry.height();
        NonNullList<Ingredient> ingredients = NonNullList.withSize(slotCount, Ingredient.EMPTY);
        boolean anyNonEmpty = false;
        for (int i = 0; i < slotCount; i++) {
            SlotMatcher matcher = entry.slots().get(i);
            Ingredient ingredient = matcherToIngredient(matcher, toolCache, tagCache);
            if (ingredient == Ingredient.EMPTY && !(matcher instanceof SlotMatcher.Empty)) {
                return null;
            }
            if (ingredient != Ingredient.EMPTY) anyNonEmpty = true;
            ingredients.set(i, ingredient);
        }
        if (!anyNonEmpty) return null;
        return RecipeLookupCompat.shaped(
                entry.id(),
                "gt.stone",
                CraftingBookCategory.BUILDING,
                entry.width(),
                entry.height(),
                ingredients,
                entry.output().copy());
    }

    /** Matches {@code grid} against a single shaped stone template in O(1) average time. */
    public static @Nullable Entry matchShapedTemplate(String templateId, CraftingGridView grid) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || group.shapeless) return null;
        int occupied = grid.occupiedCount();
        if (occupied != group.nonEmptyCount) return null;
        if (!toolsUsable(grid)) return null;

        int gridWidth = grid.width();
        int gridHeight = grid.height();
        int minX = gridWidth;
        int minY = gridHeight;
        int maxX = -1;
        int maxY = -1;
        var presentItems = new ArrayList<Item>(occupied);

        for (int y = 0; y < gridHeight; y++) {
            for (int x = 0; x < gridWidth; x++) {
                ItemStack stack = grid.getItem(x + y * gridWidth);
                if (stack.isEmpty()) continue;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                Item item = stack.getItem();
                if (!presentItems.contains(item)) {
                    presentItems.add(item);
                }
            }
        }
        if (maxX < minX) return null;
        int cropWidth = maxX - minX + 1;
        int cropHeight = maxY - minY + 1;
        if (cropWidth != group.width || cropHeight != group.height) return null;

        for (Item item : presentItems) {
            List<Entry> candidates = group.byAnchor.get(item);
            if (candidates == null) continue;
            for (Entry entry : candidates) {
                if (matchesShaped(entry, grid, minX, minY, current)) {
                    return entry;
                }
            }
        }
        if (!group.unbound.isEmpty()) {
            for (Entry entry : group.unbound) {
                if (matchesShaped(entry, grid, minX, minY, current)) {
                    return entry;
                }
            }
        }
        return null;
    }

    /** Matches {@code grid} against a single shapeless stone template in O(1) average time. */
    public static @Nullable Entry matchShapelessTemplate(String templateId, CraftingGridView grid) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || !group.shapeless) return null;
        int occupied = grid.occupiedCount();
        if (occupied != group.nonEmptyCount) return null;
        if (!toolsUsable(grid)) return null;

        var actual = new ArrayList<ItemStack>(occupied);
        var presentItems = new ArrayList<Item>(occupied);
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            actual.add(stack);
            Item item = stack.getItem();
            if (!presentItems.contains(item)) {
                presentItems.add(item);
            }
        }
        if (actual.size() != group.nonEmptyCount) return null;

        for (Item item : presentItems) {
            List<Entry> candidates = group.byAnchor.get(item);
            if (candidates == null) continue;
            for (Entry entry : candidates) {
                if (matchesShapeless(entry, actual, current)) {
                    return entry;
                }
            }
        }
        if (!group.unbound.isEmpty()) {
            for (Entry entry : group.unbound) {
                if (matchesShapeless(entry, actual, current)) {
                    return entry;
                }
            }
        }
        return null;
    }

    private static boolean toolsUsable(CraftingGridView grid) {
        for (int slot = 0; slot < grid.size(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            if (!BehaviorLighter.usableForCrafting(stack)) return false;
            if (stack.getItem() instanceof GTToolItem && !GTToolHelper.isUsable(stack)) return false;
            if (stack.getItem() instanceof ElectricToolItem electric && !electric.canInteract(stack)) return false;
        }
        return true;
    }

    private static boolean matchesShaped(Entry entry, CraftingGridView grid, int minX, int minY, Snapshot current) {
        if (matchesShapedOrientation(entry, grid, minX, minY, false, current)) {
            return true;
        }
        return entry.allowMirror() && matchesShapedOrientation(entry, grid, minX, minY, true, current);
    }

    private static boolean matchesShapedOrientation(
            Entry entry, CraftingGridView grid, int minX, int minY, boolean mirror, Snapshot current) {
        int width = entry.width();
        int height = entry.height();
        int gridWidth = grid.width();
        List<SlotMatcher> slots = entry.slots();
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < width; dx++) {
                int sx = mirror ? width - 1 - dx : dx;
                SlotMatcher matcher = slots.get(sx + dy * width);
                ItemStack actual = grid.getItem((minX + dx) + (minY + dy) * gridWidth);
                if (matcher instanceof SlotMatcher.Empty) {
                    if (!actual.isEmpty()) return false;
                } else {
                    if (actual.isEmpty() || !matchesSlot(matcher, actual, current)) return false;
                }
            }
        }
        return true;
    }

    private static boolean matchesShapeless(Entry entry, List<ItemStack> actual, Snapshot current) {
        List<SlotMatcher> slots = entry.slots();
        int n = slots.size();
        if (actual.size() != n) return false;
        if (n == 1) {
            return matchesSlot(slots.get(0), actual.get(0), current);
        }
        if (n == 2) {
            return (matchesSlot(slots.get(0), actual.get(0), current)
                            && matchesSlot(slots.get(1), actual.get(1), current))
                    || (matchesSlot(slots.get(0), actual.get(1), current)
                            && matchesSlot(slots.get(1), actual.get(0), current));
        }
        return matchShapelessBacktrack(slots, actual, new boolean[n], 0, current);
    }

    private static boolean matchShapelessBacktrack(
            List<SlotMatcher> slots, List<ItemStack> actual, boolean[] used, int slotIdx, Snapshot current) {
        if (slotIdx == slots.size()) return true;
        SlotMatcher matcher = slots.get(slotIdx);
        for (int i = 0; i < actual.size(); i++) {
            if (used[i] || !matchesSlot(matcher, actual.get(i), current)) continue;
            used[i] = true;
            if (matchShapelessBacktrack(slots, actual, used, slotIdx + 1, current)) return true;
            used[i] = false;
        }
        return false;
    }

    private static boolean matchesSlot(SlotMatcher matcher, ItemStack stack, Snapshot current) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return stack.is(exact.item());
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            return stack.is(tag.tag());
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            return stack.is(tagWithExtras.tag()) || tagWithExtras.extraItems().contains(stack.getItem());
        }
        if (matcher instanceof SlotMatcher.Items items) {
            return items.items().contains(stack.getItem());
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            Ingredient ingredient = current.toolIngredients().get(tool);
            if (ingredient == null) ingredient = resolveToolIngredient(tool);
            return ingredient.test(stack);
        }
        return false;
    }

    private static Snapshot snapshot() {
        CacheKey key = currentCacheKey();
        Snapshot existing = cachedSnapshot;
        if (existing != null && existing.key().equals(key)) {
            return existing;
        }
        synchronized (StoneCraftingRules.class) {
            key = currentCacheKey();
            existing = cachedSnapshot;
            if (existing != null && existing.key().equals(key)) {
                return existing;
            }
            Snapshot built = buildSnapshot(key);
            cachedSnapshot = built;
            return built;
        }
    }

    private static CacheKey currentCacheKey() {
        return new CacheKey(ItemMaterialRegistry.compositionState(), Mc.itemTagsBound());
    }

    private static Snapshot buildSnapshot(CacheKey key) {
        var entriesByPath = new LinkedHashMap<String, Entry>();
        for (StoneType type : StoneType.values()) {
            addRock(entriesByPath, type);
        }

        List<Entry> all = List.copyOf(entriesByPath.values());
        var byOutput = new HashMap<Item, List<Entry>>();
        var byTemplate = new LinkedHashMap<String, List<Entry>>();
        var toolIngredients = new LinkedHashMap<SlotMatcher.Tool, Ingredient>();

        for (Entry entry : all) {
            byOutput.computeIfAbsent(entry.output().getItem(), ignored -> new ArrayList<>())
                    .add(entry);
            byTemplate
                    .computeIfAbsent(entry.templateId(), ignored -> new ArrayList<>())
                    .add(entry);
            for (SlotMatcher slot : entry.slots()) {
                if (slot instanceof SlotMatcher.Tool tool) {
                    toolIngredients.computeIfAbsent(tool, StoneCraftingRules::resolveToolIngredient);
                }
            }
        }

        byOutput.replaceAll((k, v) -> List.copyOf(v));
        byTemplate.replaceAll((k, v) -> List.copyOf(v));

        var templates = new LinkedHashMap<String, TemplateGroup>(byTemplate.size());
        for (var groupEntry : byTemplate.entrySet()) {
            String templateId = groupEntry.getKey();
            List<Entry> groupEntries = groupEntry.getValue();
            if (groupEntries.isEmpty()) continue;
            Entry first = groupEntries.get(0);
            var groupAnchor = new HashMap<Item, List<Entry>>();
            var groupUnbound = new ArrayList<Entry>();
            for (Entry entry : groupEntries) {
                if (entry.shapeless() != first.shapeless()
                        || entry.allowMirror() != first.allowMirror()
                        || entry.width() != first.width()
                        || entry.height() != first.height()
                        || entry.nonEmptyCount() != first.nonEmptyCount()) {
                    throw new IllegalStateException("Inconsistent shape within stone template " + templateId);
                }
                var anchorItems = resolveAnchorItems(entry.anchorSlot());
                if (anchorItems.isEmpty()) {
                    groupUnbound.add(entry);
                } else {
                    for (Item item : anchorItems) {
                        groupAnchor
                                .computeIfAbsent(item, ignored -> new ArrayList<>())
                                .add(entry);
                    }
                }
            }
            groupAnchor.replaceAll((k, v) -> List.copyOf(v));
            templates.put(
                    templateId,
                    new TemplateGroup(
                            templateId,
                            first.shapeless(),
                            first.allowMirror(),
                            first.width(),
                            first.height(),
                            first.nonEmptyCount(),
                            groupEntries,
                            Map.copyOf(groupAnchor),
                            List.copyOf(groupUnbound)));
        }

        return new Snapshot(
                key,
                all,
                Map.copyOf(entriesByPath),
                Map.copyOf(byOutput),
                Collections.unmodifiableMap(byTemplate),
                Collections.unmodifiableMap(templates),
                Map.copyOf(toolIngredients));
    }

    private static NonNullList<Ingredient> buildTemplateIngredients(TemplateGroup group, Snapshot current) {
        int slotCount = group.shapeless ? group.nonEmptyCount : group.width * group.height;
        NonNullList<Ingredient> result = NonNullList.withSize(slotCount, Ingredient.EMPTY);
        List<Entry> entries = group.entries;
        if (entries.isEmpty()) return result;

        Entry first = entries.get(0);
        var tagCache = new HashMap<TagKey<Item>, Ingredient>();
        for (int slot = 0; slot < slotCount; slot++) {
            SlotMatcher firstMatcher = first.slots().get(slot);
            boolean varying = false;
            for (int i = 1; i < entries.size(); i++) {
                if (!Objects.equals(firstMatcher, entries.get(i).slots().get(slot))) {
                    varying = true;
                    break;
                }
            }
            if (!varying) {
                result.set(slot, matcherToIngredient(firstMatcher, current.toolIngredients(), tagCache));
                continue;
            }
            var slotItems = new LinkedHashSet<Item>();
            for (Entry entry : entries) {
                SlotMatcher slotMatcher = entry.slots().get(slot);
                List<Item> matched = resolveAnchorItems(slotMatcher);
                if (!matched.isEmpty()) {
                    slotItems.addAll(matched);
                } else if (!current.key().tagsBound()) {
                    Item representative = representativeItem(slotMatcher);
                    if (representative != Items.AIR && representative != Items.BARRIER) {
                        slotItems.add(representative);
                    }
                }
            }
            if (!slotItems.isEmpty()) {
                result.set(slot, Ingredient.of(slotItems.stream().map(ItemStack::new)));
            }
        }
        return result;
    }

    private static Item representativeItem(SlotMatcher matcher) {
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item();
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            if (tag.representative() != null && tag.representative() != Items.AIR) {
                return tag.representative();
            }
            List<Item> bound = boundTagItems(tag.tag());
            return bound.isEmpty() ? Items.AIR : bound.get(0);
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            if (tagWithExtras.representative() != null && tagWithExtras.representative() != Items.AIR) {
                return tagWithExtras.representative();
            }
            List<Item> bound = boundTagItems(tagWithExtras.tag());
            if (!bound.isEmpty()) return bound.get(0);
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER) return extra;
            }
            return Items.AIR;
        }
        if (matcher instanceof SlotMatcher.Items items) {
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) return item;
            }
            return Items.AIR;
        }
        return Items.AIR;
    }

    private static Ingredient matcherToIngredient(
            SlotMatcher matcher, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (matcher instanceof SlotMatcher.Empty) {
            return Ingredient.EMPTY;
        }
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? Ingredient.EMPTY : Ingredient.of(exact.item());
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            return tagCache.computeIfAbsent(tag.tag(), Ingredient::of);
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            var values = new ArrayList<Ingredient.Value>();
            values.add(new Ingredient.TagValue(tagWithExtras.tag()));
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER) {
                    values.add(new Ingredient.ItemValue(new ItemStack(extra)));
                }
            }
            return Ingredient.fromValues(values.stream());
        }
        if (matcher instanceof SlotMatcher.Items items) {
            var stacks = new ArrayList<ItemStack>(items.items().size());
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) stacks.add(new ItemStack(item));
            }
            return stacks.isEmpty() ? Ingredient.EMPTY : Ingredient.of(stacks.stream());
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            Ingredient cached = toolCache.get(tool);
            if (cached != null) return cached;
            Ingredient resolved = resolveToolIngredient(tool);
            toolCache.put(tool, resolved);
            return resolved;
        }
        return Ingredient.EMPTY;
    }

    private static List<Item> resolveAnchorItems(SlotMatcher anchor) {
        if (anchor instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR || exact.item() == Items.BARRIER ? List.of() : List.of(exact.item());
        }
        if (anchor instanceof SlotMatcher.Tag tag) {
            return boundTagItems(tag.tag());
        }
        if (anchor instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            var items = new LinkedHashSet<Item>(boundTagItems(tagWithExtras.tag()));
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER) items.add(extra);
            }
            return items.isEmpty() ? List.of() : List.copyOf(items);
        }
        if (anchor instanceof SlotMatcher.Items items) {
            var filtered = new ArrayList<Item>(items.items().size());
            for (Item item : items.items()) {
                if (item != Items.AIR && item != Items.BARRIER) filtered.add(item);
            }
            return filtered.isEmpty() ? List.of() : List.copyOf(filtered);
        }
        return List.of();
    }

    private static List<Item> boundTagItems(TagKey<Item> tag) {
        var items = new LinkedHashSet<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            Item item = holder.value();
            if (item != Items.AIR && item != Items.BARRIER) items.add(item);
        }
        return items.isEmpty() ? List.of() : List.copyOf(items);
    }

    private static Ingredient resolveToolIngredient(SlotMatcher.Tool tool) {
        Ingredient expanded = CraftingTools.expand(Ingredient.of(tool.toolItem()));
        if (expanded == Ingredient.EMPTY || expanded.isEmpty()) return expanded;
        ItemStack[] items = expanded.getItems();
        if (items.length == 0) return expanded;
        boolean hasGtTool = false;
        for (ItemStack stack : items) {
            if (stack.getItem() instanceof GTToolItem || stack.getItem() instanceof ElectricToolItem) {
                hasGtTool = true;
                break;
            }
        }
        return hasGtTool ? CraftingToolIngredient.of(List.of(items)) : expanded;
    }

    private static void addRock(Map<String, Entry> rows, StoneType type) {
        String path = type.registryId();
        ItemStack rock = GTItems.getStack(MaterialPrefix.rockGt, type.material(), 1);
        ItemStack stone = block(type, StoneVariant.STONE);
        ItemStack cobble = block(type, StoneVariant.COBBLE);
        ItemStack cobbleMossy = block(type, StoneVariant.COBBLE_MOSSY);
        ItemStack bricks = block(type, StoneVariant.BRICKS);
        ItemStack cracked = block(type, StoneVariant.BRICKS_CRACKED);
        ItemStack bricksMossy = block(type, StoneVariant.BRICKS_MOSSY);
        ItemStack chiseled = block(type, StoneVariant.BRICKS_CHISELED);
        ItemStack smooth = block(type, StoneVariant.SMOOTH);
        ItemStack redstoneBricks = block(type, StoneVariant.BRICKS_REDSTONE);
        ItemStack tiles = block(type, StoneVariant.TILES);
        ItemStack smallTiles = block(type, StoneVariant.SMALL_TILES);
        ItemStack smallBricks = block(type, StoneVariant.SMALL_BRICKS);
        ItemStack windmillA = block(type, StoneVariant.WINDMILL_TILES_A);
        ItemStack windmillB = block(type, StoneVariant.WINDMILL_TILES_B);
        ItemStack squareBricks = block(type, StoneVariant.SQUARE_BRICKS);
        ItemStack cobbleSlab = slab(type, StoneVariant.COBBLE);
        if (rock.isEmpty() || stone.isEmpty() || cobble.isEmpty()) return;

        ItemStack smallGear = GTItems.getStack(MaterialPrefix.gearGtSmall, type.material(), 1);
        SlotMatcher.Tool file = SlotMatcher.Tool.ofType(GTToolType.FILE);
        SlotMatcher.Tool chisel = SlotMatcher.Tool.ofType(GTToolType.CHISEL);
        SlotMatcher.Tool hammer = SlotMatcher.Tool.ofType(GTToolType.HARD_HAMMER);
        SlotMatcher.Tool saw = SlotMatcher.Tool.ofType(GTToolType.SAW);

        SlotMatcher rockForm = formMatcher(rock);
        SlotMatcher exactRock = new SlotMatcher.ExactItem(rock.getItem());
        SlotMatcher exactStone = new SlotMatcher.ExactItem(stone.getItem());
        SlotMatcher exactCobble = new SlotMatcher.ExactItem(cobble.getItem());
        SlotMatcher exactRedstone = new SlotMatcher.ExactItem(Items.REDSTONE);
        SlotMatcher exactVine = new SlotMatcher.ExactItem(Items.VINE);

        if (rockForm != null) {
            putShaped(
                    rows,
                    path + "/rocks_to_cobble",
                    "rocks_to_cobble",
                    type,
                    false,
                    List.of("XX", "XX"),
                    Map.of('X', rockForm),
                    'X',
                    cobble);
        }
        if (file != null && !smallGear.isEmpty()) {
            putShaped(
                    rows,
                    path + "/stone_to_small_gear",
                    "stone_to_small_gear",
                    type,
                    false,
                    List.of("X ", " f"),
                    Map.of('X', exactStone, 'f', file),
                    'X',
                    smallGear);
        }
        putShaped(
                rows,
                path + "/rocks_to_stairs",
                "rocks_to_stairs",
                type,
                true,
                List.of(" X", "XX"),
                Map.of('X', exactRock),
                'X',
                new ItemStack(Items.STONE_STAIRS));
        if (!cobbleSlab.isEmpty()) {
            putShaped(
                    rows,
                    path + "/rocks_to_cobble_slab",
                    "rocks_to_cobble_slab",
                    type,
                    false,
                    List.of("XX"),
                    Map.of('X', exactRock),
                    'X',
                    cobbleSlab);
            putShaped(
                    rows,
                    path + "/cobble_to_slabs",
                    "cobble_to_slabs",
                    type,
                    false,
                    List.of("XX"),
                    Map.of('X', exactCobble),
                    'X',
                    copy(cobbleSlab, 4));
        }
        putShaped(
                rows,
                path + "/cobble_to_stairs",
                "cobble_to_stairs",
                type,
                true,
                List.of(" X", "XX"),
                Map.of('X', exactCobble),
                'X',
                new ItemStack(Items.COBBLESTONE_STAIRS, 4));
        putShaped(
                rows,
                path + "/cobble_to_wall",
                "cobble_to_wall",
                type,
                true,
                List.of("XXX", "XXX"),
                Map.of('X', exactCobble),
                'X',
                new ItemStack(Items.COBBLESTONE_WALL, 6));

        for (StoneVariant variant : StoneVariant.values()) {
            ItemStack full = block(type, variant);
            ItemStack half = slab(type, variant);
            if (full.isEmpty() || half.isEmpty()) continue;
            String base = path + "/" + variant.registrySuffix();
            putShaped(
                    rows,
                    base + "_slabs_to_block",
                    "slabs_to_block",
                    type,
                    false,
                    List.of("X", "X"),
                    Map.of('X', new SlotMatcher.ExactItem(half.getItem())),
                    'X',
                    full);
            if (saw != null) {
                putShaped(
                        rows,
                        base + "_to_slab_by_saw",
                        "block_to_slab_by_saw",
                        type,
                        false,
                        List.of("sX"),
                        Map.of('X', new SlotMatcher.ExactItem(full.getItem()), 's', saw),
                        'X',
                        copy(half, 2));
            }
        }

        if (!bricks.isEmpty()) {
            SlotMatcher exactBricks = new SlotMatcher.ExactItem(bricks.getItem());
            if (chisel != null && !cracked.isEmpty()) {
                putShaped(
                        rows,
                        path + "/bricks_cracked_by_chisel",
                        "bricks_cracked_by_chisel",
                        type,
                        false,
                        List.of("y", "X"),
                        Map.of('X', exactBricks, 'y', chisel),
                        'X',
                        cracked);
            }
            if (hammer != null && !cracked.isEmpty()) {
                putShaped(
                        rows,
                        path + "/bricks_cracked_by_hammer",
                        "bricks_cracked_by_hammer",
                        type,
                        false,
                        List.of("h", "X"),
                        Map.of('X', exactBricks, 'h', hammer),
                        'X',
                        cracked);
            }
            if (hammer != null && !redstoneBricks.isEmpty()) {
                putShaped(
                        rows,
                        path + "/bricks_redstone",
                        "bricks_redstone",
                        type,
                        false,
                        List.of("Dh", "X "),
                        Map.of('X', exactBricks, 'D', exactRedstone, 'h', hammer),
                        'X',
                        redstoneBricks);
            }
        }

        if (!smooth.isEmpty()) {
            SlotMatcher exactSmooth = new SlotMatcher.ExactItem(smooth.getItem());
            if (chisel != null && !chiseled.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_chiseled",
                        "smooth_chiseled",
                        type,
                        false,
                        List.of("y", "X"),
                        Map.of('X', exactSmooth, 'y', chisel),
                        'X',
                        chiseled);
            }
            if (!bricks.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_to_bricks",
                        "smooth_to_bricks",
                        type,
                        false,
                        List.of("XX", "XX"),
                        Map.of('X', exactSmooth),
                        'X',
                        copy(bricks, 4));
            }
            if (!tiles.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_to_tiles",
                        "smooth_to_tiles",
                        type,
                        false,
                        List.of("X", "X"),
                        Map.of('X', exactSmooth),
                        'X',
                        copy(tiles, 2));
            }
            if (!smallTiles.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_to_small_tiles",
                        "smooth_to_small_tiles",
                        type,
                        false,
                        List.of("XX"),
                        Map.of('X', exactSmooth),
                        'X',
                        copy(smallTiles, 2));
            }
            if (!smallBricks.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_to_small_bricks",
                        "smooth_to_small_bricks",
                        type,
                        false,
                        List.of("X ", " X"),
                        Map.of('X', exactSmooth),
                        'X',
                        copy(smallBricks, 2));
            }
            if (!windmillA.isEmpty()) {
                putShaped(
                        rows,
                        path + "/smooth_to_windmill_tiles",
                        "smooth_to_windmill_tiles",
                        type,
                        false,
                        List.of(" X", "X "),
                        Map.of('X', exactSmooth),
                        'X',
                        copy(windmillA, 2));
            }
        }

        if (!tiles.isEmpty() && !squareBricks.isEmpty()) {
            putShapeless(
                    rows,
                    path + "/tiles_to_square_bricks",
                    "tile_variant_cycle",
                    type,
                    List.of(new SlotMatcher.ExactItem(tiles.getItem())),
                    0,
                    squareBricks);
            putShapeless(
                    rows,
                    path + "/square_bricks_to_tiles",
                    "tile_variant_cycle",
                    type,
                    List.of(new SlotMatcher.ExactItem(squareBricks.getItem())),
                    0,
                    tiles);
        }
        if (!windmillA.isEmpty() && !windmillB.isEmpty()) {
            putShapeless(
                    rows,
                    path + "/windmill_tiles_a_to_b",
                    "tile_variant_cycle",
                    type,
                    List.of(new SlotMatcher.ExactItem(windmillA.getItem())),
                    0,
                    windmillB);
            putShapeless(
                    rows,
                    path + "/windmill_tiles_b_to_a",
                    "tile_variant_cycle",
                    type,
                    List.of(new SlotMatcher.ExactItem(windmillB.getItem())),
                    0,
                    windmillA);
        }

        if (!cobbleMossy.isEmpty()) {
            putShapeless(
                    rows,
                    path + "/mossy_cobblestone_from_vine",
                    "mossy_from_vine",
                    type,
                    List.of(exactVine, exactCobble),
                    1,
                    cobbleMossy);
        }
        if (!bricks.isEmpty() && !bricksMossy.isEmpty()) {
            putShapeless(
                    rows,
                    path + "/mossy_bricks_from_vine",
                    "mossy_from_vine",
                    type,
                    List.of(exactVine, new SlotMatcher.ExactItem(bricks.getItem())),
                    1,
                    bricksMossy);
        }
        if (!cracked.isEmpty() && !bricksMossy.isEmpty()) {
            putShapeless(
                    rows,
                    path + "/mossy_cracked_bricks_from_vine",
                    "mossy_from_vine",
                    type,
                    List.of(exactVine, new SlotMatcher.ExactItem(cracked.getItem())),
                    1,
                    bricksMossy);
        }
    }

    private static @Nullable SlotMatcher formMatcher(ItemStack input) {
        if (input.isEmpty()) return null;
        var choice = CraftingMaterialForms.resolveChoiceFor(input);
        if (choice == null) {
            return new SlotMatcher.ExactItem(input.getItem());
        }
        if (choice.tag() != null && choice.items().isEmpty()) {
            return new SlotMatcher.Tag(ItemTags.create(choice.tag()), input.getItem());
        }
        var items = new LinkedHashSet<Item>();
        for (ResourceLocation id : choice.items()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) items.add(item);
        }
        if (choice.tag() != null) {
            return items.isEmpty()
                    ? new SlotMatcher.Tag(ItemTags.create(choice.tag()), input.getItem())
                    : new SlotMatcher.TagWithExtras(ItemTags.create(choice.tag()), List.copyOf(items), input.getItem());
        }
        if (items.isEmpty()) return null;
        if (items.size() == 1) return new SlotMatcher.ExactItem(items.iterator().next());
        return new SlotMatcher.Items(List.copyOf(items));
    }

    private static ItemStack block(StoneType type, StoneVariant variant) {
        Block block = GTBlocks.getStone(type, variant);
        return block == null ? ItemStack.EMPTY : new ItemStack(block);
    }

    private static ItemStack slab(StoneType type, StoneVariant variant) {
        Block block = GTBlocks.getStoneSlab(type, variant);
        return block == null ? ItemStack.EMPTY : new ItemStack(block);
    }

    private static ItemStack copy(ItemStack stack, int count) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    private static void putShaped(
            Map<String, Entry> rows,
            String path,
            String templateId,
            StoneType stoneType,
            boolean allowMirror,
            List<String> pattern,
            Map<Character, SlotMatcher> keys,
            char anchorKey,
            ItemStack output) {
        if (output.isEmpty()) return;
        int height = pattern.size();
        int width = pattern.get(0).length();
        var slots = new SlotMatcher[width * height];
        Arrays.fill(slots, SlotMatcher.EMPTY);
        int nonEmpty = 0;
        int anchorIndex = -1;
        boolean hasTool = false;
        for (int y = 0; y < height; y++) {
            String row = pattern.get(y);
            for (int x = 0; x < width; x++) {
                char c = row.charAt(x);
                if (c == ' ') continue;
                SlotMatcher matcher = keys.get(c);
                if (matcher == null || matcher instanceof SlotMatcher.Empty) continue;
                int index = x + y * width;
                slots[index] = matcher;
                nonEmpty++;
                if (c == anchorKey && anchorIndex < 0) anchorIndex = index;
                if (matcher instanceof SlotMatcher.Tool) hasTool = true;
            }
        }
        if (nonEmpty == 0 || anchorIndex < 0) {
            throw new IllegalStateException("Invalid shaped stone crafting pattern for " + path);
        }
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("stone/" + path),
                        path,
                        templateId,
                        stoneType,
                        false,
                        allowMirror,
                        width,
                        height,
                        List.of(slots),
                        nonEmpty,
                        anchorIndex,
                        hasTool,
                        output));
    }

    private static void putShapeless(
            Map<String, Entry> rows,
            String path,
            String templateId,
            StoneType stoneType,
            List<SlotMatcher> slots,
            int anchorIndex,
            ItemStack output) {
        if (output.isEmpty() || slots.isEmpty()) return;
        if (anchorIndex < 0 || anchorIndex >= slots.size()) {
            throw new IllegalStateException("Invalid shapeless stone anchor index for " + path);
        }
        boolean hasTool = false;
        for (SlotMatcher slot : slots) {
            if (slot instanceof SlotMatcher.Tool) hasTool = true;
        }
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("stone/" + path),
                        path,
                        templateId,
                        stoneType,
                        true,
                        false,
                        slots.size(),
                        1,
                        slots,
                        slots.size(),
                        anchorIndex,
                        hasTool,
                        output));
    }

    static void putEntry(Map<String, Entry> rows, Entry entry) {
        Entry previous = rows.putIfAbsent(entry.path(), entry);
        if (previous != null) {
            throw new IllegalStateException("Duplicate stone_crafting rule path: " + entry.path());
        }
    }
}

package gregtech.content.recipe;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.block.inventory.DrawerQuadBlock;
import gregtech.content.block.inventory.MetalChestBlock;
import gregtech.content.block.inventory.SafeBlock;
import gregtech.content.block.misc.AdvancedCraftingTableBlock;
import gregtech.content.block.misc.ChargingCraftingTableBlock;
import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.behavior.BehaviorLighter;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTStorageMetals;
import gregtech.content.registry.GTTechnological;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWires;
import gregtech.content.tool.OriginalToolMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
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
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for GT6's material-templated original hand-crafting rows:
 * raw tool head finishing, machine casings, rods, circular saw blades, electric tool heads,
 * metal storage blocks, 1x wires, and material anvils.
 *
 * <p>Shared by the per-template {@link OriginalHandCraftingRecipe} backend (~36 shaped template
 * recipes in {@code RecipeManager}) and the unified EMI/JEI
 * {@code OriginalHandCraftingRecipeFamily}, replacing ~5,150 runtime-injected static
 * {@code ToolShapedRecipe} rows with O(1) per-template anchor-item indexing while keeping native
 * AE2 shaped substitution ingredients intact.</p>
 */
public final class OriginalHandCraftingRules {
    public static final String RECIPE_ID_PREFIX = "original_hand_crafting/";

    private static final String ELECTRIC_TOOL_HEAD_TEMPLATE_PREFIX = "tool_head/";

    private static final TagKey<Item> CIRCUITS_TIER_4_PLUS = ItemTags.create(Mc.gregtechId("circuits_tier_4_plus"));

    private static final List<String> RAW_TOOL_HEADS = List.of(
            "Arrow",
            "Saw",
            "Chisel",
            "Sword",
            "Pickaxe",
            "Shovel",
            "Spade",
            "UniversalSpade",
            "Axe",
            "AxeDouble",
            "Hoe",
            "Sense",
            "Plow");

    private static final MaterialPrefix[] CASING_PLATES = {
        MaterialPrefix.plate, MaterialPrefix.plateDouble, MaterialPrefix.plateQuadruple, MaterialPrefix.plateDense
    };
    private static final BlockMaterialPrefix[] CASING_BLOCKS = {
        BlockMaterialPrefix.casingMachine,
        BlockMaterialPrefix.casingMachineDouble,
        BlockMaterialPrefix.casingMachineQuadruple,
        BlockMaterialPrefix.casingMachineDense
    };

    private static final SlotMatcher.Tool TAG_FILE = SlotMatcher.Tool.ofTag(GTToolType.FILE.id());
    private static final SlotMatcher.Tool TAG_WRENCH = SlotMatcher.Tool.ofTag(GTToolType.WRENCH.id());
    private static final SlotMatcher.Tool TAG_HAMMER = SlotMatcher.Tool.ofTag(GTToolType.HARD_HAMMER.id());
    private static final SlotMatcher.Tool TAG_WIRE_CUTTER = SlotMatcher.Tool.ofTag(GTToolType.WIRE_CUTTER.id());

    private OriginalHandCraftingRules() {}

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

        /** Explicit multi-item union (e.g. {@code ANY.Steel} material forms or unbound alias fallback). */
        record Items(List<Item> items) implements SlotMatcher {
            public Items {
                items = List.copyOf(items);
            }
        }

        /** GT crafting tool slot resolved via {@link CraftingTools#expand(Ingredient)}. */
        record Tool(@Nullable String toolTag, @Nullable Item singleToolItem) implements SlotMatcher {
            static Tool ofTag(String toolTag) {
                return new Tool(toolTag, null);
            }

            static @Nullable Tool ofType(GTToolType type) {
                Item item = GTToolItems.get(type);
                return item == null || item == net.minecraft.world.item.Items.AIR ? null : new Tool(null, item);
            }
        }
    }

    /** One compiled material-templated original hand-crafting rule entry. */
    public record Entry(
            ResourceLocation id,
            String path,
            String templateId,
            GTMaterial material,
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
        final int width;
        final int height;
        final int nonEmptyCount;
        final List<Entry> entries;
        final Map<Item, List<Entry>> shapedByAnchor;
        final List<Entry> unboundShaped;
        volatile @Nullable NonNullList<Ingredient> defaultIngredients;

        TemplateGroup(
                String templateId,
                int width,
                int height,
                int nonEmptyCount,
                List<Entry> entries,
                Map<Item, List<Entry>> shapedByAnchor,
                List<Entry> unboundShaped) {
            this.templateId = templateId;
            this.width = width;
            this.height = height;
            this.nonEmptyCount = nonEmptyCount;
            this.entries = entries;
            this.shapedByAnchor = shapedByAnchor;
            this.unboundShaped = unboundShaped;
        }
    }

    private record Snapshot(
            CacheKey key,
            List<Entry> allEntries,
            Map<String, Entry> byPath,
            Map<Item, List<Entry>> byOutput,
            Map<String, List<Entry>> byTemplate,
            Map<String, TemplateGroup> templates,
            Map<Item, List<Entry>> shapedByAnchor,
            List<Entry> unboundShaped,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {}

    private static volatile @Nullable Snapshot cachedSnapshot;

    /** Clears cached rule snapshots and tool expansions on reload. */
    public static void invalidateCache() {
        cachedSnapshot = null;
    }

    /** Deterministic {@code RecipeManager} ID for one dynamic template (e.g. {@code gt6ce:original_hand_crafting/wire}). */
    public static ResourceLocation templateRecipeId(String templateId) {
        return Mc.gregtechId(RECIPE_ID_PREFIX + templateId);
    }

    /** Extracts the template ID from a dynamic template recipe ID, or {@code null} for unrelated IDs. */
    public static @Nullable String templateIdFromRecipeId(@Nullable ResourceLocation id) {
        if (id == null || !"gt6ce".equals(id.getNamespace())) return null;
        String path = id.getPath();
        return path.startsWith(RECIPE_ID_PREFIX) ? path.substring(RECIPE_ID_PREFIX.length()) : null;
    }

    /** True when {@code templateId} belongs to electric tool heads gated by {@code toolheadrecipe.disabled_materials}. */
    public static boolean isElectricToolHeadTemplate(String templateId) {
        return templateId != null && templateId.startsWith(ELECTRIC_TOOL_HEAD_TEMPLATE_PREFIX);
    }

    /** Normalizes configured disabled material names into a lowercase immutable lookup set. */
    public static Set<String> normalizeDisabledMaterials(@Nullable Collection<String> names) {
        if (names == null || names.isEmpty()) return Set.of();
        var normalized = new LinkedHashSet<String>(names.size());
        for (String name : names) {
            if (name == null) continue;
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) normalized.add(trimmed.toLowerCase(Locale.ROOT));
        }
        return normalized.isEmpty() ? Set.of() : Set.copyOf(normalized);
    }

    /** True when {@code material} is excluded by a server-synced normalized disabled material set. */
    public static boolean isMaterialDisabled(@Nullable GTMaterial material, Set<String> disabledMaterials) {
        if (material == null || disabledMaterials.isEmpty()) return false;
        return disabledMaterials.contains(material.getName().toLowerCase(Locale.ROOT));
    }

    /** Registers all per-template {@link OriginalHandCraftingRecipe} rows into {@code sink}. */
    public static void registerTemplates(GeneratedCraftingSink sink) {
        List<String> disabledHeads = GregTechConfig.disabledHeadMaterials();
        for (TemplateGroup group : snapshot().templates().values()) {
            ResourceLocation recipeId = templateRecipeId(group.templateId);
            List<String> syncedDisabled = isElectricToolHeadTemplate(group.templateId) ? disabledHeads : List.of();
            sink.custom(
                    recipeId,
                    new OriginalHandCraftingRecipe(
                            recipeId,
                            CraftingBookCategory.MISC,
                            group.templateId,
                            group.width,
                            group.height,
                            syncedDisabled));
        }
    }

    /** Returns the active template recipe for {@code templateId} in {@code manager}, or {@code null}. */
    public static @Nullable OriginalHandCraftingRecipe activeRecipe(
            @Nullable RecipeManager manager, String templateId) {
        if (manager == null || templateId == null) return null;
        return RecipeLookupCompat.byKey(manager, templateRecipeId(templateId)) instanceof OriginalHandCraftingRecipe r
                        && templateId.equals(r.templateId())
                ? r
                : null;
    }

    /** Returns all active template recipes currently present in {@code manager} in deterministic order. */
    public static Map<String, OriginalHandCraftingRecipe> activeTemplates(@Nullable RecipeManager manager) {
        if (manager == null) return Map.of();
        var active = new LinkedHashMap<String, OriginalHandCraftingRecipe>();
        for (String templateId : snapshot().templates().keySet()) {
            OriginalHandCraftingRecipe recipe = activeRecipe(manager, templateId);
            if (recipe != null) active.put(templateId, recipe);
        }
        return active.isEmpty() ? Map.of() : Collections.unmodifiableMap(active);
    }

    /** True when {@code id} is one of this family's active native template recipes in {@code manager}. */
    public static boolean isTemplateRecipe(@Nullable RecipeManager manager, @Nullable ResourceLocation id) {
        String templateId = templateIdFromRecipeId(id);
        return templateId != null && activeRecipe(manager, templateId) != null;
    }

    /** True when at least one dynamic original hand-crafting template recipe is active in {@code manager}. */
    public static boolean isAnyActive(@Nullable RecipeManager manager) {
        if (manager == null) return false;
        for (String templateId : snapshot().templates().keySet()) {
            if (activeRecipe(manager, templateId) != null) return true;
        }
        return false;
    }

    /** All compiled entries in deterministic registration order. */
    public static List<Entry> allEntries() {
        return snapshot().allEntries();
    }

    /** Entries grouped by template ID in deterministic registration order (for compact EMI summaries). */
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

    /** Looks up one entry by relative path (e.g. {@code "rod/ingot/iron"}), or {@code null}. */
    public static @Nullable Entry entryByPath(String path) {
        return snapshot().byPath().get(path);
    }

    /** Expands a tool slot matcher into its live GT crafting-tool {@link Ingredient}. */
    public static Ingredient toolIngredient(SlotMatcher.Tool tool) {
        Ingredient cached = snapshot().toolIngredients().get(tool);
        return cached != null ? cached : resolveToolIngredient(tool);
    }

    /**
     * Builds the live per-slot {@link Ingredient} list for one template's {@code ShapedRecipe}:
     * invariant tool and shared slots keep their exact ingredients, while varying material slots
     * aggregate all valid candidate items across enabled materials so native ingredient indexing
     * and AE2 substitution lookups accept every craftable input while cross-slot material matching
     * remains enforced by {@link #matchTemplate}.
     */
    public static NonNullList<Ingredient> templateIngredients(
            String templateId, int width, int height, Set<String> disabledMaterials) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || group.width != width || group.height != height) {
            return NonNullList.withSize(Math.max(1, width * height), Ingredient.EMPTY);
        }
        if (disabledMaterials == null || disabledMaterials.isEmpty()) {
            NonNullList<Ingredient> cached = group.defaultIngredients;
            if (cached != null) return cached;
            NonNullList<Ingredient> built = buildTemplateIngredients(group, current, Set.of());
            group.defaultIngredients = built;
            return built;
        }
        return buildTemplateIngredients(group, current, disabledMaterials);
    }

    /**
     * Builds a concrete transient {@link CraftingRecipe} for {@code entry} (used by MaterialAtlas
     * crafting preview cards).
     */
    public static @Nullable CraftingRecipe displayRecipe(
            Entry entry, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (entry == null || entry.output().isEmpty()) return null;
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
                "gt.original_hand_crafting",
                CraftingBookCategory.MISC,
                entry.width(),
                entry.height(),
                ingredients,
                entry.output().copy());
    }

    /**
     * Matches {@code grid} against a single template in O(1) average time via per-template
     * dimension/count short-circuiting and anchor-item indexing.
     */
    public static @Nullable Entry matchTemplate(
            String templateId, CraftingGridView grid, Set<String> disabledMaterials) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null) return null;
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
            List<Entry> candidates = group.shapedByAnchor.get(item);
            if (candidates == null) continue;
            for (Entry entry : candidates) {
                if (!isMaterialDisabled(entry.material(), disabledMaterials)
                        && matchesShaped(entry, grid, minX, minY, current)) {
                    return entry;
                }
            }
        }
        if (!group.unboundShaped.isEmpty()) {
            for (Entry entry : group.unboundShaped) {
                if (!isMaterialDisabled(entry.material(), disabledMaterials)
                        && matchesShaped(entry, grid, minX, minY, current)) {
                    return entry;
                }
            }
        }
        return null;
    }

    /**
     * Matches {@code grid} against all original hand-crafting rules in O(1) average time via
     * anchor-item indexing, preserving unmirrored shaped patterns ({@code allow_mirror = false})
     * and GT tool usability checks.
     */
    public static @Nullable Entry match(CraftingGridView grid) {
        int occupied = grid.occupiedCount();
        if (occupied < 2 || occupied > 9) return null;
        if (!toolsUsable(grid)) return null;

        Snapshot current = snapshot();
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

        for (Item item : presentItems) {
            List<Entry> candidates = current.shapedByAnchor().get(item);
            if (candidates == null) continue;
            for (Entry entry : candidates) {
                if (entry.nonEmptyCount() == occupied
                        && entry.width() == cropWidth
                        && entry.height() == cropHeight
                        && matchesShaped(entry, grid, minX, minY, current)) {
                    return entry;
                }
            }
        }
        if (!current.unboundShaped().isEmpty()) {
            for (Entry entry : current.unboundShaped()) {
                if (entry.nonEmptyCount() == occupied
                        && entry.width() == cropWidth
                        && entry.height() == cropHeight
                        && matchesShaped(entry, grid, minX, minY, current)) {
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
        int width = entry.width();
        int height = entry.height();
        int gridWidth = grid.width();
        List<SlotMatcher> slots = entry.slots();
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < width; dx++) {
                SlotMatcher matcher = slots.get(dx + dy * width);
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
        synchronized (OriginalHandCraftingRules.class) {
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
        return new CacheKey(
                ItemMaterialRegistry.compositionState(),
                BuiltInRegistries.ITEM.getTagNames().findAny().isPresent());
    }

    private static Snapshot buildSnapshot(CacheKey key) {
        var entriesByPath = new LinkedHashMap<String, Entry>();
        rods(entriesByPath);
        machineCasings(entriesByPath);
        finishRawToolHeads(entriesByPath);
        circularSawBlades(entriesByPath);
        electricToolHeads(entriesByPath);
        wires(entriesByPath);
        anvils(entriesByPath);
        metalStorage(entriesByPath);

        List<Entry> all = List.copyOf(entriesByPath.values());
        var byOutput = new HashMap<Item, List<Entry>>();
        var byTemplate = new LinkedHashMap<String, List<Entry>>();
        var shapedByAnchor = new HashMap<Item, List<Entry>>();
        var unboundShaped = new ArrayList<Entry>();
        var toolIngredients = new LinkedHashMap<SlotMatcher.Tool, Ingredient>();

        for (Entry entry : all) {
            byOutput.computeIfAbsent(entry.output().getItem(), ignored -> new ArrayList<>())
                    .add(entry);
            byTemplate
                    .computeIfAbsent(entry.templateId(), ignored -> new ArrayList<>())
                    .add(entry);
            for (SlotMatcher slot : entry.slots()) {
                if (slot instanceof SlotMatcher.Tool tool) {
                    toolIngredients.computeIfAbsent(tool, OriginalHandCraftingRules::resolveToolIngredient);
                }
            }
            var anchorItems = resolveAnchorItems(entry.anchorSlot());
            if (anchorItems.isEmpty()) {
                unboundShaped.add(entry);
            } else {
                for (Item item : anchorItems) {
                    shapedByAnchor
                            .computeIfAbsent(item, ignored -> new ArrayList<>())
                            .add(entry);
                }
            }
        }

        byOutput.replaceAll((k, v) -> List.copyOf(v));
        byTemplate.replaceAll((k, v) -> List.copyOf(v));
        shapedByAnchor.replaceAll((k, v) -> List.copyOf(v));

        var templates = new LinkedHashMap<String, TemplateGroup>(byTemplate.size());
        for (var groupEntry : byTemplate.entrySet()) {
            String templateId = groupEntry.getKey();
            List<Entry> groupEntries = groupEntry.getValue();
            if (groupEntries.isEmpty()) continue;
            Entry first = groupEntries.get(0);
            var groupAnchor = new HashMap<Item, List<Entry>>();
            var groupUnbound = new ArrayList<Entry>();
            for (Entry entry : groupEntries) {
                if (entry.width() != first.width()
                        || entry.height() != first.height()
                        || entry.nonEmptyCount() != first.nonEmptyCount()) {
                    throw new IllegalStateException("Inconsistent shape within template " + templateId);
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
                Map.copyOf(shapedByAnchor),
                List.copyOf(unboundShaped),
                Map.copyOf(toolIngredients));
    }

    private static NonNullList<Ingredient> buildTemplateIngredients(
            TemplateGroup group, Snapshot current, Set<String> disabledMaterials) {
        int slotCount = group.width * group.height;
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
                if (isMaterialDisabled(entry.material(), disabledMaterials)) continue;
                SlotMatcher slotMatcher = entry.slots().get(slot);
                List<Item> matched = resolveAnchorItems(slotMatcher);
                if (!matched.isEmpty()) {
                    slotItems.addAll(matched);
                } else {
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
            return tagCache.computeIfAbsent(tag.tag(), key -> {
                List<Item> bound = boundTagItems(key);
                if (!bound.isEmpty()) return Ingredient.of(key);
                return tag.representative() != null && tag.representative() != Items.AIR
                        ? Ingredient.of(tag.representative())
                        : Ingredient.of(key);
            });
        }
        if (matcher instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            var items = new LinkedHashSet<Item>(boundTagItems(tagWithExtras.tag()));
            boolean addedExtra = false;
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR && extra != Items.BARRIER && items.add(extra)) {
                    addedExtra = true;
                }
            }
            if (!addedExtra && !items.isEmpty()) {
                return tagCache.computeIfAbsent(tagWithExtras.tag(), Ingredient::of);
            }
            if (items.isEmpty()
                    && tagWithExtras.representative() != null
                    && tagWithExtras.representative() != Items.AIR) {
                return Ingredient.of(tagWithExtras.representative());
            }
            return items.isEmpty()
                    ? Ingredient.EMPTY
                    : Ingredient.of(items.stream().map(ItemStack::new));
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
            return exact.item() == Items.AIR ? List.of() : List.of(exact.item());
        }
        if (anchor instanceof SlotMatcher.Tag tag) {
            return boundTagItems(tag.tag());
        }
        if (anchor instanceof SlotMatcher.TagWithExtras tagWithExtras) {
            var items = new LinkedHashSet<Item>(boundTagItems(tagWithExtras.tag()));
            for (Item extra : tagWithExtras.extraItems()) {
                if (extra != Items.AIR) items.add(extra);
            }
            return items.isEmpty() ? List.of() : List.copyOf(items);
        }
        if (anchor instanceof SlotMatcher.Items items) {
            return items.items();
        }
        return List.of();
    }

    private static List<Item> boundTagItems(TagKey<Item> tag) {
        var items = new LinkedHashSet<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            Item item = holder.value();
            if (item != Items.AIR) items.add(item);
        }
        return items.isEmpty() ? List.of() : List.copyOf(items);
    }

    private static Ingredient resolveToolIngredient(SlotMatcher.Tool tool) {
        Ingredient expanded = Ingredient.EMPTY;
        if (tool.singleToolItem() != null) {
            expanded = CraftingTools.expand(Ingredient.of(tool.singleToolItem()));
        } else if (tool.toolTag() != null) {
            var tag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "tools/" + tool.toolTag()));
            expanded = CraftingTools.expand(Ingredient.of(tag));
        }
        return wrapCatalyticToolIngredient(expanded);
    }

    private static Ingredient wrapCatalyticToolIngredient(Ingredient expanded) {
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

    private static void rods(Map<String, Entry> rows) {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!isEligibleMaterial(material) || isCoated(material)) continue;
            ItemStack output = GTItems.getStack(MaterialPrefix.stick, material, 1);
            if (output.isEmpty()) continue;
            String matName = MaterialEquivalence.materialName(material);
            for (MaterialPrefix inputForm : List.of(MaterialPrefix.ingot, MaterialPrefix.billet)) {
                ItemStack input = GTItems.getStack(inputForm, material, 1);
                if (input.isEmpty()) continue;
                SlotMatcher formSlot = formMatcher(input);
                if (formSlot == null) continue;
                putShaped(
                        rows,
                        "rod/" + inputForm.getName() + "/" + matName,
                        "rod/" + inputForm.getName(),
                        material,
                        List.of("X ", " f"),
                        Map.of('X', formSlot, 'f', TAG_FILE),
                        'X',
                        output);
            }
        }
    }

    private static void machineCasings(Map<String, Entry> rows) {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!isEligibleMaterial(material)) continue;
            ItemStack rod = GTItems.getStack(MaterialPrefix.stickLong, material, 1);
            if (rod.isEmpty()) continue;
            SlotMatcher rodSlot = formMatcher(rod);
            if (rodSlot == null) continue;
            String matName = MaterialEquivalence.materialName(material);
            for (int grade = 0; grade < CASING_PLATES.length; grade++) {
                ItemStack plate = GTItems.getStack(CASING_PLATES[grade], material, 1);
                ItemStack output = GTBlocks.getStack(CASING_BLOCKS[grade], material);
                if (plate.isEmpty() || output.isEmpty()) continue;
                SlotMatcher plateSlot = formMatcher(plate);
                if (plateSlot == null) continue;
                String gradeName = CASING_BLOCKS[grade].getRegistryName();
                putShaped(
                        rows,
                        "machine_casing/" + gradeName + "/" + matName,
                        "machine_casing/" + gradeName,
                        material,
                        List.of("YXX", "XwX", "XXY"),
                        Map.of('X', plateSlot, 'Y', rodSlot, 'w', TAG_WRENCH),
                        'X',
                        output);
            }
        }
    }

    private static void finishRawToolHeads(Map<String, Entry> rows) {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!isEligibleMaterial(material)) continue;
            String matName = MaterialEquivalence.materialName(material);
            for (String head : RAW_TOOL_HEADS) {
                var raw = PrefixRegistry.byName("toolHeadRaw" + head);
                var finished = PrefixRegistry.byName("toolHead" + head);
                if (raw == null || finished == null) continue;
                ItemStack input = GTItems.getStack(raw, material, 1);
                ItemStack output = GTItems.getStack(finished, material, 1);
                if (input.isEmpty() || output.isEmpty()) continue;
                SlotMatcher rawSlot = formMatcher(input);
                if (rawSlot == null) continue;
                String rawName = raw.getRegistryName();
                putShaped(
                        rows,
                        "raw_tool_heads/" + rawName + "/" + matName,
                        "raw_tool_heads/" + rawName,
                        material,
                        List.of("X ", " f"),
                        Map.of('X', rawSlot, 'f', TAG_FILE),
                        'X',
                        output);
            }
        }
    }

    private static void circularSawBlades(Map<String, Entry> rows) {
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!isEligibleMaterial(material) || isCoated(material)) continue;
            ItemStack output = GTItems.getStack(MaterialPrefix.toolHeadBuzzSaw, material, 1);
            if (output.isEmpty()) continue;
            String matName = MaterialEquivalence.materialName(material);
            for (MaterialPrefix prefix : List.of(MaterialPrefix.plate, MaterialPrefix.plateGem)) {
                ItemStack plate = GTItems.getStack(prefix, material, 1);
                if (plate.isEmpty()) continue;
                SlotMatcher plateSlot = formMatcher(plate);
                if (plateSlot == null) continue;
                String prefixName = prefix.getRegistryName();
                putShaped(
                        rows,
                        "buzzsaw/" + prefixName + "/" + matName,
                        "buzzsaw/" + prefixName,
                        material,
                        List.of("wPh", "P P", "fPx"),
                        Map.of('P', plateSlot, 'w', TAG_WRENCH, 'h', TAG_HAMMER, 'f', TAG_FILE, 'x', TAG_WIRE_CUTTER),
                        'P',
                        output);
            }
        }
    }

    private static void electricToolHeads(Map<String, Entry> rows) {
        SlotMatcher steelPlates = steelFormMatcher(MaterialPrefix.plate);
        SlotMatcher steelRings = steelFormMatcher(MaterialPrefix.ring);
        SlotMatcher steelCurvedPlates = steelFormMatcher(MaterialPrefix.plateCurved);
        if (steelPlates == null || steelRings == null || steelCurvedPlates == null) return;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!isEligibleMaterial(material) || material.has(MaterialProperty.WOOD)) continue;
            String matName = MaterialEquivalence.materialName(material);
            ItemStack chainsawHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, material, 1);
            ItemStack chain = GTItems.getStack(MaterialPrefix.chain, material, 1);
            if (!chainsawHead.isEmpty() && !chain.isEmpty()) {
                SlotMatcher chainSlot = formMatcher(chain);
                if (chainSlot != null) {
                    putShaped(
                            rows,
                            "tool_head/chainsaw/" + matName,
                            "tool_head/chainsaw",
                            material,
                            List.of("WVW", "XhX", "WVW"),
                            Map.of('W', steelPlates, 'V', steelRings, 'X', chainSlot, 'h', TAG_HAMMER),
                            'X',
                            chainsawHead);
                }
            }
            ItemStack drillHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, material, 1);
            if (drillHead.isEmpty()) continue;
            for (MaterialPrefix platePrefix : List.of(MaterialPrefix.plate, MaterialPrefix.plateGem)) {
                ItemStack plate = GTItems.getStack(platePrefix, material, 1);
                if (plate.isEmpty()) continue;
                SlotMatcher plateSlot = formMatcher(plate);
                if (plateSlot == null) continue;
                String prefixName = platePrefix.getRegistryName();
                putShaped(
                        rows,
                        "tool_head/drill/" + prefixName + "/" + matName,
                        "tool_head/drill/" + prefixName,
                        material,
                        List.of("PVP", "PVP", "VhV"),
                        Map.of('P', plateSlot, 'V', steelCurvedPlates, 'h', TAG_HAMMER),
                        'P',
                        drillHead);
            }
        }
    }

    private static void wires(Map<String, Entry> rows) {
        SlotMatcher.Tool wireCutter = SlotMatcher.Tool.ofType(GTToolType.WIRE_CUTTER);
        if (wireCutter == null) return;
        var families = new TreeMap<String, GTMaterial>();
        var sizeOneItems = new HashMap<String, Item>();
        for (var holder : GTWires.allWires()) {
            var block = holder.get();
            if (block == null) continue;
            var spec = block.spec();
            families.putIfAbsent(spec.id(), spec.material());
            if (spec.size() == 1) {
                sizeOneItems.putIfAbsent(spec.id(), block.asItem());
            }
        }
        for (var family : families.entrySet()) {
            Item wire = sizeOneItems.get(family.getKey());
            if (wire == null || wire == Items.AIR) continue;
            ItemStack plate = GTItems.getStack(MaterialPrefix.plate, family.getValue(), 1);
            if (plate.isEmpty()) continue;
            putShaped(
                    rows,
                    "wire/" + family.getKey(),
                    "wire",
                    family.getValue(),
                    List.of("Px"),
                    Map.of('P', new SlotMatcher.ExactItem(plate.getItem()), 'x', wireCutter),
                    'P',
                    new ItemStack(wire));
        }
    }

    private static void anvils(Map<String, Entry> rows) {
        SlotMatcher.Tool hammer = SlotMatcher.Tool.ofType(GTToolType.HARD_HAMMER);
        if (hammer == null) return;
        var anvils = new ArrayList<MaterialAnvilBlock>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (block instanceof MaterialAnvilBlock anvil
                    && "gt6ce".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
                anvils.add(anvil);
            }
        }
        anvils.sort(Comparator.comparing(
                block -> BuiltInRegistries.BLOCK.getKey(block).toString()));
        for (MaterialAnvilBlock anvil : anvils) {
            GTMaterial material = anvil.material();
            ItemStack ring = anvilIngredient(material);
            if (ring.isEmpty()) continue;
            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(anvil);
            putShaped(
                    rows,
                    "anvil/" + key.getPath(),
                    "anvil",
                    material,
                    List.of("RRR", "hR ", "RRR"),
                    Map.of('R', new SlotMatcher.ExactItem(ring.getItem()), 'h', hammer),
                    'R',
                    new ItemStack(anvil.asItem()));
        }
    }

    private static ItemStack anvilIngredient(GTMaterial material) {
        if ("Stone".equals(material.getName())) return new ItemStack(Items.STONE);
        String type = MaterialEquivalence.materialName(material);
        for (String candidate : new String[] {type, type.replace("_", "")}) {
            Item item = BuiltInRegistries.ITEM.get(Mc.gregtechId("stone_" + candidate + "_stone"));
            if (item != Items.AIR) return new ItemStack(item);
        }
        return GTItems.getStack(MaterialPrefix.ingot, material, 1);
    }

    private static void metalStorage(Map<String, Entry> rows) {
        Item goldCable4 = BuiltInRegistries.ITEM.get(Mc.gregtechId("cable_04_gold"));
        Item genericBus = GTTechnological.get("generic_logistics_storage_bus");
        SlotMatcher.Tool screwdriver = SlotMatcher.Tool.ofType(GTToolType.SCREWDRIVER);
        SlotMatcher.Tool wireCutter = SlotMatcher.Tool.ofType(GTToolType.WIRE_CUTTER);
        SlotMatcher.Tool saw = SlotMatcher.Tool.ofType(GTToolType.SAW);
        SlotMatcher.Tool wrench = SlotMatcher.Tool.ofType(GTToolType.WRENCH);
        SlotMatcher chestsTag = new SlotMatcher.Tag(Mc.chestsItemsTag(), Items.CHEST);
        SlotMatcher woodenChestsTag = new SlotMatcher.Tag(Mc.woodenChestsItemsTag(), Items.CHEST);
        SlotMatcher circuitsTier4 = new SlotMatcher.Tag(CIRCUITS_TIER_4_PLUS, null);

        var drawers = new HashMap<GTMaterial, Item>();
        var advTables = new HashMap<GTMaterial, Item>();
        var chargingTables = new HashMap<GTMaterial, Item>();
        var safes = new HashMap<GTMaterial, Item>();
        var keySafes = new HashMap<GTMaterial, Item>();
        var reinforcedChests = new HashMap<GTMaterial, Item>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (!"gt6ce".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) continue;
            if (block instanceof DrawerQuadBlock drawer) drawers.putIfAbsent(drawer.material(), block.asItem());
            else if (block instanceof ChargingCraftingTableBlock ch)
                chargingTables.putIfAbsent(ch.material(), block.asItem());
            else if (block instanceof AdvancedCraftingTableBlock adv)
                advTables.putIfAbsent(adv.material(), block.asItem());
            else if (block instanceof SafeBlock safe) {
                (safe.keyLocked() ? keySafes : safes).putIfAbsent(safe.material(), block.asItem());
            } else if (block instanceof MetalChestBlock chest
                    && chest.shell() == MetalChestBlock.Shell.REINFORCED_WOOD) {
                reinforcedChests.putIfAbsent(chest.material(), block.asItem());
            }
        }

        for (GTStorageMetals.Spec spec : GTStorageMetals.ALL) {
            GTMaterial material = spec.material();
            String suffix = spec.suffix();
            SlotMatcher plate = singleMaterialTag(MaterialPrefix.plate, material);
            SlotMatcher ring = singleMaterialTag(MaterialPrefix.ring, material);
            SlotMatcher stick = singleMaterialTag(MaterialPrefix.stick, material);
            SlotMatcher screw = singleMaterialTag(MaterialPrefix.screw, material);

            ItemStack smallCasing = GTItems.getStack(MaterialPrefix.itemCasing, material, 1);
            Item bottleCrate = BuiltInRegistries.ITEM.get(Mc.gregtechId("bottle_crate_" + suffix));
            if (!smallCasing.isEmpty() && screw != null && screwdriver != null && bottleCrate != Items.AIR) {
                putShaped(
                        rows,
                        "storage/bottle_crate_" + suffix,
                        "storage/bottle_crate",
                        material,
                        List.of("CdC", "TCT"),
                        Map.of('C', new SlotMatcher.ExactItem(smallCasing.getItem()), 'T', screw, 'd', screwdriver),
                        'C',
                        new ItemStack(bottleCrate));
            }

            Item advTable = advTables.get(material);
            Item chargingTable = chargingTables.get(material);
            if (screw != null
                    && goldCable4 != Items.AIR
                    && advTable != null
                    && chargingTable != null
                    && screwdriver != null
                    && wireCutter != null) {
                putShaped(
                        rows,
                        "storage/charging_crafting_table_" + suffix,
                        "storage/charging_crafting_table",
                        material,
                        List.of("WTW", "dMx", "WTW"),
                        Map.of(
                                'W',
                                new SlotMatcher.ExactItem(goldCable4),
                                'T',
                                screw,
                                'M',
                                new SlotMatcher.ExactItem(advTable),
                                'd',
                                screwdriver,
                                'x',
                                wireCutter),
                        'M',
                        new ItemStack(chargingTable));
            }

            if (plate != null && screw != null && advTable != null && screwdriver != null) {
                putShaped(
                        rows,
                        "storage/advanced_crafting_table_" + suffix,
                        "storage/advanced_crafting_table",
                        material,
                        List.of("PdP", "TWT", "PCP"),
                        Map.of(
                                'P',
                                plate,
                                'T',
                                screw,
                                'W',
                                new SlotMatcher.ExactItem(Items.CRAFTING_TABLE),
                                'C',
                                chestsTag,
                                'd',
                                screwdriver),
                        'P',
                        new ItemStack(advTable));
            }

            Item chest = BuiltInRegistries.ITEM.get(Mc.gregtechId("chest_" + suffix));
            Item drawer = drawers.get(material);
            if (screw != null && chest != Items.AIR && drawer != null && screwdriver != null) {
                putShaped(
                        rows,
                        "storage/drawer_quad_" + suffix,
                        "storage/drawer_quad",
                        material,
                        List.of("CTC", "TdT", "CTC"),
                        Map.of('C', new SlotMatcher.ExactItem(chest), 'T', screw, 'd', screwdriver),
                        'C',
                        new ItemStack(drawer));
            }

            ItemStack thickPlate = GTItems.getStack(MaterialPrefix.plateQuintuple, material, 1);
            ItemStack smallGear = GTItems.getStack(MaterialPrefix.gearGtSmall, material, 1);
            ItemStack gear = GTItems.getStack(MaterialPrefix.gearGt, material, 1);
            if (!thickPlate.isEmpty() && !smallGear.isEmpty() && !gear.isEmpty() && stick != null) {
                Item safe = safes.get(material);
                if (safe != null) {
                    putShaped(
                            rows,
                            "storage/safe_" + suffix,
                            "storage/safe",
                            material,
                            List.of("PGP", "GOS", "PGP"),
                            Map.of(
                                    'P',
                                    new SlotMatcher.ExactItem(thickPlate.getItem()),
                                    'G',
                                    new SlotMatcher.ExactItem(smallGear.getItem()),
                                    'O',
                                    new SlotMatcher.ExactItem(gear.getItem()),
                                    'S',
                                    stick),
                            'P',
                            new ItemStack(safe));
                }
                Item keySafe = keySafes.get(material);
                if (keySafe != null) {
                    putShaped(
                            rows,
                            "storage/key_safe_" + suffix,
                            "storage/key_safe",
                            material,
                            List.of("PGP", "OGS", "PGP"),
                            Map.of(
                                    'P',
                                    new SlotMatcher.ExactItem(thickPlate.getItem()),
                                    'G',
                                    new SlotMatcher.ExactItem(smallGear.getItem()),
                                    'O',
                                    new SlotMatcher.ExactItem(gear.getItem()),
                                    'S',
                                    stick),
                            'P',
                            new ItemStack(keySafe));
                }
            }

            Item reinforced = reinforcedChests.get(material);
            if (ring != null && stick != null && reinforced != null && saw != null && wrench != null) {
                putShaped(
                        rows,
                        "storage/reinforced_wood_chest_" + suffix,
                        "storage/reinforced_wood_chest",
                        material,
                        List.of("sSw", "RCR", "SSS"),
                        Map.of('S', stick, 'R', ring, 'C', woodenChestsTag, 's', saw, 'w', wrench),
                        'R',
                        new ItemStack(reinforced));
            }

            if (plate != null && ring != null && stick != null && chest != Items.AIR && saw != null && wrench != null) {
                putShaped(
                        rows,
                        "storage/chest_" + suffix,
                        "storage/chest",
                        material,
                        List.of("sPw", "RSR", "PPP"),
                        Map.of('P', plate, 'R', ring, 'S', stick, 's', saw, 'w', wrench),
                        'R',
                        new ItemStack(chest));
            }

            ItemStack casing = GTBlocks.getStack(BlockMaterialPrefix.casingMachine, material);
            Item massStorage = BuiltInRegistries.ITEM.get(Mc.gregtechId("mass_storage_" + suffix));
            if (screw != null
                    && chest != Items.AIR
                    && !casing.isEmpty()
                    && massStorage != Items.AIR
                    && wrench != null
                    && screwdriver != null) {
                putShaped(
                        rows,
                        "storage/mass_storage_" + suffix,
                        "storage/mass_storage",
                        material,
                        List.of("TCT", "wMd", "TCT"),
                        Map.of(
                                'T',
                                screw,
                                'C',
                                new SlotMatcher.ExactItem(chest),
                                'M',
                                new SlotMatcher.ExactItem(casing.getItem()),
                                'w',
                                wrench,
                                'd',
                                screwdriver),
                        'C',
                        new ItemStack(massStorage));
            }

            Item logisticsStorage = BuiltInRegistries.ITEM.get(Mc.gregtechId("logistics_mass_storage_" + suffix));
            if (screw != null
                    && massStorage != Items.AIR
                    && genericBus != null
                    && genericBus != Items.AIR
                    && logisticsStorage != Items.AIR
                    && wrench != null
                    && screwdriver != null) {
                putShaped(
                        rows,
                        "storage/logistics_mass_storage_" + suffix,
                        "storage/logistics_mass_storage",
                        material,
                        List.of("TQT", "wCd", "TMT"),
                        Map.of(
                                'T',
                                screw,
                                'Q',
                                new SlotMatcher.ExactItem(genericBus),
                                'C',
                                circuitsTier4,
                                'M',
                                new SlotMatcher.ExactItem(massStorage),
                                'w',
                                wrench,
                                'd',
                                screwdriver),
                        'M',
                        new ItemStack(logisticsStorage));
            }
        }
    }

    private static boolean isEligibleMaterial(GTMaterial material) {
        return material.isValid() && material.resolve() == material && !material.has(MaterialProperty.ANTIMATTER);
    }

    private static boolean isCoated(GTMaterial material) {
        return MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.COATED);
    }

    private static @Nullable SlotMatcher singleMaterialTag(MaterialPrefix prefix, GTMaterial material) {
        ItemStack stack = GTItems.getStack(prefix, material, 1);
        if (stack.isEmpty()) return null;
        ResourceLocation tagId = ResourceLocation.parse(
                MaterialEquivalence.canonicalRecipeTag(prefix.getName(), MaterialEquivalence.materialName(material)));
        return new SlotMatcher.Tag(ItemTags.create(tagId), stack.getItem());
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

    private static @Nullable SlotMatcher steelFormMatcher(MaterialPrefix prefix) {
        var items = new LinkedHashSet<Item>();
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (material.isValid() && OriginalToolMaterials.inFamily(material, "Steel")) {
                ItemStack stack = GTItems.getStack(prefix, material, 1);
                if (!stack.isEmpty()) items.add(stack.getItem());
            }
        }
        if (items.isEmpty()) return null;
        if (items.size() == 1) return new SlotMatcher.ExactItem(items.iterator().next());
        return new SlotMatcher.Items(List.copyOf(items));
    }

    private static void putShaped(
            Map<String, Entry> rows,
            String path,
            String templateId,
            GTMaterial material,
            List<String> pattern,
            Map<Character, SlotMatcher> keys,
            char anchorKey,
            ItemStack output) {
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
            throw new IllegalStateException("Invalid shaped original hand-crafting pattern for " + path);
        }
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("hand/" + path),
                        path,
                        templateId,
                        material,
                        width,
                        height,
                        List.of(slots),
                        nonEmpty,
                        anchorIndex,
                        hasTool,
                        output));
    }

    static void putEntry(Map<String, Entry> rows, Entry entry) {
        Entry previous = rows.putIfAbsent(entry.path(), entry);
        if (previous != null) {
            throw new IllegalStateException("Duplicate original_hand_crafting rule path: " + entry.path());
        }
    }
}

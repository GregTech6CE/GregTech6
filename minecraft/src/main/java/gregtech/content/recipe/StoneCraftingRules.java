package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.CraftingTemplateSlots.SlotMatcher;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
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

    /** Canonical static metadata for one dynamic stone crafting template (single source of truth). */
    public record TemplateSpec(
            String templateId, boolean shapeless, boolean allowMirror, int width, int height, int nonEmptyCount) {}

    private static final Map<String, TemplateSpec> TEMPLATE_SPECS = buildTemplateSpecs();

    private static Map<String, TemplateSpec> buildTemplateSpecs() {
        var specs = new LinkedHashMap<String, TemplateSpec>(20);
        registerSpec(specs, new TemplateSpec("rocks_to_cobble", false, false, 2, 2, 4));
        registerSpec(specs, new TemplateSpec("stone_to_small_gear", false, false, 2, 2, 2));
        registerSpec(specs, new TemplateSpec("rocks_to_stairs", false, true, 2, 2, 3));
        registerSpec(specs, new TemplateSpec("rocks_to_cobble_slab", false, false, 2, 1, 2));
        registerSpec(specs, new TemplateSpec("cobble_to_slabs", false, false, 2, 1, 2));
        registerSpec(specs, new TemplateSpec("cobble_to_stairs", false, true, 2, 2, 3));
        registerSpec(specs, new TemplateSpec("cobble_to_wall", false, true, 3, 2, 6));
        registerSpec(specs, new TemplateSpec("slabs_to_block", false, false, 1, 2, 2));
        registerSpec(specs, new TemplateSpec("block_to_slab_by_saw", false, false, 2, 1, 2));
        registerSpec(specs, new TemplateSpec("bricks_cracked_by_chisel", false, false, 1, 2, 2));
        registerSpec(specs, new TemplateSpec("bricks_cracked_by_hammer", false, false, 1, 2, 2));
        registerSpec(specs, new TemplateSpec("bricks_redstone", false, false, 2, 2, 3));
        registerSpec(specs, new TemplateSpec("smooth_chiseled", false, false, 1, 2, 2));
        registerSpec(specs, new TemplateSpec("smooth_to_bricks", false, false, 2, 2, 4));
        registerSpec(specs, new TemplateSpec("smooth_to_tiles", false, false, 1, 2, 2));
        registerSpec(specs, new TemplateSpec("smooth_to_small_tiles", false, false, 2, 1, 2));
        registerSpec(specs, new TemplateSpec("smooth_to_small_bricks", false, false, 2, 2, 2));
        registerSpec(specs, new TemplateSpec("smooth_to_windmill_tiles", false, false, 2, 2, 2));
        registerSpec(specs, new TemplateSpec("tile_variant_cycle", true, false, 1, 1, 1));
        registerSpec(specs, new TemplateSpec("mossy_from_vine", true, false, 2, 1, 2));
        return Collections.unmodifiableMap(specs);
    }

    private static void registerSpec(Map<String, TemplateSpec> specs, TemplateSpec spec) {
        if (specs.putIfAbsent(spec.templateId(), spec) != null) {
            throw new IllegalStateException("Duplicate stone template spec: " + spec.templateId());
        }
    }

    /** Returns the canonical template specification for {@code templateId}, or {@code null} if unknown. */
    public static @Nullable TemplateSpec templateSpec(@Nullable String templateId) {
        return templateId == null ? null : TEMPLATE_SPECS.get(templateId);
    }

    /** Returns all canonical stone template specifications in deterministic order. */
    public static Map<String, TemplateSpec> templateSpecs() {
        return TEMPLATE_SPECS;
    }

    /**
     * Validates a shaped template declaration against {@link #TEMPLATE_SPECS}, returning an error
     * message if invalid or {@code null} when valid.
     */
    public static @Nullable String validateShapedDeclaration(
            String templateId, int width, int height, boolean allowMirror) {
        TemplateSpec spec = templateSpec(templateId);
        if (spec == null) {
            return "Unknown stone crafting template: " + templateId;
        }
        if (spec.shapeless()) {
            return "Stone crafting template '" + templateId + "' is shapeless and cannot use stone_shaped_crafting";
        }
        if (width != spec.width() || height != spec.height()) {
            return "Stone crafting template '"
                    + templateId
                    + "' requires "
                    + spec.width()
                    + "x"
                    + spec.height()
                    + ", got "
                    + width
                    + "x"
                    + height;
        }
        if (allowMirror != spec.allowMirror()) {
            return "Stone crafting template '"
                    + templateId
                    + "' requires allow_mirror="
                    + spec.allowMirror()
                    + ", got "
                    + allowMirror;
        }
        return null;
    }

    /**
     * Validates a shapeless template declaration against {@link #TEMPLATE_SPECS}, returning an error
     * message if invalid or {@code null} when valid.
     */
    public static @Nullable String validateShapelessDeclaration(String templateId, int ingredientCount) {
        TemplateSpec spec = templateSpec(templateId);
        if (spec == null) {
            return "Unknown stone crafting template: " + templateId;
        }
        if (!spec.shapeless()) {
            return "Stone crafting template '" + templateId + "' is shaped and cannot use stone_shapeless_crafting";
        }
        if (ingredientCount != spec.nonEmptyCount()) {
            return "Stone crafting template '"
                    + templateId
                    + "' requires ingredient_count="
                    + spec.nonEmptyCount()
                    + ", got "
                    + ingredientCount;
        }
        return null;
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
        final TemplateSpec spec;
        final List<Entry> entries;
        final Map<Item, List<Entry>> byAnchor;
        final List<Entry> unbound;
        volatile @Nullable NonNullList<Ingredient> defaultIngredients;

        TemplateGroup(TemplateSpec spec, List<Entry> entries, Map<Item, List<Entry>> byAnchor, List<Entry> unbound) {
            this.spec = spec;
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
            TemplateSpec spec = group.spec;
            ResourceLocation recipeId = templateRecipeId(spec.templateId());
            CraftingRecipe recipe = spec.shapeless()
                    ? new StoneShapelessCraftingRecipe(
                            recipeId, CraftingBookCategory.BUILDING, spec.templateId(), spec.nonEmptyCount())
                    : new StoneShapedCraftingRecipe(
                            recipeId,
                            CraftingBookCategory.BUILDING,
                            spec.templateId(),
                            spec.width(),
                            spec.height(),
                            spec.allowMirror());
            sink.custom(recipeId, recipe);
            if (onAdded != null) onAdded.accept(recipeId);
            added++;
        }
        return added;
    }

    /** Returns the active template recipe for {@code templateId} in {@code manager}, or {@code null}. */
    public static @Nullable CraftingRecipe activeRecipe(@Nullable RecipeManager manager, String templateId) {
        if (manager == null || templateId == null) return null;
        TemplateSpec spec = templateSpec(templateId);
        if (spec == null) return null;
        var raw = RecipeLookupCompat.byKey(manager, templateRecipeId(templateId));
        if (!spec.shapeless()) {
            if (raw instanceof StoneShapedCraftingRecipe shaped
                    && templateId.equals(shaped.templateId())
                    && validateShapedDeclaration(
                                    shaped.templateId(), shaped.getWidth(), shaped.getHeight(), shaped.allowMirror())
                            == null) {
                return shaped;
            }
            return null;
        }
        if (raw instanceof StoneShapelessCraftingRecipe shapeless
                && templateId.equals(shapeless.templateId())
                && validateShapelessDeclaration(shapeless.templateId(), shapeless.ingredientCount()) == null) {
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
        return cached != null ? cached : CraftingTemplateSlots.resolveToolIngredient(tool);
    }

    /**
     * Builds the live per-slot {@link Ingredient} list for one shaped stone template so native
     * ingredient indexing and AE2 substitution lookups accept every craftable input while cross-slot
     * rock identity remains enforced by {@link #matchShapedTemplate}.
     */
    public static NonNullList<Ingredient> shapedTemplateIngredients(String templateId, int width, int height) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || group.spec.shapeless() || group.spec.width() != width || group.spec.height() != height) {
            return NonNullList.withSize(Math.max(1, width * height), Ingredient.EMPTY);
        }
        return templateIngredients(group, current);
    }

    /** Builds the live per-slot {@link Ingredient} list for one shapeless stone template. */
    public static NonNullList<Ingredient> shapelessTemplateIngredients(String templateId, int ingredientCount) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || !group.spec.shapeless() || group.spec.nonEmptyCount() != ingredientCount) {
            return NonNullList.withSize(Math.max(1, ingredientCount), Ingredient.EMPTY);
        }
        return templateIngredients(group, current);
    }

    private static NonNullList<Ingredient> templateIngredients(TemplateGroup group, Snapshot current) {
        NonNullList<Ingredient> cached = group.defaultIngredients;
        if (cached != null) return cached;
        int slotCount = group.spec.shapeless() ? group.spec.nonEmptyCount() : group.spec.width() * group.spec.height();
        var entrySlots = new ArrayList<List<SlotMatcher>>(group.entries.size());
        for (Entry entry : group.entries) {
            entrySlots.add(entry.slots());
        }
        NonNullList<Ingredient> built = CraftingTemplateSlots.buildTemplateIngredients(
                slotCount, entrySlots, current.key().tagsBound(), current.toolIngredients());
        group.defaultIngredients = built;
        return built;
    }

    /**
     * Builds a concrete transient {@link CraftingRecipe} for {@code entry} (used by MaterialAtlas
     * crafting preview cards).
     */
    public static @Nullable CraftingRecipe displayRecipe(
            Entry entry, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (entry == null) return null;
        return CraftingTemplateSlots.displayRecipe(
                entry.id(),
                "gt.stone",
                CraftingBookCategory.BUILDING,
                entry.shapeless(),
                entry.width(),
                entry.height(),
                entry.slots(),
                entry.output(),
                toolCache,
                tagCache);
    }

    /** Matches {@code grid} against a single shaped stone template in O(1) average time. */
    public static @Nullable Entry matchShapedTemplate(String templateId, CraftingGridView grid) {
        Snapshot current = snapshot();
        TemplateGroup group = current.templates().get(templateId);
        if (group == null || group.spec.shapeless()) return null;
        int occupied = grid.occupiedCount();
        if (occupied != group.spec.nonEmptyCount()) return null;
        if (!CraftingTools.allToolsUsable(grid)) return null;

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
        if (cropWidth != group.spec.width() || cropHeight != group.spec.height()) return null;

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
        if (group == null || !group.spec.shapeless()) return null;
        int occupied = grid.occupiedCount();
        if (occupied != group.spec.nonEmptyCount()) return null;
        if (!CraftingTools.allToolsUsable(grid)) return null;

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
        if (actual.size() != group.spec.nonEmptyCount()) return null;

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

    private static boolean matchesShaped(Entry entry, CraftingGridView grid, int minX, int minY, Snapshot current) {
        return CraftingTemplateSlots.matchesShaped(
                entry.width(),
                entry.height(),
                entry.slots(),
                entry.allowMirror(),
                grid,
                minX,
                minY,
                current.toolIngredients());
    }

    private static boolean matchesShapeless(Entry entry, List<ItemStack> actual, Snapshot current) {
        List<SlotMatcher> slots = entry.slots();
        int n = slots.size();
        if (actual.size() != n) return false;
        Map<SlotMatcher.Tool, Ingredient> toolIngredients = current.toolIngredients();
        if (n == 1) {
            return CraftingTemplateSlots.matchesSlot(slots.get(0), actual.get(0), toolIngredients);
        }
        if (n == 2) {
            return (CraftingTemplateSlots.matchesSlot(slots.get(0), actual.get(0), toolIngredients)
                            && CraftingTemplateSlots.matchesSlot(slots.get(1), actual.get(1), toolIngredients))
                    || (CraftingTemplateSlots.matchesSlot(slots.get(0), actual.get(1), toolIngredients)
                            && CraftingTemplateSlots.matchesSlot(slots.get(1), actual.get(0), toolIngredients));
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
                    toolIngredients.computeIfAbsent(tool, CraftingTemplateSlots::resolveToolIngredient);
                }
            }
        }

        byOutput.replaceAll((k, v) -> List.copyOf(v));
        byTemplate.replaceAll((k, v) -> List.copyOf(v));

        var templates = new LinkedHashMap<String, TemplateGroup>(byTemplate.size());
        for (var groupEntry : byTemplate.entrySet()) {
            String templateId = groupEntry.getKey();
            TemplateSpec spec = TEMPLATE_SPECS.get(templateId);
            if (spec == null) {
                throw new IllegalStateException("Undeclared stone crafting template: " + templateId);
            }
            List<Entry> groupEntries = groupEntry.getValue();
            if (groupEntries.isEmpty()) continue;
            var groupAnchor = new HashMap<Item, List<Entry>>();
            var groupUnbound = new ArrayList<Entry>();
            for (Entry entry : groupEntries) {
                if (entry.shapeless() != spec.shapeless()
                        || entry.allowMirror() != spec.allowMirror()
                        || entry.width() != spec.width()
                        || entry.height() != spec.height()
                        || entry.nonEmptyCount() != spec.nonEmptyCount()) {
                    throw new IllegalStateException(
                            "Compiled entry does not match canonical TemplateSpec for " + templateId);
                }
                var anchorItems = CraftingTemplateSlots.resolveAnchorItems(entry.anchorSlot());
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
                    new TemplateGroup(spec, groupEntries, Map.copyOf(groupAnchor), List.copyOf(groupUnbound)));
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

        SlotMatcher rockForm = CraftingTemplateSlots.formMatcher(rock);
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
        var compiled = CraftingTemplateSlots.compileShapedPattern(pattern, keys, anchorKey, "stone crafting " + path);
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("stone/" + path),
                        path,
                        templateId,
                        stoneType,
                        false,
                        allowMirror,
                        compiled.width(),
                        compiled.height(),
                        compiled.slots(),
                        compiled.nonEmptyCount(),
                        compiled.anchorSlotIndex(),
                        compiled.hasToolSlot(),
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

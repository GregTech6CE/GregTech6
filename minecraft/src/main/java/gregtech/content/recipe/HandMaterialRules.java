package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.behavior.BehaviorLighter;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTSignalWires;
import gregtech.content.registry.GTWires;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
 * Single source of truth for GT6's material hand-crafting rows ({@code BlockStones},
 * {@code Loader_Recipes_Vanilla}, {@code Loader_OreProcessing}, {@code Loader_Recipes_Other}).
 *
 * <p>Shared by the dynamic {@link HandMaterialCraftingRecipe} backend and the unified EMI/JEI
 * {@code HandMaterialRecipeFamily}, replacing ~5,400 static JSON recipes in the datapack override
 * layer with one custom recipe and indexed O(1) anchor matching.</p>
 */
public final class HandMaterialRules {
    public static final ResourceLocation RECIPE_ID = Mc.gregtechId("hand_material");

    private static final TagKey<Item> ANY_RUBBER_PLATE =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "technology/any_rubber_plate"));
    private static final TagKey<Item> ANY_IRON_RAW_PICKAXE_HEAD =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "technology/any_iron_raw_pickaxe_head"));
    private static final TagKey<Item> ANY_IRON_PICKAXE_HEAD =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "technology/any_iron_pickaxe_head"));

    private static final SlotMatcher.Tool SAW = SlotMatcher.Tool.ofTag("saw");
    private static final SlotMatcher.Tool FILE = SlotMatcher.Tool.ofTag("file");
    private static final SlotMatcher.Tool WRENCH = SlotMatcher.Tool.ofTag("wrench");
    private static final SlotMatcher.Tool WIRE_CUTTER = SlotMatcher.Tool.ofTag("wire_cutter");
    private static final SlotMatcher.Tool HAMMER = SlotMatcher.Tool.ofTag("hammer");
    private static final SlotMatcher.Tool HAND_DRILL = SlotMatcher.Tool.ofTag("hand_drill");
    private static final SlotMatcher.Tool SCREWDRIVER = SlotMatcher.Tool.ofTag("screwdriver");
    private static final SlotMatcher.Tool SAW_OR_AXE = SlotMatcher.Tool.ofTags(List.of("saw", "axe"));

    private HandMaterialRules() {}

    /** Declarative slot matcher shared between backend crafting matching and viewer specs. */
    public sealed interface SlotMatcher
            permits SlotMatcher.Empty, SlotMatcher.ExactItem, SlotMatcher.Tag, SlotMatcher.Tool {
        Empty EMPTY = new Empty();

        record Empty() implements SlotMatcher {}

        record ExactItem(Item item) implements SlotMatcher {}

        record Tag(TagKey<Item> tag, @Nullable Item representative) implements SlotMatcher {}

        record Tool(List<String> toolTags, @Nullable Item singleToolItem) implements SlotMatcher {
            public Tool {
                toolTags = List.copyOf(toolTags);
            }

            static Tool ofTag(String toolTag) {
                return new Tool(List.of(toolTag), null);
            }

            static Tool ofTags(List<String> toolTags) {
                return new Tool(toolTags, null);
            }

            static Tool ofItem(Item item) {
                return new Tool(List.of(), item);
            }
        }
    }

    /** One compiled material hand-crafting rule entry. */
    public record Entry(
            ResourceLocation id,
            String path,
            String templateId,
            GTMaterial material,
            boolean shaped,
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

    private record Snapshot(
            CacheKey key,
            List<Entry> allEntries,
            Map<String, Entry> byPath,
            Map<Item, List<Entry>> byOutput,
            Map<String, List<Entry>> byTemplate,
            Map<Item, List<Entry>> shapedByAnchor,
            Map<Item, List<Entry>> shapelessByAnchor,
            List<Entry> unboundShaped,
            List<Entry> unboundShapeless,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {}

    private static volatile @Nullable Snapshot cachedSnapshot;

    /** Clears cached rule snapshots and tool-tag expansions on reload. */
    public static void invalidateCache() {
        cachedSnapshot = null;
    }

    /** True when the dynamic hand-material recipe is registered and enabled in {@code manager}. */
    public static boolean isActive(@Nullable RecipeManager manager) {
        return manager != null && RecipeLookupCompat.byKey(manager, RECIPE_ID) instanceof HandMaterialCraftingRecipe;
    }

    /** All compiled hand-material entries in deterministic registration order. */
    public static List<Entry> allEntries() {
        return snapshot().allEntries();
    }

    /** Entries grouped by template ID in deterministic registration order (used for compact EMI summaries). */
    public static Map<String, List<Entry>> entriesByTemplate() {
        return snapshot().byTemplate();
    }

    /** Entries producing {@code outputItem} (used for O(1) output focus lookups). */
    public static List<Entry> entriesForOutput(Item outputItem) {
        if (outputItem == null || outputItem == Items.AIR) return List.of();
        return snapshot().byOutput().getOrDefault(outputItem, List.of());
    }

    /** Looks up one entry by relative path (e.g. {@code "craft/plate_tiny/copper"}), or {@code null}. */
    public static @Nullable Entry entryByPath(String path) {
        return snapshot().byPath().get(path);
    }

    /** Expands a tool slot matcher into its live GT crafting-tool {@link Ingredient}. */
    public static Ingredient toolIngredient(SlotMatcher.Tool tool) {
        Ingredient cached = snapshot().toolIngredients().get(tool);
        return cached != null ? cached : resolveToolIngredient(tool);
    }

    /** Builds a concrete transient {@link CraftingRecipe} for {@code entry} (used by MaterialAtlas previews). */
    public static @Nullable CraftingRecipe displayRecipe(
            Entry entry, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (entry == null || entry.output().isEmpty()) return null;
        int slotCount = entry.slots().size();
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
        if (entry.shaped()) {
            return RecipeLookupCompat.shaped(
                    entry.id(),
                    "gt.hand_material",
                    CraftingBookCategory.MISC,
                    entry.width(),
                    entry.height(),
                    ingredients,
                    entry.output().copy());
        }
        return RecipeLookupCompat.shapeless(
                entry.id(),
                "gt.hand_material",
                CraftingBookCategory.MISC,
                entry.output().copy(),
                ingredients);
    }

    private static Ingredient matcherToIngredient(
            SlotMatcher matcher, Map<SlotMatcher.Tool, Ingredient> toolCache, Map<TagKey<Item>, Ingredient> tagCache) {
        if (matcher instanceof SlotMatcher.Empty) return Ingredient.EMPTY;
        if (matcher instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? Ingredient.EMPTY : Ingredient.of(exact.item());
        }
        if (matcher instanceof SlotMatcher.Tag tag) {
            return tagCache.computeIfAbsent(tag.tag(), key -> {
                if (BuiltInRegistries.ITEM.getTagOrEmpty(key).iterator().hasNext()) {
                    return Ingredient.of(key);
                }
                return tag.representative() != null && tag.representative() != Items.AIR
                        ? Ingredient.of(tag.representative())
                        : Ingredient.of(key);
            });
        }
        if (matcher instanceof SlotMatcher.Tool tool) {
            return toolCache.computeIfAbsent(tool, HandMaterialRules::toolIngredient);
        }
        return Ingredient.EMPTY;
    }

    /**
     * Matches {@code grid} against all hand-material rules in O(1) average time via anchor-item
     * indexing, preserving unmirrored shaped patterns ({@code allow_mirror = false}) and GT tool
     * usability checks.
     */
    public static @Nullable Entry match(CraftingGridView grid) {
        int occupied = grid.occupiedCount();
        if (occupied <= 0 || occupied > 9) return null;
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

        List<ItemStack> occupiedStacks = null;
        for (Item item : presentItems) {
            List<Entry> candidates = current.shapelessByAnchor().get(item);
            if (candidates == null) continue;
            for (Entry entry : candidates) {
                if (entry.nonEmptyCount() != occupied) continue;
                if (occupiedStacks == null) occupiedStacks = collectOccupied(grid, occupied);
                if (matchesShapeless(entry, occupiedStacks, current)) {
                    return entry;
                }
            }
        }
        if (!current.unboundShapeless().isEmpty()) {
            for (Entry entry : current.unboundShapeless()) {
                if (entry.nonEmptyCount() != occupied) continue;
                if (occupiedStacks == null) occupiedStacks = collectOccupied(grid, occupied);
                if (matchesShapeless(entry, occupiedStacks, current)) {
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

    private static List<ItemStack> collectOccupied(CraftingGridView grid, int occupied) {
        var stacks = new ArrayList<ItemStack>(occupied);
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        return stacks;
    }

    private static boolean matchesShapeless(Entry entry, List<ItemStack> occupiedStacks, Snapshot current) {
        List<SlotMatcher> slots = entry.slots();
        int count = slots.size();
        if (occupiedStacks.size() != count) return false;
        if (count == 1) {
            return matchesSlot(slots.get(0), occupiedStacks.get(0), current);
        }
        boolean[] used = new boolean[count];
        return matchShapelessSlot(slots, occupiedStacks, used, 0, current);
    }

    private static boolean matchShapelessSlot(
            List<SlotMatcher> slots, List<ItemStack> stacks, boolean[] used, int slotIdx, Snapshot current) {
        if (slotIdx == slots.size()) return true;
        SlotMatcher matcher = slots.get(slotIdx);
        for (int i = 0; i < stacks.size(); i++) {
            if (used[i]) continue;
            if (!matchesSlot(matcher, stacks.get(i), current)) continue;
            used[i] = true;
            if (matchShapelessSlot(slots, stacks, used, slotIdx + 1, current)) return true;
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
        synchronized (HandMaterialRules.class) {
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
        clayForms(entriesByPath);
        rocks(entriesByPath, GTMaterialRegistry.get("Stone"), new ItemStack(Items.COBBLESTONE));
        rocks(entriesByPath, GTMaterialRegistry.get("Granite"), new ItemStack(Items.GRANITE));
        rocks(entriesByPath, GTMaterialRegistry.get("Diorite"), new ItemStack(Items.DIORITE));
        rocks(entriesByPath, GTMaterialRegistry.get("Andesite"), new ItemStack(Items.ANDESITE));
        rocks(entriesByPath, GTMaterialRegistry.get("Basalt"), new ItemStack(Items.BASALT));
        rocks(entriesByPath, GTMaterialRegistry.get("Netherrack"), new ItemStack(Items.NETHERRACK));
        rocks(entriesByPath, GTMaterialRegistry.get("Endstone"), new ItemStack(Items.END_STONE));

        GTMaterial empty = GTMaterialRegistry.get("Empty");
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (!material.isValid() || material.has(MaterialProperty.ANTIMATTER)) continue;
            // Loader_OreProcessing shapeless rows run before the CraftFrom COATED filter.
            shapeless(entriesByPath, material, empty);
            if (coated(material)) continue;
            handForms(entriesByPath, material);
            smallGear(entriesByPath, material);
            ItemStack bolt = mat("bolt", material);
            ItemStack screw = mat("screw", material);
            if (bolt.isEmpty() || screw.isEmpty()) continue;
            putShaped(
                    entriesByPath,
                    "craft/screw/" + slug(material),
                    "craft/screw",
                    material,
                    List.of("fX", "X "),
                    Map.of('f', FILE, 'X', form("bolt", material, bolt)),
                    'X',
                    copy(screw, 1));
        }
        cables(entriesByPath);
        signalWires(entriesByPath);

        List<Entry> all = List.copyOf(entriesByPath.values());
        var byOutput = new HashMap<Item, List<Entry>>();
        var byTemplate = new LinkedHashMap<String, List<Entry>>();
        var shapedByAnchor = new HashMap<Item, List<Entry>>();
        var shapelessByAnchor = new HashMap<Item, List<Entry>>();
        var unboundShaped = new ArrayList<Entry>();
        var unboundShapeless = new ArrayList<Entry>();
        var toolIngredients = new LinkedHashMap<SlotMatcher.Tool, Ingredient>();

        for (Entry entry : all) {
            byOutput.computeIfAbsent(entry.output().getItem(), ignored -> new ArrayList<>())
                    .add(entry);
            byTemplate
                    .computeIfAbsent(entry.templateId(), ignored -> new ArrayList<>())
                    .add(entry);
            for (SlotMatcher slot : entry.slots()) {
                if (slot instanceof SlotMatcher.Tool tool) {
                    toolIngredients.computeIfAbsent(tool, HandMaterialRules::resolveToolIngredient);
                }
            }
            SlotMatcher anchor = entry.anchorSlot();
            var anchorItems = resolveAnchorItems(anchor);
            if (anchorItems.isEmpty()) {
                if (entry.shaped()) unboundShaped.add(entry);
                else unboundShapeless.add(entry);
            } else {
                var target = entry.shaped() ? shapedByAnchor : shapelessByAnchor;
                for (Item item : anchorItems) {
                    target.computeIfAbsent(item, ignored -> new ArrayList<>()).add(entry);
                }
            }
        }

        byOutput.replaceAll((k, v) -> List.copyOf(v));
        byTemplate.replaceAll((k, v) -> List.copyOf(v));
        shapedByAnchor.replaceAll((k, v) -> List.copyOf(v));
        shapelessByAnchor.replaceAll((k, v) -> List.copyOf(v));

        return new Snapshot(
                key,
                all,
                Map.copyOf(entriesByPath),
                Map.copyOf(byOutput),
                Collections.unmodifiableMap(byTemplate),
                Map.copyOf(shapedByAnchor),
                Map.copyOf(shapelessByAnchor),
                List.copyOf(unboundShaped),
                List.copyOf(unboundShapeless),
                Map.copyOf(toolIngredients));
    }

    private static List<Item> resolveAnchorItems(SlotMatcher anchor) {
        if (anchor instanceof SlotMatcher.ExactItem exact) {
            return exact.item() == Items.AIR ? List.of() : List.of(exact.item());
        }
        if (anchor instanceof SlotMatcher.Tag tag) {
            var items = new LinkedHashSet<Item>();
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag.tag())) {
                Item item = holder.value();
                if (item != Items.AIR) items.add(item);
            }
            return items.isEmpty() ? List.of() : List.copyOf(items);
        }
        return List.of();
    }

    private static Ingredient resolveToolIngredient(SlotMatcher.Tool tool) {
        if (tool.singleToolItem() != null) {
            return wrapCatalyticToolIngredient(CraftingTools.expand(Ingredient.of(tool.singleToolItem())));
        }
        if (tool.toolTags().size() == 1) {
            var tag = ItemTags.create(ResourceLocation.fromNamespaceAndPath(
                    "forge", "tools/" + tool.toolTags().get(0)));
            return wrapCatalyticToolIngredient(CraftingTools.expand(Ingredient.of(tag)));
        }
        var merged = new ArrayList<ItemStack>();
        var seen = new LinkedHashSet<Item>();
        boolean hasGtTool = false;
        for (String toolTag : tool.toolTags()) {
            var tag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "tools/" + toolTag));
            Ingredient expanded = CraftingTools.expand(Ingredient.of(tag));
            for (ItemStack candidate : expanded.getItems()) {
                if (candidate.isEmpty() || candidate.is(Items.BARRIER)) continue;
                if (seen.add(candidate.getItem())) {
                    if (candidate.getItem() instanceof GTToolItem || candidate.getItem() instanceof ElectricToolItem) {
                        hasGtTool = true;
                    }
                    merged.add(candidate.copy());
                }
            }
        }
        if (merged.isEmpty()) return Ingredient.EMPTY;
        return hasGtTool ? CraftingToolIngredient.of(merged) : Ingredient.of(merged.stream());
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

    private static void clayForms(Map<String, Entry> rows) {
        Item rollingPinItem = BuiltInRegistries.ITEM.get(Mc.gregtechId("tool_rolling_pin"));
        if (rollingPinItem == Items.AIR) return;
        SlotMatcher.Tool rollingPin = SlotMatcher.Tool.ofItem(rollingPinItem);
        DiggableRecipes.clayBalls().forEach((material, ball) -> {
            ItemStack plate = mat("plate", material);
            ItemStack curved = mat("plateCurved", material);
            if (plate.isEmpty() || ball.isEmpty()) return;
            String m = slug(material);
            putShaped(
                    rows,
                    "clay/plate/" + m,
                    "clay/plate",
                    material,
                    List.of("R", "C"),
                    Map.of('R', rollingPin, 'C', exact(ball)),
                    'C',
                    plate);
            if (!curved.isEmpty()) {
                putShapeless(rows, "clay/bend/" + m, "clay/bend", material, List.of(exact(plate)), 0, curved);
                putShaped(
                        rows,
                        "clay/flatten/" + m,
                        "clay/flatten",
                        material,
                        List.of("R", "C"),
                        Map.of('R', rollingPin, 'C', exact(curved)),
                        'C',
                        plate);
            }
        });
    }

    private static void handForms(Map<String, Entry> rows, GTMaterial material) {
        String m = slug(material);
        ItemStack plate = mat("plate", material);
        if (material.has(MaterialProperty.WOOD)) {
            ItemStack head = mat("toolHeadHammer", material);
            if (!head.isEmpty() && !plate.isEmpty()) {
                putShaped(
                        rows,
                        "craft/wooden_hammer_head/" + m,
                        "craft/wooden_hammer_head",
                        material,
                        List.of("PP ", "PPg", "PPv"),
                        Map.of('P', form("plate", material, plate), 'g', HAND_DRILL, 'v', SAW_OR_AXE),
                        'P',
                        head);
            }
        }

        ItemStack rotor = mat("rotor", material);
        ItemStack curved = mat("plateCurved", material);
        ItemStack rotorRing = mat("ring", material);
        ItemStack rotorScrew = mat("screw", material);
        if (material.has(MaterialProperty.SMITHABLE)
                && !rotor.isEmpty()
                && !curved.isEmpty()
                && !rotorRing.isEmpty()
                && !rotorScrew.isEmpty()) {
            putShaped(
                    rows,
                    "craft/rotor/" + m,
                    "craft/rotor",
                    material,
                    List.of("YhY", "TXf", "YdY"),
                    Map.of(
                            'Y',
                            form("plateCurved", material, curved),
                            'X',
                            form("ring", material, rotorRing),
                            'h',
                            HAMMER,
                            'f',
                            FILE,
                            'd',
                            SCREWDRIVER,
                            'T',
                            form("screw", material, rotorScrew)),
                    'Y',
                    copy(rotor, 1));
        }

        ItemStack stick = mat("stick", material);
        ItemStack stickLong = mat("stickLong", material);
        ItemStack gem = mat("gem", material);

        ItemStack gear = mat("gearGt", material);
        if (material.has(MaterialProperty.SMITHABLE) && !gear.isEmpty() && !plate.isEmpty() && !stick.isEmpty()) {
            putShaped(
                    rows,
                    "craft/gear/" + m,
                    "craft/gear",
                    material,
                    List.of("XYX", "YwY", "XYX"),
                    Map.of('X', form("stick", material, stick), 'Y', form("plate", material, plate), 'w', WRENCH),
                    'Y',
                    copy(gear, 1));
        }

        if (material.has(MaterialProperty.STONE)
                && !gear.isEmpty()
                && !material.getName().equals("Stone")
                && !material.getName().equals("Bedrock")) {
            ItemStack stone = StoneAndToolSurvivalRecipes.smoothStoneBlocks().get(material);
            if (stone != null && !stone.isEmpty()) {
                ItemStack rock = mat("rockGt", material);
                if (!rock.isEmpty()) {
                    putShaped(
                            rows,
                            "craft/gear_stone_rock/" + m,
                            "craft/gear_stone_rock",
                            material,
                            List.of("XYX", "YfY", "XYX"),
                            Map.of('X', form("rockGt", material, rock), 'Y', exact(stone), 'f', FILE),
                            'X',
                            copy(gear, 1));
                }
                if (!stick.isEmpty()) {
                    putShaped(
                            rows,
                            "craft/gear_stone_stick/" + m,
                            "craft/gear_stone_stick",
                            material,
                            List.of("XYX", "YfY", "XYX"),
                            Map.of('X', form("stick", material, stick), 'Y', exact(stone), 'f', FILE),
                            'X',
                            copy(gear, 1));
                }
            }
        }

        ItemStack bolt = mat("bolt", material);
        if (!material.has(MaterialProperty.WOOD) && !bolt.isEmpty() && !stick.isEmpty()) {
            putShaped(
                    rows,
                    "craft/bolt/" + m,
                    "craft/bolt",
                    material,
                    List.of("s ", " S"),
                    Map.of('s', SAW, 'S', form("stick", material, stick)),
                    'S',
                    copy(bolt, 2));
        }

        ItemStack ring = mat("ring", material);
        if (!ring.isEmpty() && !gem.isEmpty()) {
            putShaped(
                    rows,
                    "craft/ring/" + m,
                    "craft/ring",
                    material,
                    List.of("f ", " X"),
                    Map.of('f', FILE, 'X', form("gem", material, gem)),
                    'X',
                    copy(ring, 1));
        }
        ItemStack chunk = mat("chunkGt", material);
        ItemStack round = mat("round", material);
        if (!round.isEmpty() && !chunk.isEmpty()) {
            putShaped(
                    rows,
                    "craft/round/" + m,
                    "craft/round",
                    material,
                    List.of("f ", " X"),
                    Map.of('f', FILE, 'X', form("chunkGt", material, chunk)),
                    'X',
                    copy(round, 1));
        }
        ItemStack foil = mat("foil", material);
        ItemStack wireFine = mat("wireFine", material);
        if (!wireFine.isEmpty() && !foil.isEmpty()) {
            putShaped(
                    rows,
                    "craft/wire_fine/" + m,
                    "craft/wire_fine",
                    material,
                    List.of("Xx"),
                    Map.of('X', form("foil", material, foil), 'x', WIRE_CUTTER),
                    'X',
                    copy(wireFine, 1));
        }

        ItemStack plateTiny = mat("plateTiny", material);
        if (!plateTiny.isEmpty()
                && !plate.isEmpty()
                && !material.getName().equals("Paper")
                && !material.has(MaterialProperty.WOOD)) {
            putShaped(
                    rows,
                    "craft/plate_tiny/" + m,
                    "craft/plate_tiny",
                    material,
                    List.of("s ", " P"),
                    Map.of('s', SAW, 'P', form("plate", material, plate)),
                    'P',
                    copy(plateTiny, 8));
        }

        ItemStack plateGem = mat("plateGem", material);
        ItemStack plateGemTiny = mat("plateGemTiny", material);
        if (!plateGem.isEmpty()) {
            if (!plateGemTiny.isEmpty()) {
                putShaped(
                        rows,
                        "craft/plate_gem_tiny/" + m,
                        "craft/plate_gem_tiny",
                        material,
                        List.of("s ", " C"),
                        Map.of('s', SAW, 'C', form("plateGem", material, plateGem)),
                        'C',
                        copy(plateGemTiny, 8));
            }
            gemPlate(rows, material, "gemChipped", 2, plateGemTiny);
            gemPlate(rows, material, "gemFlawed", 4, plateGemTiny);
            gemPlate(rows, material, "gem", 8, plateGemTiny);
            gemPlate(rows, material, "gemFlawless", 1, plateGem);
            gemPlate(rows, material, "gemExquisite", 3, plateGem);
            gemPlate(rows, material, "gemLegendary", 7, plateGem);
            gemPlate(rows, material, "bouleGt", 3, plateGem);
        }

        gemStick(rows, material, "stick_long", "gemFlawless", 1, stickLong, List.of("sf", " X"));
        gemStick(rows, material, "stick_long", "gemExquisite", 2, stickLong, List.of("sf", " X"));
        gemStick(rows, material, "stick_long", "gemLegendary", 4, stickLong, List.of("sf", " X"));
        if (!stick.isEmpty() && !stickLong.isEmpty()) {
            putShaped(
                    rows,
                    "craft/stick_long_from_long/" + m,
                    "craft/stick_long_from_long",
                    material,
                    List.of("s ", " X"),
                    Map.of('s', SAW, 'X', form("stickLong", material, stickLong)),
                    'X',
                    copy(stick, 2));
        }

        gemStick(rows, material, "stick", "gem", 1, stick, List.of("s ", "fX"));
        gemStick(rows, material, "stick", "gemFlawless", 2, stick, List.of("s ", "fX"));
        gemStick(rows, material, "stick", "gemExquisite", 4, stick, List.of("s ", "fX"));
        gemStick(rows, material, "stick", "gemLegendary", 8, stick, List.of("s ", "fX"));

        ItemStack lens = mat("lens", material);
        if (!lens.isEmpty() && !plateGem.isEmpty()) {
            putShaped(
                    rows,
                    "craft/lens/" + m,
                    "craft/lens",
                    material,
                    List.of("X ", " f"),
                    Map.of('X', form("plateGem", material, plateGem), 'f', FILE),
                    'X',
                    copy(lens, 1));
        }
        ItemStack arrowHead = mat("toolHeadArrow", material);
        if (!arrowHead.isEmpty()) {
            ItemStack chips = mat("gemChipped", material);
            if (!chips.isEmpty()) {
                putShaped(
                        rows,
                        "craft/arrow_head_chipped/" + m,
                        "craft/arrow_head_chipped",
                        material,
                        List.of("X ", " f"),
                        Map.of('X', form("gemChipped", material, chips), 'f', FILE),
                        'X',
                        copy(arrowHead, 2));
            }
            ItemStack arrowRock = mat("rockGt", material);
            if (material.has(MaterialProperty.STONE) && !arrowRock.isEmpty()) {
                putShaped(
                        rows,
                        "craft/arrow_head_rock/" + m,
                        "craft/arrow_head_rock",
                        material,
                        List.of("X ", " f"),
                        Map.of('X', form("rockGt", material, arrowRock), 'f', FILE),
                        'X',
                        copy(arrowHead, 8));
            }
        }

        ItemStack wheels = mat("minecartWheels", material);
        if (!wheels.isEmpty() && !ring.isEmpty() && !stick.isEmpty()) {
            putShaped(
                    rows,
                    "craft/minecart_wheels/" + m,
                    "craft/minecart_wheels",
                    material,
                    List.of(" h ", "XSX", " w "),
                    Map.of(
                            'X',
                            form("ring", material, ring),
                            'S',
                            form("stick", material, stick),
                            'h',
                            HAMMER,
                            'w',
                            WRENCH),
                    'X',
                    copy(wheels, 1));
        }
    }

    private static void shapeless(Map<String, Entry> rows, GTMaterial material, @Nullable GTMaterial empty) {
        if (empty == null) return;
        String m = slug(material);
        ItemStack arrowHead = mat("toolHeadArrow", material);

        ItemStack woodShaft = mat("arrowGtWood", empty);
        ItemStack woodArrow = mat("arrowGtWood", material);
        if (!arrowHead.isEmpty() && !woodShaft.isEmpty() && !woodArrow.isEmpty()) {
            putShapeless(
                    rows,
                    "shapeless/arrow_wood/" + m,
                    "shapeless/arrow_wood",
                    material,
                    List.of(form("toolHeadArrow", material, arrowHead), exact(woodShaft)),
                    0,
                    copy(woodArrow, 1));
        }
        ItemStack plasticShaft = mat("arrowGtPlastic", empty);
        ItemStack plasticArrow = mat("arrowGtPlastic", material);
        if (!arrowHead.isEmpty() && !plasticShaft.isEmpty() && !plasticArrow.isEmpty()) {
            putShapeless(
                    rows,
                    "shapeless/arrow_plastic/" + m,
                    "shapeless/arrow_plastic",
                    material,
                    List.of(form("toolHeadArrow", material, arrowHead), exact(plasticShaft)),
                    0,
                    copy(plasticArrow, 1));
        }

        ItemStack rawUniversalSpade = mat("toolHeadRawUniversalSpade", material);
        if (!coated(material) && !rawUniversalSpade.isEmpty()) {
            for (String source : List.of("toolHeadShovel", "toolHeadSpade")) {
                ItemStack head = mat(source, material);
                if (head.isEmpty()) continue;
                String snake = MaterialPrefix.camelToSnake(source);
                putShapeless(
                        rows,
                        "shapeless/raw_universal_spade/" + snake + "/" + m,
                        "shapeless/raw_universal_spade/" + snake,
                        material,
                        List.of(form(source, material, head), FILE, SAW),
                        0,
                        copy(rawUniversalSpade, 1));
            }
        }

        ItemStack constructionPickaxe = mat("toolHeadConstructionPickaxe", material);
        ItemStack rawPickaxe = mat("toolHeadRawPickaxe", material);
        if (!coated(material) && !constructionPickaxe.isEmpty() && !rawPickaxe.isEmpty()) {
            putShapeless(
                    rows,
                    "shapeless/construction_pickaxe/" + m,
                    "shapeless/construction_pickaxe",
                    material,
                    List.of(form("toolHeadRawPickaxe", material, rawPickaxe), FILE, HAMMER),
                    0,
                    copy(constructionPickaxe, 1));
        }

        ItemStack gemHead = mat("toolHeadPickaxeGem", material);
        ItemStack flawedGem = mat("gemFlawed", material);
        if (!gemHead.isEmpty() && !flawedGem.isEmpty()) {
            SlotMatcher flawedSlot = form("gemFlawed", material, flawedGem);
            ItemStack emptyGemHead = mat("toolHeadPickaxeGem", empty);
            putShapeless(
                    rows,
                    "shapeless/gem_pickaxe/raw/" + m,
                    "shapeless/gem_pickaxe/raw",
                    material,
                    List.of(
                            flawedSlot,
                            flawedSlot,
                            new SlotMatcher.Tag(ANY_IRON_RAW_PICKAXE_HEAD, null),
                            FILE,
                            HAMMER,
                            SAW),
                    0,
                    copy(gemHead, 1));
            putShapeless(
                    rows,
                    "shapeless/gem_pickaxe/finished/" + m,
                    "shapeless/gem_pickaxe/finished",
                    material,
                    List.of(
                            flawedSlot,
                            flawedSlot,
                            new SlotMatcher.Tag(ANY_IRON_PICKAXE_HEAD, null),
                            FILE,
                            HAMMER,
                            SAW),
                    0,
                    copy(gemHead, 1));
            if (!emptyGemHead.isEmpty()) {
                putShapeless(
                        rows,
                        "shapeless/gem_pickaxe/empty/" + m,
                        "shapeless/gem_pickaxe/empty",
                        material,
                        List.of(exact(emptyGemHead), flawedSlot, flawedSlot, FILE, HAMMER, SAW),
                        1,
                        copy(gemHead, 1));
            }
        }
    }

    private static void cables(Map<String, Entry> rows) {
        var wires = new HashMap<String, Map<Integer, ElectricWireBlock>>();
        for (var entry : GTWires.allWires()) {
            ElectricWireBlock wire = entry.get();
            wires.computeIfAbsent(wire.spec().id(), ignored -> new HashMap<>())
                    .put(wire.spec().size(), wire);
        }
        var rubberSlot = new SlotMatcher.Tag(ANY_RUBBER_PLATE, null);
        for (var entry : GTWires.allCables()) {
            ElectricWireBlock cable = entry.get();
            int size = cable.spec().size();
            if (size != 1 && size != 2) continue;
            GTMaterial material = cable.spec().material();
            if (material.has(MaterialProperty.ANTIMATTER)) continue;
            var family = wires.get(cable.spec().id());
            ElectricWireBlock wire = family == null ? null : family.get(size);
            if (wire == null) continue;
            putShapeless(
                    rows,
                    "shapeless/cable/" + size + "/" + slug(material),
                    "shapeless/cable_" + size,
                    material,
                    List.of(new SlotMatcher.ExactItem(wire.asItem()), rubberSlot),
                    0,
                    new ItemStack(cable));
        }
    }

    private static void signalWires(Map<String, Entry> rows) {
        var rubberSlot = new SlotMatcher.Tag(ANY_RUBBER_PLATE, null);
        for (var entry : GTSignalWires.all()) {
            var wire = entry.get();
            if (wire.insulated()) continue;
            GTMaterial material = wire.material();
            ItemStack plate = mat("plate", material);
            if (plate.isEmpty()) continue;
            String m = slug(material);
            putShaped(
                    rows,
                    "craft/signal_wire/" + m,
                    "craft/signal_wire",
                    material,
                    List.of("Px"),
                    Map.of('P', form("plate", material, plate), 'x', WIRE_CUTTER),
                    'P',
                    new ItemStack(wire));
            Item cable = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                    "gt6ce", BuiltInRegistries.BLOCK.getKey(wire).getPath().replace("wire_01_", "cable_01_")));
            if (cable != Items.AIR) {
                putShapeless(
                        rows,
                        "shapeless/signal_cable/" + m,
                        "shapeless/signal_cable",
                        material,
                        List.of(new SlotMatcher.ExactItem(wire.asItem()), rubberSlot),
                        0,
                        new ItemStack(cable));
            }
        }
    }

    private static boolean coated(GTMaterial material) {
        return MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.COATED);
    }

    private static void smallGear(Map<String, Entry> rows, GTMaterial material) {
        if (material.has(MaterialProperty.WOOD)) return;
        ItemStack plate = mat("plate", material);
        ItemStack gear = mat("gearGtSmall", material);
        if (plate.isEmpty() || gear.isEmpty()) return;
        boolean stone = material.has(MaterialProperty.STONE);
        putShaped(
                rows,
                "craft/gear_small/" + slug(material),
                stone ? "craft/gear_small_stone" : "craft/gear_small",
                material,
                List.of("P ", stone ? " f" : " h"),
                Map.of('P', form("plate", material, plate), stone ? 'f' : 'h', stone ? FILE : HAMMER),
                'P',
                copy(gear, 1));
    }

    private static void gemPlate(
            Map<String, Entry> rows, GTMaterial material, String gemPrefix, int count, ItemStack output) {
        ItemStack input = mat(gemPrefix, material);
        if (output.isEmpty() || input.isEmpty()) return;
        String lower = gemPrefix.toLowerCase(Locale.ROOT);
        putShaped(
                rows,
                "craft/plate_gem/" + lower + "/" + slug(material),
                "craft/plate_gem/" + lower,
                material,
                List.of("s ", " X"),
                Map.of('s', SAW, 'X', form(gemPrefix, material, input)),
                'X',
                copy(output, count));
    }

    private static void gemStick(
            Map<String, Entry> rows,
            GTMaterial material,
            String idPrefix,
            String gemPrefix,
            int count,
            ItemStack output,
            List<String> pattern) {
        ItemStack input = mat(gemPrefix, material);
        if (output.isEmpty() || input.isEmpty()) return;
        String lower = gemPrefix.toLowerCase(Locale.ROOT);
        putShaped(
                rows,
                "craft/" + idPrefix + "/" + lower + "/" + slug(material),
                "craft/" + idPrefix + "/" + lower,
                material,
                pattern,
                Map.of('s', SAW, 'f', FILE, 'X', form(gemPrefix, material, input)),
                'X',
                copy(output, count));
    }

    private static void rocks(Map<String, Entry> rows, @Nullable GTMaterial material, ItemStack output) {
        if (material == null || !material.isValid() || output.isEmpty()) return;
        ItemStack rock = mat("rockGt", material);
        if (rock.isEmpty()) return;
        putShaped(
                rows,
                "rocks/" + slug(material),
                "rocks",
                material,
                List.of("XX", "XX"),
                Map.of('X', form("rock_gt", material, rock)),
                'X',
                output);
    }

    private static ItemStack mat(String prefix, GTMaterial material) {
        var registered = PrefixRegistry.byName(prefix);
        return registered == null ? ItemStack.EMPTY : GTItems.getStack(registered, material, 1);
    }

    private static ItemStack copy(ItemStack stack, int count) {
        ItemStack result = stack.copy();
        result.setCount(count);
        return result;
    }

    private static String slug(GTMaterial material) {
        return material.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    private static SlotMatcher.ExactItem exact(ItemStack stack) {
        return new SlotMatcher.ExactItem(stack.getItem());
    }

    private static SlotMatcher.Tag form(String prefix, GTMaterial material, ItemStack representative) {
        ResourceLocation tagId = ResourceLocation.parse(
                MaterialEquivalence.canonicalRecipeTag(prefix, MaterialEquivalence.materialName(material)));
        return new SlotMatcher.Tag(ItemTags.create(tagId), representative.getItem());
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
            throw new IllegalStateException("Invalid shaped hand-material pattern for " + path);
        }
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("hand_material/" + path),
                        path,
                        templateId,
                        material,
                        true,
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
            GTMaterial material,
            List<SlotMatcher> slots,
            int anchorIndex,
            ItemStack output) {
        boolean hasTool = false;
        for (SlotMatcher slot : slots) {
            if (slot instanceof SlotMatcher.Tool) {
                hasTool = true;
                break;
            }
        }
        putEntry(
                rows,
                new Entry(
                        Mc.gregtechId("hand_material/" + path),
                        path,
                        templateId,
                        material,
                        false,
                        0,
                        0,
                        slots,
                        slots.size(),
                        anchorIndex,
                        hasTool,
                        output));
    }

    static void putEntry(Map<String, Entry> rows, Entry entry) {
        Entry previous = rows.putIfAbsent(entry.path(), entry);
        if (previous != null) {
            throw new IllegalStateException("Duplicate hand_material rule path: " + entry.path());
        }
    }
}

package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.behavior.BehaviorLighter;
import gregtech.content.tool.CraftingToolDefinitions;
import gregtech.content.tool.ElectricToolWear;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolHelper;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** GT6 crafting-only identities. World/tool-click dispatch remains with real hand tools. */
public final class CraftingTools {
    private record CacheKey(ItemMaterialRegistry.CompositionState state, boolean tagsBound) {}

    private record Cache(CacheKey key, Map<String, Ingredient> forgeToolTags, Map<Item, Ingredient> singleToolItems) {}

    private static volatile Cache cache;

    private CraftingTools() {}

    /** Clears cached expanded tool ingredients before a reload or recipe publication cycle. */
    public static void clearCache() {
        synchronized (CraftingTools.class) {
            cache = null;
        }
        gregtech.content.tool.ElectricToolAssembly.clearDisplayTemplates();
    }

    private static CacheKey currentCacheKey() {
        return new CacheKey(ItemMaterialRegistry.compositionState(), Mc.itemTagsBound());
    }

    private static Cache currentCache() {
        var key = currentCacheKey();
        var current = cache;
        if (current != null && current.key().equals(key)) return current;
        synchronized (CraftingTools.class) {
            key = currentCacheKey();
            current = cache;
            if (current == null || !current.key().equals(key)) {
                current = new Cache(key, new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
                cache = current;
            }
            return current;
        }
    }

    private static String id(ItemStack stack) {
        var id = Mc.itemId(stack.getItem());
        return id != null && id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE) ? id.getPath() : "";
    }

    public static boolean matches(ItemStack stack, gregtech.engine.tool.GTToolType kind) {
        return CraftingToolDefinitions.matches(id(stack), kind.id())
                || gregtech.engine.tool.GTToolHelper.matchesTool(stack, kind);
    }

    public static boolean infinite(ItemStack stack) {
        return CraftingToolDefinitions.infinite(id(stack));
    }

    private static String forgeToolKind(ResourceLocation tagId) {
        return "forge".equals(tagId.getNamespace()) && tagId.getPath().startsWith("tools/")
                ? tagId.getPath().substring("tools/".length())
                : null;
    }

    private static boolean isGtToolItemId(ResourceLocation id) {
        return id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                && id.getPath().startsWith("tool_");
    }

    private static boolean isGtItem(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return key != null && key.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE);
    }

    public static Ingredient expand(Ingredient ingredient) {
        if (ingredient == null || ingredient == Ingredient.EMPTY) return ingredient;
        var kind = CraftingRecipeCompat.inspectPlainIngredient(ingredient, CraftingTools::isGtToolItemId);
        if (kind instanceof CraftingRecipeCompat.PlainIngredientKind.SingleTag singleTag) {
            String toolTag = forgeToolKind(singleTag.tagId());
            return toolTag != null ? expandForgeToolTag(ingredient, toolTag) : ingredient;
        }
        if (kind instanceof CraftingRecipeCompat.PlainIngredientKind.Items items) {
            return expandToolItemIngredient(ingredient, items.singleValue());
        }
        return ingredient;
    }

    /**
     * GT6 recipes consume GT tools through their own wear rules. Other mods' tools carrying the
     * same forge identity would be matched and then consumed by vanilla, so expand tool tags to
     * GT items only; machine interaction keeps the full forge tag.
     */
    private static Ingredient expandForgeToolTag(Ingredient ingredient, String toolTag) {
        var forgeToolTags = currentCache().forgeToolTags();
        var cached = forgeToolTags.get(toolTag);
        if (cached != null) return cached;
        var stacks = new ArrayList<ItemStack>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "tools/" + toolTag)))) {
            var item = holder.value();
            if (isGtItem(item)) stacks.add(new ItemStack(item));
        }
        if (stacks.isEmpty()) return ingredient;
        var expanded = Ingredient.of(stacks.stream());
        var raced = forgeToolTags.putIfAbsent(toolTag, expanded);
        return raced != null ? raced : expanded;
    }

    private static Ingredient expandToolItemIngredient(Ingredient ingredient, boolean singleValue) {
        var singleToolItems = currentCache().singleToolItems();
        var items = ingredient.getItems();
        if (singleValue
                && items.length == 1
                && items[0].getCount() == 1
                && items[0].getItem() instanceof GTToolItem tool
                && !StackData.hasAnyData(items[0])
                && !items[0].isDamaged()) {
            var cached = singleToolItems.get(tool);
            if (cached != null) return cached;
            var expanded = buildExpandedTools(
                    new ItemStack[] {new ItemStack(tool)},
                    Set.of(tool.toolType().id()));
            var raced = singleToolItems.putIfAbsent(tool, expanded);
            return raced != null ? raced : expanded;
        }
        var kinds = new HashSet<String>();
        for (var stack : items) {
            if (stack.getItem() instanceof GTToolItem tool)
                kinds.add(tool.toolType().id());
        }
        if (kinds.isEmpty()) return ingredient;
        return buildExpandedTools(items, kinds);
    }

    private static Ingredient buildExpandedTools(ItemStack[] baseItems, Set<String> kinds) {
        var stacks = new ArrayList<ItemStack>(Arrays.asList(baseItems));
        for (var kind : kinds) {
            var tag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "tools/" + kind));
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
                var item = holder.value();
                if (isGtItem(item) && stacks.stream().noneMatch(s -> s.is(item))) stacks.add(new ItemStack(item));
            }
        }
        for (var tool : CraftingToolDefinitions.ALL) {
            if (tool.kinds().stream().noneMatch(kinds::contains)) continue;
            for (String name : List.of(tool.tip(), tool.token())) {
                var item = Mc.item(ResourceLocation.fromNamespaceAndPath("gt6ce", name));
                if (item == null || item == Items.AIR) throw new IllegalStateException("Missing crafting tool " + name);
                if (stacks.stream().noneMatch(s -> s.is(item))) stacks.add(new ItemStack(item));
            }
        }
        // Network ingredients are already expanded. Keep re-expansion idempotent for every tool family.
        for (var holder : gregtech.content.registry.GTToolItems.all().values()) {
            if (holder.get() instanceof gregtech.content.item.PocketToolItem pocket
                    && kinds.contains(pocket.activeType().id())
                    && stacks.stream().noneMatch(s -> s.is(pocket))) {
                stacks.add(new ItemStack(pocket));
            }
        }
        for (var spec : gregtech.content.tool.ElectricToolCatalog.ALL) {
            var item = gregtech.content.registry.GTElectricItems.get(spec.id());
            var assembly = gregtech.content.tool.ElectricToolAssembly.byId(spec.id());
            var battery = assembly.defaultBattery();
            var steel = gregtech.content.material.Materials.Steel;
            var sample = assembly.supportsMaterial(steel) ? item.assembledCharged(steel, battery) : item.emptyChassis();
            var active = item.interactionType(sample);
            if (active != null
                    && kinds.contains(active.id())
                    && stacks.stream().noneMatch(s -> s.is(item) && !item.monkeyWrenchMode(s))) {
                stacks.add(sample);
            }
            if ("Wrench".equals(item.toolName())
                    && kinds.contains(gregtech.engine.tool.GTToolType.MONKEY_WRENCH.id())
                    && assembly.supportsMaterial(steel)
                    && stacks.stream().noneMatch(s -> s.is(item) && item.monkeyWrenchMode(s))) {
                var monkey = item.assembledCharged(steel, battery);
                gregtech.bridge.stack.StackData.putBoolean(monkey, "gt.monkey_wrench", true);
                stacks.add(monkey);
            }
        }
        boolean hasElectric =
                stacks.stream().anyMatch(s -> s.getItem() instanceof gregtech.content.item.ElectricToolItem);
        return hasElectric ? CraftingToolIngredient.of(stacks) : Ingredient.of(stacks.stream());
    }

    /**
     * Normalizes an expanded crafting-tool candidate stack for recipe viewers so manual, pocket,
     * and electric tools carry valid stats/charge rather than uninitialized bare items.
     */
    public static ItemStack displayStackFor(ItemStack candidate) {
        if (candidate == null || candidate.isEmpty()) return ItemStack.EMPTY;
        if (candidate.getItem() instanceof GTToolItem && !gregtech.engine.tool.GTToolHelper.isUsable(candidate)) {
            return displayStackFor(candidate.getItem());
        }
        if (candidate.getItem() instanceof gregtech.content.item.ElectricToolItem electric
                && !electric.hasHead(candidate)) {
            return displayStackFor(electric);
        }
        return candidate.copy();
    }

    /**
     * Builds a usable display/crafting stack for an expanded GT tool item so manual, pocket, and
     * electric tools carry valid stats/charge rather than uninitialized bare items.
     */
    public static ItemStack displayStackFor(Item item) {
        if (item instanceof gregtech.content.item.PocketToolItem pocket) {
            var head = gregtech.content.material.Materials.Steel;
            var handle = gregtech.engine.material.GTMaterialRegistry.get("Blue");
            if (head != null && head.isValid()) {
                var created =
                        GTToolItem.create(pocket.toolType(), head, handle != null && handle.isValid() ? handle : head);
                if (!created.isEmpty()) return created;
            }
            var displayed = gregtech.engine.tool.GTToolHelper.displayTool(pocket.toolType());
            return displayed.is(item) ? displayed : new ItemStack(item);
        }
        if (item instanceof GTToolItem tool) {
            var displayed = gregtech.engine.tool.GTToolHelper.displayTool(tool.toolType());
            return displayed.is(item) ? displayed : new ItemStack(item);
        }
        if (item instanceof gregtech.content.item.ElectricToolItem electric) {
            var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(electric);
            if (assembly != null && assembly.supportsMaterial(gregtech.content.material.Materials.Steel)) {
                return electric.assembledCharged(gregtech.content.material.Materials.Steel, assembly.defaultBattery());
            }
            return electric.emptyChassis();
        }
        return new ItemStack(item);
    }

    /**
     * Applies GT manual/electric crafting-tool wear to {@code remaining} at {@code slot} when
     * {@code original} is an electric tool or a GT crafting tool with positive craft damage; leaves
     * {@code remaining} untouched for non-tool slots so caller-managed remainders stay intact.
     */
    public static void applyCraftingToolRemainder(NonNullList<ItemStack> remaining, int slot, ItemStack original) {
        if (original.getItem() instanceof ElectricToolItem electric) {
            ItemStack copy = original.copyWithCount(1);
            electric.consumeInteractionEnergy(copy, ElectricToolWear.craftEnergy(electric), null);
            if (ElectricToolWear.broken(electric, copy)) {
                copy = electric.normalizedHeadless(copy);
            }
            remaining.set(slot, copy);
            return;
        }
        int cost = GTToolHelper.craftDamage(original);
        if (cost <= 0) return;
        ItemStack copy = original.copyWithCount(1);
        long damage = (long) copy.getDamageValue() + cost;
        if (damage >= copy.getMaxDamage()) {
            remaining.set(slot, ItemStack.EMPTY);
        } else {
            copy.setDamageValue((int) damage);
            remaining.set(slot, copy);
        }
    }

    /**
     * True when every non-empty GT manual/electric tool or lighter in {@code grid} is usable for
     * crafting (initialized durability, sufficient electric charge, and lighter craft eligibility).
     */
    public static boolean allToolsUsable(CraftingGridView grid) {
        for (int slot = 0; slot < grid.size(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            if (!BehaviorLighter.usableForCrafting(stack)) return false;
            if (stack.getItem() instanceof GTToolItem && !GTToolHelper.isUsable(stack)) return false;
            if (stack.getItem() instanceof ElectricToolItem electric && !electric.canInteract(stack)) return false;
        }
        return true;
    }

    /** Applies GT manual/electric crafting-tool wear across every slot in {@code grid}. */
    public static void applyCraftingToolRemainders(CraftingGridView grid, NonNullList<ItemStack> remaining) {
        for (int slot = 0; slot < grid.size(); slot++) {
            applyCraftingToolRemainder(remaining, slot, grid.getItem(slot));
        }
    }
}

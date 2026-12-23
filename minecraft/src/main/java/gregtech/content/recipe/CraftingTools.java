package gregtech.content.recipe;

import gregtech.content.item.GTToolItem;
import gregtech.content.tool.CraftingToolDefinitions;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.stack.StackData;
import gregtech.platform.Mc;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/** GT6 crafting-only identities. World/tool-click dispatch remains with real hand tools. */
public final class CraftingTools {
    private record CacheKey(ItemMaterialRegistry.CompositionState state, boolean tagsBound) {}

    private record Cache(
            CacheKey key,
            Map<String, Ingredient> forgeToolTags,
            Map<Item, Ingredient> singleToolItems) {}

    private static volatile Cache cache;

    private CraftingTools() {}

    /** Clears cached expanded tool ingredients before a reload or recipe publication cycle. */
    public static void clearCache() {
        synchronized (CraftingTools.class) {
            cache = null;
        }
    }

    private static CacheKey currentCacheKey() {
        return new CacheKey(
                ItemMaterialRegistry.compositionState(),
                BuiltInRegistries.ITEM.getTagNames().findAny().isPresent());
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

//? if >=1.21.1 {
    /*private static Ingredient.@Nullable Value[] vanillaValues(Ingredient ingredient) {
        return ingredient.isCustom() ? null : ingredient.getValues();
    }

    private static @Nullable ResourceLocation tagLocation(Ingredient.TagValue value) {
        return value.tag().location();
    }

    private static Ingredient expandFallback(Ingredient ingredient) {
        return ingredient;
    }
*///?} else {
    private static Ingredient.@Nullable Value[] vanillaValues(Ingredient ingredient) {
        if (ingredient.getClass() != Ingredient.class || ingredient.isEmpty()) return null;
        return ingredient instanceof gregtech.mixin.IngredientValuesAccessor accessor
                ? accessor.gt6ce$values()
                : null;
    }

    private static @Nullable ResourceLocation tagLocation(Ingredient.TagValue value) {
        return value instanceof gregtech.mixin.IngredientTagValueAccessor accessor
                ? accessor.gt6ce$tag().location()
                : null;
    }

    private static Ingredient expandFallback(Ingredient ingredient) {
        if (ingredient.getClass() != Ingredient.class || ingredient.isEmpty()) return ingredient;
        var json = ingredient.toJson();
        String toolTag = forgeToolKind(json);
        if (toolTag != null) return expandForgeToolTag(ingredient, toolTag);
        if (!hasToolItem(json)) return ingredient;
        return expandToolItemIngredient(ingredient, !json.isJsonArray());
    }

    private static boolean hasToolItem(com.google.gson.JsonElement json) {
        if (json.isJsonArray()) {
            for (var child : json.getAsJsonArray()) if (hasToolItem(child)) return true;
        } else if (json.isJsonObject()) {
            var object = json.getAsJsonObject();
            return object.has("item") && object.get("item").getAsString().startsWith("gt6ce:tool_");
        }
        return false;
    }

    /** The kind of a {@code forge:tools/<kind>} tag ingredient, or null for any other ingredient. */
    private static String forgeToolKind(com.google.gson.JsonElement json) {
        if (!json.isJsonObject()) return null;
        var object = json.getAsJsonObject();
        if (!object.has("tag")) return null;
        String tag = object.get("tag").getAsString();
        return tag.startsWith("forge:tools/") ? tag.substring("forge:tools/".length()) : null;
    }
//?}

    private static String forgeToolKind(ResourceLocation tagId) {
        return "forge".equals(tagId.getNamespace()) && tagId.getPath().startsWith("tools/")
                ? tagId.getPath().substring("tools/".length())
                : null;
    }

    private static boolean isGtToolItem(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return key != null
                && key.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                && key.getPath().startsWith("tool_");
    }

    private static boolean isGtItem(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return key != null && key.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE);
    }

    public static Ingredient expand(Ingredient ingredient) {
        if (ingredient == null || ingredient == Ingredient.EMPTY) return ingredient;
        var values = vanillaValues(ingredient);
        if (values == null) return expandFallback(ingredient);
        if (values.length == 0) return ingredient;
        if (values.length == 1 && values[0] instanceof Ingredient.TagValue tagValue) {
            var tagId = tagLocation(tagValue);
            String toolTag = tagId != null ? forgeToolKind(tagId) : null;
            return toolTag != null ? expandForgeToolTag(ingredient, toolTag) : ingredient;
        }
        boolean hasToolItem = false;
        for (var value : values) {
            if (value instanceof Ingredient.ItemValue itemValue) {
                for (var stack : itemValue.getItems()) {
                    if (isGtToolItem(stack.getItem())) {
                        hasToolItem = true;
                        break;
                    }
                }
                if (hasToolItem) break;
            }
        }
        if (!hasToolItem) return ingredient;
        return expandToolItemIngredient(ingredient, values.length == 1);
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
            var expanded = buildExpandedTools(new ItemStack[] {new ItemStack(tool)}, Set.of(tool.toolType().id()));
            var raced = singleToolItems.putIfAbsent(tool, expanded);
            return raced != null ? raced : expanded;
        }
        var kinds = new HashSet<String>();
        for (var stack : items) {
            if (stack.getItem() instanceof GTToolItem tool) kinds.add(tool.toolType().id());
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
            var sample = assembly.supportsMaterial(steel)
                    ? item.assembledCharged(steel, battery)
                    : item.emptyChassis();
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
                gregtech.engine.stack.StackData.putBoolean(monkey, "gt.monkey_wrench", true);
                stacks.add(monkey);
            }
        }
        boolean hasElectric = stacks.stream()
                .anyMatch(s -> s.getItem() instanceof gregtech.content.item.ElectricToolItem);
        return hasElectric ? CraftingToolIngredient.of(stacks) : Ingredient.of(stacks.stream());
    }
}

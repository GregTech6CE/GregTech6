package gregtech.content.recipe;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import org.jetbrains.annotations.Nullable;

/**
 * Shared declarative slot matcher and slot-resolution helpers for template-backed dynamic crafting
 * rule catalogs (such as {@link OriginalHandCraftingRules} and {@link StoneCraftingRules}).
 */
public final class CraftingTemplateSlots {
    private CraftingTemplateSlots() {}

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

        /** Explicit multi-item union (e.g. material family forms or unbound alias fallback). */
        record Items(List<Item> items) implements SlotMatcher {
            public Items {
                items = List.copyOf(items);
            }
        }

        /** GT crafting tool slot resolved via {@link CraftingTools#expand(Ingredient)}. */
        record Tool(@Nullable String toolTag, @Nullable Item singleToolItem) implements SlotMatcher {
            public static Tool ofTag(String toolTag) {
                return new Tool(toolTag, null);
            }

            public static @Nullable Tool ofType(GTToolType type) {
                Item item = GTToolItems.get(type);
                return item == null || item == net.minecraft.world.item.Items.AIR ? null : new Tool(null, item);
            }
        }
    }

    /** Compiled shaped pattern layout extracted from ASCII rows and key mappings. */
    public record CompiledPattern(
            int width,
            int height,
            List<SlotMatcher> slots,
            int nonEmptyCount,
            int anchorSlotIndex,
            boolean hasToolSlot) {}

    /** Compiles an ASCII shaped pattern into flat row-major {@link SlotMatcher} slots. */
    public static CompiledPattern compileShapedPattern(
            List<String> pattern, Map<Character, SlotMatcher> keys, char anchorKey, String errorContext) {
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
            throw new IllegalStateException("Invalid shaped pattern for " + errorContext);
        }
        return new CompiledPattern(width, height, List.of(slots), nonEmpty, anchorIndex, hasTool);
    }

    /** Resolves a material form item stack into a declarative tag / alias / exact slot matcher. */
    public static @Nullable SlotMatcher formMatcher(ItemStack input) {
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

    /** Matches a cropped shaped grid region against {@code slots}, optionally allowing horizontal mirroring. */
    public static boolean matchesShaped(
            int width,
            int height,
            List<SlotMatcher> slots,
            boolean allowMirror,
            CraftingGridView grid,
            int minX,
            int minY,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {
        if (matchesShapedOrientation(width, height, slots, grid, minX, minY, false, toolIngredients)) {
            return true;
        }
        return allowMirror && matchesShapedOrientation(width, height, slots, grid, minX, minY, true, toolIngredients);
    }

    private static boolean matchesShapedOrientation(
            int width,
            int height,
            List<SlotMatcher> slots,
            CraftingGridView grid,
            int minX,
            int minY,
            boolean mirror,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {
        int gridWidth = grid.width();
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < width; dx++) {
                int sx = mirror ? width - 1 - dx : dx;
                SlotMatcher matcher = slots.get(sx + dy * width);
                ItemStack actual = grid.getItem((minX + dx) + (minY + dy) * gridWidth);
                if (matcher instanceof SlotMatcher.Empty) {
                    if (!actual.isEmpty()) return false;
                } else {
                    if (actual.isEmpty() || !matchesSlot(matcher, actual, toolIngredients)) return false;
                }
            }
        }
        return true;
    }

    /** Tests whether {@code stack} satisfies {@code matcher}. */
    public static boolean matchesSlot(
            SlotMatcher matcher, ItemStack stack, Map<SlotMatcher.Tool, Ingredient> toolIngredients) {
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
            Ingredient ingredient = toolIngredients.get(tool);
            if (ingredient == null) ingredient = resolveToolIngredient(tool);
            return ingredient.test(stack);
        }
        return false;
    }

    /**
     * Builds the aggregated per-slot native {@link Ingredient} list for a template group:
     * invariant slots preserve their exact/tag/tool ingredient, while varying slots aggregate all
     * candidate items across {@code entrySlots}.
     */
    public static NonNullList<Ingredient> buildTemplateIngredients(
            int slotCount,
            List<List<SlotMatcher>> entrySlots,
            boolean tagsBound,
            Map<SlotMatcher.Tool, Ingredient> toolIngredients) {
        NonNullList<Ingredient> result = NonNullList.withSize(slotCount, Ingredient.EMPTY);
        if (entrySlots.isEmpty()) return result;

        List<SlotMatcher> firstSlots = entrySlots.get(0);
        var tagCache = new HashMap<TagKey<Item>, Ingredient>();
        for (int slot = 0; slot < slotCount; slot++) {
            SlotMatcher firstMatcher = firstSlots.get(slot);
            boolean varying = false;
            for (int i = 1; i < entrySlots.size(); i++) {
                if (!Objects.equals(firstMatcher, entrySlots.get(i).get(slot))) {
                    varying = true;
                    break;
                }
            }
            if (!varying) {
                result.set(slot, matcherToIngredient(firstMatcher, toolIngredients, tagCache));
                continue;
            }
            var slotItems = new LinkedHashSet<Item>();
            for (List<SlotMatcher> slots : entrySlots) {
                SlotMatcher slotMatcher = slots.get(slot);
                List<Item> matched = resolveAnchorItems(slotMatcher);
                if (!matched.isEmpty()) {
                    slotItems.addAll(matched);
                } else if (!tagsBound) {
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

    /** Builds a transient vanilla {@link CraftingRecipe} for MaterialAtlas previews. */
    public static @Nullable CraftingRecipe displayRecipe(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            boolean shapeless,
            int width,
            int height,
            List<SlotMatcher> slots,
            ItemStack output,
            Map<SlotMatcher.Tool, Ingredient> toolCache,
            Map<TagKey<Item>, Ingredient> tagCache) {
        if (output.isEmpty()) return null;
        if (shapeless) {
            NonNullList<Ingredient> ingredients = NonNullList.createWithCapacity(slots.size());
            for (SlotMatcher matcher : slots) {
                Ingredient ingredient = matcherToIngredient(matcher, toolCache, tagCache);
                if (ingredient == Ingredient.EMPTY) return null;
                ingredients.add(ingredient);
            }
            if (ingredients.isEmpty()) return null;
            return RecipeLookupCompat.shapeless(id, group, category, output.copy(), ingredients);
        }
        int slotCount = width * height;
        NonNullList<Ingredient> ingredients = NonNullList.withSize(slotCount, Ingredient.EMPTY);
        boolean anyNonEmpty = false;
        for (int i = 0; i < slotCount; i++) {
            SlotMatcher matcher = slots.get(i);
            Ingredient ingredient = matcherToIngredient(matcher, toolCache, tagCache);
            if (ingredient == Ingredient.EMPTY && !(matcher instanceof SlotMatcher.Empty)) {
                return null;
            }
            if (ingredient != Ingredient.EMPTY) anyNonEmpty = true;
            ingredients.set(i, ingredient);
        }
        if (!anyNonEmpty) return null;
        return RecipeLookupCompat.shaped(id, group, category, width, height, ingredients, output.copy());
    }

    /** Converts a declarative {@link SlotMatcher} into a live vanilla/custom {@link Ingredient}. */
    public static Ingredient matcherToIngredient(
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

    /** Resolves concrete bound candidate items for anchor indexing or varying-slot aggregation. */
    public static List<Item> resolveAnchorItems(SlotMatcher anchor) {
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

    /** Resolves all currently bound non-air, non-barrier items in {@code tag}. */
    public static List<Item> boundTagItems(TagKey<Item> tag) {
        var items = new LinkedHashSet<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            Item item = holder.value();
            if (item != Items.AIR && item != Items.BARRIER) items.add(item);
        }
        return items.isEmpty() ? List.of() : List.copyOf(items);
    }

    /** Resolves a representative fallback item for unbound tag or union slots. */
    public static Item representativeItem(SlotMatcher matcher) {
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

    /** Expands a GT tool matcher into its catalytic {@link CraftingToolIngredient} (or plain ingredient). */
    public static Ingredient resolveToolIngredient(SlotMatcher.Tool tool) {
        Ingredient expanded = Ingredient.EMPTY;
        if (tool.singleToolItem() != null) {
            expanded = CraftingTools.expand(Ingredient.of(tool.singleToolItem()));
        } else if (tool.toolTag() != null) {
            var tag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "tools/" + tool.toolTag()));
            expanded = CraftingTools.expand(Ingredient.of(tag));
        }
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
}

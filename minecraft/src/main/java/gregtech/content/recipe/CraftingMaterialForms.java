package gregtech.content.recipe;

import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialUnification;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import org.jetbrains.annotations.Nullable;

/** Adapts shared material-form identities to the original hand conversions. */
public final class CraftingMaterialForms {
    private record IngredientPool(
            ItemMaterialRegistry.CompositionState state,
            boolean tagsBound,
            Map<ItemMaterialForm, List<Item>> aliases,
            Map<ItemMaterialForm, Ingredient> byForm) {}

    private static volatile IngredientPool ingredientPool;

    private CraftingMaterialForms() {}

    /** Single-input conversions whose output depends on which slot the input occupies. */
    public static boolean positionSensitive(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var form = ItemMaterialForms.form(stack);
        return form != null && POSITIONED_INPUTS.contains(form.prefix());
    }

    private static final Set<String> POSITIONED_INPUTS = OriginalFormConversions.FIXED.stream()
            .filter(OriginalFormConversions.Conversion::single)
            .map(OriginalFormConversions.Conversion::input)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    public static Ingredient ingredient(ItemStack input) {
        return ingredient(input, ItemMaterialForms.aliases());
    }

    static Ingredient ingredient(ItemStack input, Map<ItemMaterialForm, List<Item>> aliases) {
        var expected = ItemMaterialForms.plainForm(input);
        if (expected == null) return Ingredient.of(input);
        boolean tagsBound = BuiltInRegistries.ITEM.getTagNames().findAny().isPresent();
        var items = aliases.get(expected);
        if (items == null || items.isEmpty()) {
            return buildIngredient(input, expected, List.of(input.getItem()), tagsBound);
        }
        return poolFor(tagsBound, aliases)
                .computeIfAbsent(expected, form -> buildIngredient(input, form, items, tagsBound));
    }

    private static Map<ItemMaterialForm, Ingredient> poolFor(
            boolean tagsBound, Map<ItemMaterialForm, List<Item>> aliases) {
        var state = ItemMaterialRegistry.compositionState();
        var current = ingredientPool;
        if (current != null
                && current.state().equals(state)
                && current.tagsBound() == tagsBound
                && current.aliases() == aliases) {
            return current.byForm();
        }
        synchronized (CraftingMaterialForms.class) {
            state = ItemMaterialRegistry.compositionState();
            current = ingredientPool;
            if (current == null
                    || !current.state().equals(state)
                    || current.tagsBound() != tagsBound
                    || current.aliases() != aliases) {
                current = new IngredientPool(state, tagsBound, aliases, new ConcurrentHashMap<>());
                ingredientPool = current;
            }
            return current.byForm();
        }
    }

    private static Ingredient buildIngredient(
            ItemStack fallbackInput, ItemMaterialForm expected, List<Item> aliasItems, boolean tagsBound) {
        var explicitIds = new ArrayList<ResourceLocation>(aliasItems.size());
        for (var item : aliasItems) {
            // Runtime rebinding bypasses the JSON recipe rewrite. Do not reintroduce the
            // hidden GT copies through explicit alternatives after tags were unified.
            var canonical = MaterialUnification.canonical(new ItemStack(item));
            explicitIds.add(BuiltInRegistries.ITEM.getKey(canonical.getItem()));
        }
        String material = MaterialEquivalence.materialName(GTMaterialRegistry.get(expected.material()));
        ResourceLocation canonicalTag =
                ResourceLocation.parse(MaterialEquivalence.canonicalRecipeTag(expected.prefix(), material));
        var choice = resolveChoice(explicitIds, canonicalTag, tagsBound, CraftingMaterialForms::boundTagMembers);
        if (choice.tag() != null && choice.items().isEmpty()) {
            return Ingredient.of(ItemTags.create(choice.tag()));
        }
        if (choice.tag() != null) {
            var values = new ArrayList<Ingredient.Value>(choice.items().size() + 1);
            values.add(new Ingredient.TagValue(ItemTags.create(choice.tag())));
            for (var id : choice.items()) {
                var item = BuiltInRegistries.ITEM.get(id);
                if (item != Items.AIR) {
                    values.add(new Ingredient.ItemValue(new ItemStack(item)));
                }
            }
            return Ingredient.fromValues(values.stream());
        }
        var uniqueItems = new LinkedHashSet<Item>();
        for (var id : choice.items()) {
            var item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) uniqueItems.add(item);
        }
        if (uniqueItems.isEmpty()) return Ingredient.of(fallbackInput);
        return Ingredient.of(uniqueItems.stream().map(ItemStack::new).toArray(ItemStack[]::new));
    }

    /** Single authoritative tag (plus any explicit alias items not covered by that tag), or deduplicated items. */
    record IngredientChoice(@Nullable ResourceLocation tag, List<ResourceLocation> items) {}

    /**
     * Resolves a material form ingredient to {@code canonicalTag} without mixing overlapping
     * namespace tags. Any explicit alias item absent from the bound tag is preserved; when the
     * canonical tag has no bound members (e.g., an external-only form), falls back to the
     * deduplicated explicit alias items.
     */
    static IngredientChoice resolveChoice(
            List<ResourceLocation> explicitItems,
            ResourceLocation canonicalTag,
            boolean tagsBound,
            Function<ResourceLocation, Set<ResourceLocation>> tagMembers) {
        if (!tagsBound) {
            return new IngredientChoice(canonicalTag, List.of());
        }
        var memberSet = tagMembers.apply(canonicalTag);
        if (!memberSet.isEmpty()) {
            var uncovered = new LinkedHashSet<ResourceLocation>();
            for (var id : explicitItems) {
                if (!memberSet.contains(id)) uncovered.add(id);
            }
            return new IngredientChoice(canonicalTag, List.copyOf(uncovered));
        }
        return new IngredientChoice(null, List.copyOf(new LinkedHashSet<>(explicitItems)));
    }

    private static Set<ResourceLocation> boundTagMembers(ResourceLocation tagId) {
        var members = new HashSet<ResourceLocation>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.create(tagId))) {
            members.add(BuiltInRegistries.ITEM.getKey(holder.value()));
        }
        return members;
    }
    /** Form of the ingredient's first candidate without expanding its tags into item stacks. */
    private static ItemMaterialForm ingredientForm(Ingredient ingredient) {
//? if >=1.21.1 {
        /*if (ingredient.isCustom()) {
            var expanded = ingredient.getItems();
            return expanded.length == 0 ? null : ItemMaterialForms.plainForm(expanded[0]);
        }
        var values = ingredient.getValues();
        if (values.length == 0) {
            var expanded = ingredient.getItems();
            return expanded.length == 0 ? null : ItemMaterialForms.plainForm(expanded[0]);
        }
        // Vanilla flattens values in order, so only the first value decides values[0].
        // An empty tag contributes a barrier stack there, whose form is also null.
        var first = values[0];
        if (first instanceof Ingredient.ItemValue item) return ItemMaterialForms.plainForm(item.item());
        if (first instanceof Ingredient.TagValue tag) {
            var iterator = BuiltInRegistries.ITEM.getTagOrEmpty(tag.tag()).iterator();
            return iterator.hasNext() ? ItemMaterialForms.plainForm(new ItemStack(iterator.next().value())) : null;
        }
        var expanded = ingredient.getItems();
        return expanded.length == 0 ? null : ItemMaterialForms.plainForm(expanded[0]);
*///?} else {
        if (ingredient.getClass() == Ingredient.class
                && ingredient instanceof gregtech.mixin.IngredientValuesAccessor accessor) {
            var values = accessor.gt6ce$values();
            if (values.length == 0) return null;
            // Vanilla flattens values in order, so only the first value decides values[0].
            // An empty tag contributes a barrier stack there, whose form is also null.
            var first = values[0];
            if (first instanceof Ingredient.ItemValue item) {
                var iterator = item.getItems().iterator();
                return iterator.hasNext() ? ItemMaterialForms.plainForm(iterator.next()) : null;
            }
            if (first instanceof Ingredient.TagValue tag
                    && tag instanceof gregtech.mixin.IngredientTagValueAccessor tagAccessor) {
                var iterator = BuiltInRegistries.ITEM
                        .getTagOrEmpty(tagAccessor.gt6ce$tag())
                        .iterator();
                return iterator.hasNext() ? ItemMaterialForms.plainForm(new ItemStack(iterator.next().value())) : null;
            }
        }
        var values = ingredient.getItems();
        return values.length == 0 ? null : ItemMaterialForms.plainForm(values[0]);
//?}
    }

    public static boolean replaces(CraftingRecipe recipe, RegistryAccess access) {
        return replaces(recipe, access, false);
    }

    /** {@code gtOwned} keeps the loader's own generated rows out of the plain-recipe replacement pass. */
    public static boolean replaces(CraftingRecipe recipe, RegistryAccess access, boolean gtOwned) {
        if (gtOwned) return false;
        // Tool-aware serializers also wrap ordinary material rows. Only the selector
        // makes a single-input row position-sensitive; the marker alone must not keep
        // a legacy shapeless unpacking recipe ahead of the ordered replacement.
        if (recipe instanceof ToolShapelessRecipe tool && tool.formSelector().variants() > 0) return false;
        if ((recipe instanceof GTShapelessCraftingRecipe && !(recipe instanceof ToolShapelessRecipe))
                || (recipe instanceof GTShapedCraftingRecipe && !(recipe instanceof ToolShapedRecipe))) return false;
        boolean shapeless = recipe instanceof ShapelessRecipe;
        if (!shapeless && !(recipe instanceof ShapedRecipe) && !(recipe instanceof ToolShapedRecipe)) return false;
        // A conversion always needs a material-form result; skip the ingredient forms when the
        // result cannot be one. Most generated tool and machine rows stop here.
        var output = ItemMaterialForms.plainForm(recipe.getResultItem(access));
        if (output == null) return false;
        var ingredients = recipe.getIngredients();
        int occupied = 0;
        for (int slot = 0; slot < ingredients.size(); slot++) {
            if (ingredients.get(slot) != Ingredient.EMPTY) occupied++;
        }
        if (!OriginalFormConversions.canReplaceOutput(output, occupied)) return false;

        var cells = new ArrayList<ItemMaterialForm>(ingredients.size());
        ItemMaterialForm first = null;
        for (var ingredient : ingredients) {
            if (ingredient == Ingredient.EMPTY) {
                cells.add(null);
                continue;
            }
            var form = ingredientForm(ingredient);
            if (form == null) return false;
            if (first == null) {
                if (form.material().isEmpty()) return false;
                first = form;
            } else if (!form.prefix().equals(first.prefix())) return false;
            cells.add(form);
        }
        int width = shapeless ? cells.size() : recipe instanceof ToolShapedRecipe tool
                ? tool.getWidth() : ((ShapedRecipe) recipe).getWidth();
        int height = shapeless ? 1 : recipe instanceof ToolShapedRecipe tool
                ? tool.getHeight() : ((ShapedRecipe) recipe).getHeight();
        return OriginalFormConversions.replaces(cells, width, height, shapeless, gtOwned, output);
    }
}

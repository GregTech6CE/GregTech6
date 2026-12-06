package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagAliases;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** Adapts shared material-form identities to the original hand conversions. */
public final class CraftingMaterialForms {
    private CraftingMaterialForms() {}

    private record IngredientPool(
            long revision,
            Map<ItemMaterialForm, List<Item>> aliases,
            Map<ItemMaterialForm, Ingredient> byForm) {}

    private static volatile IngredientPool ingredientPool;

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
        var items = aliases.get(expected);
        if (items == null) return buildIngredient(expected, List.of(input.getItem()));
        return poolFor(aliases).computeIfAbsent(expected, form -> buildIngredient(form, items));
    }

    private static Map<ItemMaterialForm, Ingredient> poolFor(Map<ItemMaterialForm, List<Item>> aliases) {
        long revision = ItemMaterialRegistry.compositionRevision();
        var current = ingredientPool;
        if (current != null && current.revision() == revision && current.aliases() == aliases) {
            return current.byForm();
        }
        synchronized (CraftingMaterialForms.class) {
            current = ingredientPool;
            if (current == null || current.revision() != revision || current.aliases() != aliases) {
                current = new IngredientPool(revision, aliases, new ConcurrentHashMap<>());
                ingredientPool = current;
            }
            return current.byForm();
        }
    }

    private static Ingredient buildIngredient(ItemMaterialForm expected, List<Item> aliasItems) {
        var values = new ArrayList<Ingredient.Value>(aliasItems.size() + 6);
        var seen = new HashSet<ResourceLocation>();
        for (var item : aliasItems) {
            // Runtime rebinding bypasses the JSON recipe rewrite. Do not reintroduce the
            // hidden GT copies through explicit alternatives after tags were unified.
            var canonical = MaterialUnification.canonical(new ItemStack(item));
            var canonicalItem = canonical.getItem();
            var id = BuiltInRegistries.ITEM.getKey(canonicalItem);
            if (!seen.add(id)) continue;
            values.add(new Ingredient.ItemValue(new ItemStack(canonicalItem)));
        }
        String material = MaterialEquivalence.materialName(GTMaterialRegistry.get(expected.material()));
        addTag(values, "gt6ce:" + MaterialPrefix.camelToSnake(expected.prefix()) + "/" + material);
        var nativePrefix = PrefixRegistry.byName(expected.prefix());
        if (nativePrefix != null && !nativePrefix.getName().equals(expected.prefix()))
            addTag(values, "gt6ce:" + MaterialPrefix.camelToSnake(nativePrefix.getName()) + "/" + material);
        String common = MaterialEquivalence.commonGroup(expected.prefix());
        if (common != null) {
            addTag(values, "forge:" + common + "/" + material);
            addTag(values, "c:" + common + "/" + material);
            String alternate = MaterialTagAliases.alternate(material);
            if (alternate != null) {
                addTag(values, "forge:" + common + "/" + alternate);
                addTag(values, "c:" + common + "/" + alternate);
            }
        }
        return Ingredient.fromValues(values.stream());
    }

    private static void addTag(List<Ingredient.Value> values, String tag) {
        values.add(new Ingredient.TagValue(ItemTags.create(ResourceLocation.parse(tag))));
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
        if (recipe instanceof gregtech.engine.recipe.AutocraftableCraftingRecipe
                && !(recipe instanceof ToolShapelessRecipe) && !(recipe instanceof ToolShapedRecipe)) return false;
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

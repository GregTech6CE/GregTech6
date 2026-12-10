package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagAliases;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;
import java.util.function.Function;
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
        var expected = ItemMaterialForms.form(input);
        if (expected == null) return Ingredient.of(input);
        var explicitItems = new ArrayList<ResourceLocation>();
        for (var item : aliases.getOrDefault(expected, List.of(input.getItem()))) {
            // Runtime rebinding bypasses the JSON recipe rewrite. Do not reintroduce the
            // hidden GT copies through explicit alternatives after tags were unified.
            var canonical = MaterialUnification.canonical(new ItemStack(item));
            explicitItems.add(BuiltInRegistries.ITEM.getKey(canonical.getItem()));
        }
        var candidateTags = new ArrayList<String>();
        String material = MaterialEquivalence.materialName(GTMaterialRegistry.get(expected.material()));
        candidateTags.add("gt6ce:" + MaterialPrefix.camelToSnake(expected.prefix()) + "/" + material);
        var nativePrefix = PrefixRegistry.byName(expected.prefix());
        if (nativePrefix != null && !nativePrefix.getName().equals(expected.prefix())) {
            candidateTags.add("gt6ce:" + MaterialPrefix.camelToSnake(nativePrefix.getName()) + "/" + material);
        }
        String common = MaterialEquivalence.commonGroup(expected.prefix());
        if (common != null) {
            candidateTags.add("forge:" + common + "/" + material);
            candidateTags.add("c:" + common + "/" + material);
            String alternate = MaterialTagAliases.alternate(material);
            if (alternate != null) {
                candidateTags.add("forge:" + common + "/" + alternate);
                candidateTags.add("c:" + common + "/" + alternate);
            }
        }
        var choices = buildChoices(explicitItems, candidateTags, CraftingMaterialForms::boundTagMembers);
//? if >=1.21.1 {
        /*return Ingredient.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, choices).getOrThrow();
*///?} else {
        return Ingredient.fromJson(choices);
//?}
    }

    private record TagChoice(String tag, Set<ResourceLocation> members) {}

    /**
     * Builds ingredient JSON choices without repeating an item across explicit item entries and
     * overlapping bound tags (for example {@code gt6ce:wire_03_aluminium} and {@code gt6ce:wire_gt03/aluminium}).
     */
    static JsonArray buildChoices(
            List<ResourceLocation> explicitItems,
            List<String> candidateTags,
            Function<String, List<ResourceLocation>> tagMembers) {
        var uniqueTags = new LinkedHashSet<>(candidateTags);
        var nonEmptyTags = new ArrayList<TagChoice>();
        for (var tag : uniqueTags) {
            var members = new LinkedHashSet<>(tagMembers.apply(tag));
            if (!members.isEmpty()) nonEmptyTags.add(new TagChoice(tag, members));
        }

        // Drop any tag whose bound items are already covered by a strict superset tag, or by an
        // earlier tag with the exact same member set.
        var minimalTags = new ArrayList<TagChoice>(nonEmptyTags.size());
        for (int i = 0; i < nonEmptyTags.size(); i++) {
            var current = nonEmptyTags.get(i);
            boolean subsumed = false;
            for (int j = 0; j < nonEmptyTags.size(); j++) {
                if (i == j) continue;
                var other = nonEmptyTags.get(j);
                if (other.members().containsAll(current.members())
                        && (other.members().size() > current.members().size() || j < i)) {
                    subsumed = true;
                    break;
                }
            }
            if (!subsumed) minimalTags.add(current);
        }

        var choices = new JsonArray();
        var covered = new HashSet<ResourceLocation>();
        for (var entry : minimalTags) {
            if (Collections.disjoint(covered, entry.members())) {
                addTag(choices, entry.tag());
                covered.addAll(entry.members());
            } else {
                for (var id : entry.members()) {
                    if (covered.add(id)) addItem(choices, id);
                }
            }
        }
        for (var id : explicitItems) {
            if (covered.add(id)) addItem(choices, id);
        }
        if (choices.isEmpty()) {
            for (var tag : uniqueTags) addTag(choices, tag);
        }
        return choices;
    }

    private static List<ResourceLocation> boundTagMembers(String tag) {
        var tagId = ResourceLocation.tryParse(tag);
        if (tagId == null) return List.of();
        var members = new ArrayList<ResourceLocation>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.create(tagId))) {
            members.add(BuiltInRegistries.ITEM.getKey(holder.value()));
        }
        return members;
    }

    private static void addItem(JsonArray choices, ResourceLocation id) {
        var value = new JsonObject();
        value.addProperty("item", id.toString());
        choices.add(value);
    }

    private static void addTag(JsonArray choices, String tag) {
        var value = new JsonObject();
        value.addProperty("tag", tag);
        choices.add(value);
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

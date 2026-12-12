package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.energy.WireSpec;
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
import org.jetbrains.annotations.Nullable;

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
        var explicitItems = new ArrayList<Item>();
        for (var item : aliases.getOrDefault(expected, List.of(input.getItem()))) {
            // Runtime rebinding bypasses the JSON recipe rewrite. Do not reintroduce the
            // hidden GT copies through explicit alternatives after tags were unified.
            var canonical = MaterialUnification.canonical(new ItemStack(item));
            explicitItems.add(canonical.getItem());
        }
        var explicitIds = explicitItems.stream()
                .map(BuiltInRegistries.ITEM::getKey)
                .toList();
        var candidateTags = new ArrayList<ResourceLocation>();
        String material = MaterialEquivalence.materialName(GTMaterialRegistry.get(expected.material()));
        // Prefer the acyclic consumer tag gt6ce:crafting_inputs/<common>/<material> for 1:1
        // equivalent groups (uniting #gt6ce:, #forge:, #c:, and spelling aliases with in-degree 0).
        // Export-only broad groups (ore, oreRaw) and GT-only prefixes stay on #gt6ce:<prefix>/<mat>.
        String common = MaterialEquivalence.equivalentCommonGroup(expected.prefix());
        if (common != null) {
            candidateTags.add(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/" + common + "/" + material));
            candidateTags.add(ResourceLocation.fromNamespaceAndPath("forge", common + "/" + material));
            candidateTags.add(ResourceLocation.fromNamespaceAndPath("c", common + "/" + material));
            String alternate = MaterialTagAliases.alternate(material);
            if (alternate != null) {
                candidateTags.add(ResourceLocation.fromNamespaceAndPath("forge", common + "/" + alternate));
                candidateTags.add(ResourceLocation.fromNamespaceAndPath("c", common + "/" + alternate));
            }
        }
        candidateTags.add(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", MaterialPrefix.camelToSnake(expected.prefix()) + "/" + material));
        var nativePrefix = PrefixRegistry.byName(expected.prefix());
        if (nativePrefix != null && !nativePrefix.getName().equals(expected.prefix())) {
            candidateTags.add(ResourceLocation.fromNamespaceAndPath(
                    "gt6ce", MaterialPrefix.camelToSnake(nativePrefix.getName()) + "/" + material));
        }
        boolean tagsBound = BuiltInRegistries.ITEM.getTagNames().findAny().isPresent();
        var choice = resolveChoice(explicitIds, candidateTags, tagsBound, CraftingMaterialForms::boundTagMembers);
        if (choice.tag() != null && choice.items().isEmpty()) {
            return Ingredient.of(ItemTags.create(choice.tag()));
        }
        if (choice.tag() != null) {
            var json = new JsonArray();
            var tagEntry = new JsonObject();
            tagEntry.addProperty("tag", choice.tag().toString());
            json.add(tagEntry);
            for (var id : choice.items()) {
                var itemEntry = new JsonObject();
                itemEntry.addProperty("item", id.toString());
                json.add(itemEntry);
            }
//? if >=1.21.1 {
            /*return Ingredient.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
*///?} else {
            return Ingredient.fromJson(json);
//?}
        }
        var uniqueItems = new LinkedHashSet<Item>();
        for (var id : choice.items()) {
            var item = BuiltInRegistries.ITEM.get(id);
            if (item != net.minecraft.world.item.Items.AIR) uniqueItems.add(item);
        }
        if (uniqueItems.isEmpty()) return Ingredient.of(input);
        return Ingredient.of(uniqueItems.stream().map(ItemStack::new).toArray(ItemStack[]::new));
    }

    /** Single authoritative tag (plus any explicit alias items not covered by that tag), or deduplicated items. */
    record IngredientChoice(@Nullable ResourceLocation tag, List<ResourceLocation> items) {}

    /**
     * Resolves a material form ingredient to a single authoritative tag without mixing overlapping
     * namespace tags. 1:1 equivalent groups select the acyclic consumer tag
     * {@code #gt6ce:crafting_inputs/<common>/<material>} first (uniting {@code #gt6ce:},
     * {@code #forge:}, {@code #c:}, and spelling aliases with in-degree 0); non-equivalent forms
     * select {@code #gt6ce:<prefix>/<material>}. Any explicit alias item absent from the chosen
     * bound tag is still preserved.
     */
    static IngredientChoice resolveChoice(
            List<ResourceLocation> explicitItems,
            List<ResourceLocation> candidateTags,
            boolean tagsBound,
            Function<ResourceLocation, Set<ResourceLocation>> tagMembers) {
        var uniqueTags = new LinkedHashSet<>(candidateTags);
        if (!tagsBound && !uniqueTags.isEmpty()) {
            return new IngredientChoice(uniqueTags.iterator().next(), List.of());
        }
        for (var tag : uniqueTags) {
            var memberSet = tagMembers.apply(tag);
            if (!memberSet.isEmpty()) {
                var uncovered = new LinkedHashSet<ResourceLocation>();
                for (var id : explicitItems) {
                    if (!memberSet.contains(id)) uncovered.add(id);
                }
                return new IngredientChoice(tag, List.copyOf(uncovered));
            }
        }
        var uniqueItems = List.copyOf(new LinkedHashSet<>(explicitItems));
        if (!uniqueItems.isEmpty()) {
            return new IngredientChoice(null, uniqueItems);
        }
        return uniqueTags.isEmpty()
                ? new IngredientChoice(null, List.of())
                : new IngredientChoice(uniqueTags.iterator().next(), List.of());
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
        var values = ingredient.getItems();
        return values.length == 0 ? null : ItemMaterialForms.plainForm(values[0]);
//?}
    }

    public static boolean replaces(CraftingRecipe recipe, RegistryAccess access) {
        return replaces(recipe, access, false);
    }

    /** {@code gtOwned} keeps the loader's own generated rows out of the plain-recipe replacement pass. */
    public static boolean replaces(CraftingRecipe recipe, RegistryAccess access, boolean gtOwned) {
        return replaces(recipe, access, gtOwned, WireSizeRules.ActiveDynamicRecipes.BOTH);
    }

    /**
     * Checks whether a plain crafting recipe is superseded by GT's generated form-conversion rows
     * or by whichever dynamic bare-wire recipes ({@code gt6ce:wires/merge} / {@code gt6ce:wires/split})
     * are currently active in the recipe table.
     */
    public static boolean replaces(
            CraftingRecipe recipe,
            RegistryAccess access,
            boolean gtOwned,
            WireSizeRules.ActiveDynamicRecipes activeWireRecipes) {
        if (gtOwned) return false;
        // Tool-aware serializers also wrap ordinary material rows. Only the selector
        // makes a single-input row position-sensitive; the marker alone must not keep
        // a legacy shapeless unpacking recipe ahead of the ordered replacement.
        if (recipe instanceof ToolShapelessRecipe tool && tool.formSelector().variants() > 0) return false;
        if (recipe instanceof gregtech.engine.recipe.AutocraftableCraftingRecipe
                && !(recipe instanceof ToolShapelessRecipe) && !(recipe instanceof ToolShapedRecipe)) return false;
        boolean shapeless = recipe instanceof ShapelessRecipe;
        if (!shapeless && !(recipe instanceof ShapedRecipe) && !(recipe instanceof ToolShapedRecipe)) return false;
        // Bare wire recipes are replaced only when the recipe has plain static crafting semantics
        // (no custom subclass leftovers or scripted KubeJS actions), the corresponding dynamic wire
        // recipe is active, every input candidate is covered, and the output matches identically.
        var resultStack = recipe.getResultItem(access);
        var outWire = WireSizeRules.bareWireSpec(resultStack);
        if (outWire != null) {
            return hasPlainStaticCraftingSemantics(recipe)
                    && replacesBareWire(recipe.getIngredients(), resultStack, outWire, activeWireRecipes);
        }
        // A conversion always needs a material-form result; skip the ingredient forms when the
        // result cannot be one. Most generated tool and machine rows stop here.
        var output = ItemMaterialForms.plainForm(resultStack);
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

    private static boolean hasPlainStaticCraftingSemantics(CraftingRecipe recipe) {
        Class<?> type = recipe.getClass();
        if (type == ShapelessRecipe.class
                || type == ShapedRecipe.class
                || type == ToolShapedRecipe.class
                || type == ToolShapelessRecipe.class) {
            return true;
        }
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        return serializer != null
                && serializer.getNamespace().equals("kubejs")
                && gregtech.compat.kubejs.CraftingCompositionSupport.hasFixedInputsAndOutput(recipe);
    }

    private static boolean replacesBareWire(
            List<Ingredient> ingredients,
            ItemStack resultStack,
            WireSpec outWire,
            WireSizeRules.ActiveDynamicRecipes activeWireRecipes) {
        if (!activeWireRecipes.anyActive()) return false;
        var sampleSlots = new ArrayList<ItemStack>(ingredients.size());
        for (var ingredient : ingredients) {
            if (ingredient == Ingredient.EMPTY) continue;
            if (!isPlainIngredient(ingredient)) return false;
            var candidates = ingredient.getItems();
            if (candidates.length == 0) return false;
            int slotSize = 0;
            for (var candidate : candidates) {
                var spec = WireSizeRules.bareWireSpec(candidate);
                if (spec == null || !outWire.id().equals(spec.id())) return false;
                if (slotSize == 0) {
                    slotSize = spec.size();
                } else if (spec.size() != slotSize) {
                    return false;
                }
            }
            sampleSlots.add(new ItemStack(candidates[0].getItem()));
        }
        if (sampleSlots.isEmpty() || sampleSlots.size() > WireRecipePatterns.MAX_GRID_SLOTS) return false;
        boolean isSplit = sampleSlots.size() == 1;
        if (isSplit ? !activeWireRecipes.splitActive() : !activeWireRecipes.mergeActive()) return false;
        ItemStack dynamicResult = isSplit
                ? WireSizeRules.matchSplit(sampleSlots)
                : WireSizeRules.matchMerge(sampleSlots);
        return !dynamicResult.isEmpty() && ItemStack.matches(dynamicResult, resultStack);
    }

    private static boolean isPlainIngredient(Ingredient ingredient) {
//? if >=1.21.1 {
        /*return !ingredient.isCustom();
*///?} else {
        return ingredient.isVanilla();
//?}
    }
}

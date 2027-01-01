package gregtech.content.recipe;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapedCraftingRecipe;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialTagNames;
import gregtech.engine.material.MaterialUnification;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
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
    private CraftingMaterialForms() {}

    /** Single-input conversions whose output depends on which slot the input occupies. */
    public static boolean positionSensitive(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var form = ItemMaterialForms.usableFormOf(stack);
        return form != null && POSITIONED_INPUTS.contains(form.name());
    }

    private static final Set<String> POSITIONED_INPUTS = OriginalFormConversions.FIXED.stream()
            .filter(OriginalFormConversions.Conversion::single)
            .map(OriginalFormConversions.Conversion::input)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    public static Ingredient ingredient(ItemStack input) {
        var choice = resolveChoiceFor(input);
        return choice == null ? Ingredient.of(input) : ingredient(choice);
    }

    /** Conversion candidates are a projection. The executing recipe also checks the actual stack. */
    public static Ingredient conversionIngredient(
            ItemStack input, Map<FormIdentity.Key, List<Item>> aliases, FormIdentity.Key expected) {
        var tag = canonicalTag(expected);
        var choice = conversionChoice(explicitIds(input, aliases, expected), tag, boundTagMembers(tag), id -> {
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            return ItemMaterialForms.matches(expected, stack) && !MaterialUnification.hiddenDuplicate(stack);
        });
        return ingredient(choice);
    }

    static @Nullable IngredientChoice resolveChoiceFor(ItemStack input) {
        var form = ItemMaterialForms.usableFormOf(input);
        if (form == null) return null;
        var key = form.key();
        var tag = canonicalTag(key);
        boolean bound = BuiltInRegistries.ITEM.getTagNames().findAny().isPresent();
        return resolveChoice(
                explicitIds(input, ItemMaterialForms.aliases(), key),
                tag,
                bound,
                CraftingMaterialForms::boundTagMembers);
    }

    private static ResourceLocation canonicalTag(FormIdentity.Key expected) {
        String material = MaterialTagNames.materialName(GTMaterialRegistry.get(expected.material()));
        return ResourceLocation.parse(MaterialTagNames.canonicalRecipeTag(expected.prefix(), material));
    }

    private static List<ResourceLocation> explicitIds(
            ItemStack input, Map<FormIdentity.Key, List<Item>> aliases, FormIdentity.Key expected) {
        var explicitIds = new ArrayList<ResourceLocation>();
        for (var item : aliases.getOrDefault(expected, List.of(input.getItem()))) {
            // Runtime rebinding bypasses the JSON recipe rewrite. Do not reintroduce the
            // hidden GT copies through explicit alternatives after tags were unified.
            if (item == Items.AIR) continue;
            var canonical = MaterialUnification.canonical(new ItemStack(item));
            explicitIds.add(BuiltInRegistries.ITEM.getKey(canonical.getItem()));
        }
        return explicitIds;
    }

    static Ingredient ingredient(IngredientChoice choice) {
        if (choice.tag() != null && choice.items().isEmpty()) {
            return Ingredient.of(ItemTags.create(choice.tag()));
        }
        if (choice.tag() != null) {
            var values = new ArrayList<Ingredient.Value>(1 + choice.items().size());
            values.add(new Ingredient.TagValue(ItemTags.create(choice.tag())));
            for (var id : choice.items()) {
                var item = BuiltInRegistries.ITEM.get(id);
                if (item != Items.AIR) values.add(new Ingredient.ItemValue(new ItemStack(item)));
            }
            return Ingredient.fromValues(values.stream());
        }
        var uniqueItems = new LinkedHashSet<Item>();
        for (var id : choice.items()) {
            var item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) uniqueItems.add(item);
        }
        if (uniqueItems.isEmpty()) return Ingredient.EMPTY;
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
            boolean bound,
            Function<ResourceLocation, Set<ResourceLocation>> tagMembers) {
        if (!bound) return new IngredientChoice(canonicalTag, List.of());
        var members = tagMembers.apply(canonicalTag);
        var extras = new LinkedHashSet<>(explicitItems);
        extras.removeAll(members);
        return new IngredientChoice(members.isEmpty() ? null : canonicalTag, List.copyOf(extras));
    }

    static IngredientChoice conversionChoice(
            List<ResourceLocation> explicitItems,
            ResourceLocation canonicalTag,
            Set<ResourceLocation> memberSet,
            Predicate<ResourceLocation> accepts) {
        var items = new LinkedHashSet<ResourceLocation>();
        for (var id : memberSet) {
            if (accepts.test(id)) items.add(id);
        }
        // A tag cannot express a subset. Publish only the matching members in this slot.
        boolean keepTag = !items.isEmpty() && items.size() == memberSet.size();
        if (keepTag) items.clear();
        for (var id : explicitItems) {
            if (!memberSet.contains(id) && accepts.test(id)) items.add(id);
        }
        return new IngredientChoice(keepTag ? canonicalTag : null, List.copyOf(items));
    }

    private static Set<ResourceLocation> boundTagMembers(ResourceLocation tagId) {
        var members = new LinkedHashSet<ResourceLocation>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.create(tagId))) {
            members.add(BuiltInRegistries.ITEM.getKey(holder.value()));
        }
        return members;
    }

    /** Only a homogeneous slot can be represented by one form in a conversion grid. */
    private static FormIdentity.Key ingredientForm(Ingredient ingredient) {
        var items = CraftingRecipeCompat.plainCandidates(ingredient);
        if (items == null) return null;
        FormIdentity.Key form = null;
        for (var item : items) {
            var candidate = ItemMaterialForms.usableFormOf(new ItemStack(item));
            if (candidate == null
                    || !FormConversionRules.allowsHost(candidate)
                    || (form != null && !form.equals(candidate.key()))) return null;
            form = candidate.key();
        }
        return form;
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
        var output = ItemMaterialForms.usableFormOf(recipe.getResultItem(access));
        if (output == null) return false;
        var ingredients = recipe.getIngredients();
        int occupied = 0;
        for (int slot = 0; slot < ingredients.size(); slot++) {
            if (ingredients.get(slot) != Ingredient.EMPTY) occupied++;
        }
        if (!OriginalFormConversions.canReplaceOutput(output.key(), occupied)) return false;

        var cells = new ArrayList<FormIdentity.Key>(ingredients.size());
        for (var ingredient : ingredients) {
            if (ingredient == Ingredient.EMPTY) {
                cells.add(null);
                continue;
            }
            var form = ingredientForm(ingredient);
            if (form == null) return false;
            cells.add(form);
        }
        int width = shapeless
                ? cells.size()
                : recipe instanceof ToolShapedRecipe tool ? tool.getWidth() : ((ShapedRecipe) recipe).getWidth();
        int height = shapeless
                ? 1
                : recipe instanceof ToolShapedRecipe tool ? tool.getHeight() : ((ShapedRecipe) recipe).getHeight();
        return OriginalFormConversions.replaces(cells, width, height, shapeless, gtOwned, output.key());
    }
}

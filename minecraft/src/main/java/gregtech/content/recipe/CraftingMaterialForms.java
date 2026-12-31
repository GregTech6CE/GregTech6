package gregtech.content.recipe;

import gregtech.api.material.DataKey;
import gregtech.api.material.form.MaterialForm.RoleValue;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTShapedCraftingRecipe;
import gregtech.bridge.recipe.GTShapelessCraftingRecipe;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialTagNames;
import gregtech.engine.material.MaterialUnification;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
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
        var form = ItemMaterialForms.usableFormOf(input);
        if (form == null) return Ingredient.of(input);
        return conversionIngredient(input, ItemMaterialForms.aliases(), form.key());
    }

    public static Ingredient conversionIngredient(
            ItemStack input, Map<FormIdentity.Key, List<Item>> aliases, FormIdentity.Key expected) {
        var requirement = new Requirement(expected, Map.of());
        var choice = requirement.resolve(aliases.getOrDefault(expected, List.of(input.getItem())));
        if (choice.items().isEmpty()) return Ingredient.EMPTY;
        if (choice.items().stream()
                .anyMatch(item -> ItemMaterialForms.dynamic(item) || new ItemStack(item).isDamageableItem()))
            return new MaterialFormIngredient(expected, choice.items()).asIngredient();
        if (choice.tag() != null) return Ingredient.of(choice.tag());
        return Ingredient.of(choice.items().stream().map(ItemStack::new));
    }

    /** A slot declares its intent. A tag is only a compact representation of the resolved items. */
    record Requirement(FormIdentity.Key key, Map<DataKey, RoleValue> roles) {
        Requirement {
            roles = Map.copyOf(roles);
        }

        boolean matches(ItemStack stack) {
            if (!ItemMaterialForms.matches(key, stack)) return false;
            return roles.isEmpty()
                    || ItemMaterialForms.usableFormOf(stack).roles().entrySet().containsAll(roles.entrySet());
        }

        boolean accepts(Item item) {
            var stack = new ItemStack(item);
            return matches(stack) && !MaterialUnification.hiddenDuplicate(stack);
        }

        Choice<Item, TagKey<Item>> resolve(List<Item> aliases) {
            var material = MaterialTagNames.materialName(GTMaterialRegistry.get(key.material()));
            var tag = ItemTags.create(
                    ResourceLocation.parse(MaterialTagNames.canonicalRecipeTag(key.prefix(), material)));
            return resolveChoice(aliases, tag, boundTagMembers(tag), this::accepts);
        }
    }

    record Choice<T, K>(@Nullable K tag, List<T> items) {}

    /** Unbound, broader and narrower tags all require an explicit list. Empty means no recipe. */
    static <T, K> Choice<T, K> resolveChoice(List<T> aliases, K tag, Set<T> tagItems, Predicate<T> accepts) {
        var items = new LinkedHashSet<T>();
        for (var item : aliases) {
            if (accepts.test(item)) items.add(item);
        }
        if (!items.isEmpty() && items.equals(tagItems)) return new Choice<>(tag, List.copyOf(tagItems));
        return new Choice<>(null, List.copyOf(items));
    }

    static Set<Item> boundTagMembers(TagKey<Item> tag) {
        var members = new LinkedHashSet<Item>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            if (holder.value() != Items.AIR) members.add(holder.value());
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

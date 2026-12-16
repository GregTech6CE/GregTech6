package gregtech.content.recipe;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Only named groups are published by the built-in datapack. Recipe-local unions keep
 * live form-tag references, so the same substitutions survive a datapack reload.
 */
public final class RecipeInputGroups {
    private static final Map<String, Set<String>> ITEMS = new LinkedHashMap<>();
    private static final Map<String, Set<String>> FLUIDS = new LinkedHashMap<>();

    private RecipeInputGroups() {}

    public record Items(InputChoices<Item> choices, ItemStack representative) {
        public ItemStack stack(int count) { return representative.copyWithCount(count); }
        public Recipe apply(Recipe recipe, int slot) { return recipe.withItemChoices(slot, choices); }
        public ResourceLocation tag() {
            var tag = choices.singleTag();
            return tag == null ? null : tag.location();
        }
    }

    public record Fluids(InputChoices<Fluid> choices, FluidStack representative) {
        public FluidStack stack(int amount) { var copy = representative.copy(); copy.setAmount(amount); return copy; }
        public Recipe apply(Recipe recipe, int slot) { return recipe.withFluidChoices(slot, choices); }
        public ResourceLocation tag() {
            var tag = choices.singleTag();
            return tag == null ? null : tag.location();
        }
    }

    public static Items privateItems(Collection<ItemStack> choices) { return collectItems(choices, true); }

    public static Items items(String path, Collection<ItemStack> choices) {
        return publish(path, privateItems(choices));
    }

    /** Exact identities for recipes where material equivalence would change the product. */
    public static Items privateExactItems(Collection<ItemStack> choices) { return collectItems(choices, false); }

    public static Items exactItems(String path, Collection<ItemStack> choices) {
        return publish(path, privateExactItems(choices));
    }

    private static Items publish(String path, Items group) {
        var ids = new LinkedHashSet<String>();
        for (var tag : group.choices().tags()) ids.add("#" + tag.location());
        for (var item : group.choices().values()) ids.add(BuiltInRegistries.ITEM.getKey(item).toString());
        var tag = ItemTags.create(define(ITEMS, path, ids));
        return new Items(InputChoices.tagged(tag), group.representative());
    }

    private static Items collectItems(Collection<ItemStack> choices, boolean equivalents) {
        var items = new LinkedHashSet<Item>();
        var tags = new LinkedHashSet<TagKey<Item>>();
        ItemStack representative = ItemStack.EMPTY;
        for (var stack : choices) {
            if (stack.isEmpty()) continue;
            if (!ItemStack.matches(stack.copyWithCount(1), new ItemStack(stack.getItem())))
                throw new IllegalArgumentException("Input group cannot discard item data: " + stack);
            if (representative.isEmpty()) representative = stack.copyWithCount(1);
            // Mirror MaterialTagPack's preferred-item replacement for local members too.
            items.add(MaterialUnification.canonical(stack).getItem());
            var form = equivalents ? MaterialEquivalence.form(stack) : null;
            if (form == null) continue;
            tags.add(ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce",
                    form.prefix().getRegistryName() + "/" + MaterialEquivalence.materialName(form.material()))));
            MaterialEquivalence.addTagKeys(form, tags);
        }
        return new Items(new InputChoices<>(items, tags), representative);
    }

    /** External common tags are optional; an absent compatibility mod cannot empty the group. */
    public static synchronized Collection<?> tagValues(String resource, Collection<?> values) {
        String prefix = resource.startsWith("gt6ce:tags/items/") ? "gt6ce:tags/items/" : "gt6ce:tags/item/";
        if (!resource.startsWith(prefix) || !resource.endsWith(".json")
                || !ITEMS.containsKey(resource.substring(prefix.length(), resource.length() - 5))) return values;
        return values.stream().map(value -> value instanceof String id && (id.startsWith("#forge:") || id.startsWith("#c:"))
                ? Map.of("id", id, "required", false) : value).toList();
    }

    public static Fluids privateFluids(String... fields) {
        var fluids = new LinkedHashSet<Fluid>();
        FluidStack representative = FluidStack.EMPTY;
        for (String field : fields) {
            var stack = DyeProcessingRecipes.fluid(field, 1);
            if (representative.isEmpty()) representative = stack;
            fluids.add(stack.getFluid());
        }
        return new Fluids(new InputChoices<>(fluids, Set.of()), representative);
    }

    public static Fluids fluids(String path, String... fields) {
        var group = privateFluids(fields);
        var ids = new LinkedHashSet<String>();
        for (var fluid : group.choices().values()) ids.add(BuiltInRegistries.FLUID.getKey(fluid).toString());
        var tag = TagKey.create(Registries.FLUID, define(FLUIDS, path, ids));
        return new Fluids(InputChoices.tagged(tag), group.representative());
    }

    private static synchronized ResourceLocation define(Map<String, Set<String>> catalog, String path, Set<String> ids) {
        var previous = catalog.putIfAbsent(path, Set.copyOf(ids));
        if (previous != null && !previous.equals(ids)) throw new IllegalStateException("Conflicting input group: " + path);
        return ResourceLocation.fromNamespaceAndPath("gt6ce", path);
    }

    public static synchronized void tags(BiConsumer<String, String> items, BiConsumer<String, String> fluids) {
        ITEMS.forEach((path, members) -> members.forEach(id -> items.accept(path, id)));
        FLUIDS.forEach((path, members) -> members.forEach(id -> fluids.accept(path, id)));
    }

    /** Water, mineral water and distilled water: any of them serves a recipe that consumes water. */
    public static Fluids waters() { return fluids("any_water", "Water", "MnWtr", "DistW"); }

    /** Water and mineral water only, for rows that exclude distilled water. */
    public static Fluids undistilledWaters() { return fluids("undistilled_water", "Water", "MnWtr"); }

    /** Named fluid groups that source tables may reference without depending on this class. */
    public static Fluids fluidGroup(String path) {
        return switch (path) {
            case "any_water" -> waters();
            case "undistilled_water" -> undistilledWaters();
            default -> throw new IllegalArgumentException("Unknown fluid input group: " + path);
        };
    }

    public record Coolant(String field, int multiplier, Fluids group) {
        public Recipe apply(Recipe recipe) { return group.apply(recipe, 0); }
    }

    private static List<Coolant> coolants;
    /** Every water cools at the same rate; food is never cut with industrial lubricant. */
    public static synchronized List<Coolant> coolants(boolean food) {
        if (coolants == null) coolants = List.of(
                new Coolant("Water", 4, waters()),
                new Coolant("Lubricant", 1, fluids("lubricants", "Lubricant", "Lubricant")));
        return food ? coolants.subList(0, 1) : coolants;
    }
}

package gregtech.content.recipe;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagNames;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** Recipe-local slot alternatives. Referencing a tag here never publishes or changes it. */
public final class RecipeInputGroups {
    private RecipeInputGroups() {}

    public record Items(InputChoices<Item> choices, ItemStack representative, Set<FormIdentity> equivalents) {
        public Items(InputChoices<Item> choices, ItemStack representative) {
            this(choices, representative, Set.of());
        }

        public ItemStack stack(int count) {
            return representative.copyWithCount(count);
        }

        public Recipe apply(Recipe recipe, int slot) {
            recipe.withItemChoices(slot, choices);
            // A derived tag is only an index key, unlike a tag explicitly chosen by the recipe author.
            if (!equivalents.isEmpty()) recipe.withItemInputGuard(slot, this::acceptsAlias);
            return recipe;
        }

        private boolean acceptsAlias(ItemStack stack) {
            if (choices.values().contains(stack.getItem())) return true;
            var form = MaterialEquivalence.pureForm(stack);
            if (form == null || !equivalents.contains(form)) return false;
            for (var item : choices.values()) {
                if (MaterialEquivalence.canSubstitute(stack, new ItemStack(item))) return true;
            }
            return false;
        }

        public ResourceLocation tag() {
            var tag = choices.singleTag();
            return tag == null ? null : tag.location();
        }
    }

    public record Fluids(InputChoices<Fluid> choices, FluidAmount representative) {
        public FluidAmount stack(int amount) {
            return representative.withAmount(amount);
        }

        public Recipe apply(Recipe recipe, int slot) {
            return recipe.withFluidChoices(slot, choices);
        }

        public ResourceLocation tag() {
            var tag = choices.singleTag();
            return tag == null ? null : tag.location();
        }
    }

    public static Items privateItems(Collection<ItemStack> choices) {
        return collectItems(choices, true);
    }

    /** Exact identities for recipes where material equivalence would change the product. */
    public static Items privateExactItems(Collection<ItemStack> choices) {
        return collectItems(choices, false);
    }

    private static Items collectItems(Collection<ItemStack> choices, boolean equivalents) {
        var items = new LinkedHashSet<Item>();
        var forms = new HashSet<FormIdentity>();
        var tags = new LinkedHashSet<TagKey<Item>>();
        ItemStack representative = ItemStack.EMPTY;
        for (var stack : choices) {
            if (stack.isEmpty()) continue;
            if (!ItemStack.matches(stack.copyWithCount(1), new ItemStack(stack.getItem())))
                throw new IllegalArgumentException("Input group cannot discard item data: " + stack);
            if (representative.isEmpty()) representative = stack.copyWithCount(1);
            // Mirror MaterialTagPack's preferred-item replacement for local members too.
            items.add(MaterialUnification.canonical(stack).getItem());
            if (!equivalents) continue;
            var form = MaterialEquivalence.pureForm(stack);
            if (form != null) {
                forms.add(form);
                tags.add(ItemTags.create(ResourceLocation.fromNamespaceAndPath(
                        "gt6ce",
                        form.prefix().getRegistryName() + "/" + MaterialTagNames.materialName(form.material()))));
                MaterialTagNames.addTagKeys(form, tags);
            }
        }
        return new Items(new InputChoices<>(items, tags), representative, Set.copyOf(forms));
    }

    public static Fluids privateFluids(String... fields) {
        var fluids = new LinkedHashSet<Fluid>();
        FluidAmount representative = FluidAmount.EMPTY;
        for (String field : fields) {
            var stack = gregtech.content.registry.GTFluids.amount(field, 1);
            if (stack == null || stack.isEmpty()) throw new IllegalStateException("Missing input fluid " + field);
            if (representative.isEmpty()) representative = stack;
            fluids.add(stack.fluid());
        }
        return new Fluids(new InputChoices<>(fluids, Set.of()), representative);
    }

    /** Water, mineral water and distilled water: any of them serves a recipe that consumes water. */
    public static Fluids waters() {
        return RecipeInputTags.fluids("any_water");
    }

    /** Water and mineral water only, for rows that exclude distilled water. */
    public static Fluids undistilledWaters() {
        return RecipeInputTags.fluids("undistilled_water");
    }

    /** Argon or Helium inert shielding gas for reactive and high-alloy arc welding. */
    public static Fluids inertShieldingGases() {
        return RecipeInputTags.fluids(ArcWeldingRules.INERT_GAS_TAG_PATH);
    }

    /** Named fluid groups that source tables may reference without depending on this class. */
    public static Fluids fluidGroup(String path) {
        return switch (path) {
            case "any_water" -> waters();
            case "undistilled_water" -> undistilledWaters();
            case ArcWeldingRules.INERT_GAS_TAG_PATH -> inertShieldingGases();
            default -> throw new IllegalArgumentException("Unknown fluid input group: " + path);
        };
    }

    public record Coolant(String field, int multiplier, Fluids group) {
        public Recipe apply(Recipe recipe) {
            return group.apply(recipe, 0);
        }
    }

    private static List<Coolant> coolants;
    /** Every water cools at the same rate; food is never cut with industrial lubricant. */
    public static synchronized List<Coolant> coolants(boolean food) {
        if (coolants == null)
            coolants = List.of(
                    new Coolant("Water", 4, waters()),
                    new Coolant("Lubricant", 1, RecipeInputTags.fluids("lubricants")));
        return food ? coolants.subList(0, 1) : coolants;
    }
}

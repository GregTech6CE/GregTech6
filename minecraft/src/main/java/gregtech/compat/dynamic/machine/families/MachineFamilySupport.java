package gregtech.compat.dynamic.machine.families;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackData;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * Shared viewer-neutral helpers for dynamic machine recipe families: focus narrowing, canonical
 * identity deduplication, and deterministic synthetic recipe IDs derived from the same canonical
 * identity.
 */
public final class MachineFamilySupport {
    private static final int FLUID_MODE_NORMAL = 0;
    private static final int FLUID_MODE_CATALYST = 1;
    private static final int FLUID_MODE_PRESENCE = 2;

    /** Order-independent canonical identity for an {@link InputChoices} set (never alters display order). */
    private record CanonicalChoices(List<ResourceLocation> values, List<ResourceLocation> tags) {}

    private record ItemSlotIdentity(
            ResourceLocation itemId,
            int count,
            @Nullable Object dataKey,
            boolean catalyst,
            int chance,
            @Nullable CanonicalChoices choices) {}

    private record FluidSlotIdentity(
            ResourceLocation fluidId,
            long amount,
            @Nullable Object dataKey,
            int mode,
            @Nullable CanonicalChoices choices) {}

    private record RecipeIdentity(
            long energyPerTick,
            long durationTicks,
            long specialValue,
            List<ItemSlotIdentity> itemInputs,
            List<FluidSlotIdentity> fluidInputs,
            List<ItemSlotIdentity> itemOutputs,
            List<FluidSlotIdentity> fluidOutputs) {}

    private MachineFamilySupport() {}

    /**
     * Resolves concrete machine recipes for a {@link FocusQuery}. Multi-candidate input ingredients
     * narrow only when all matching candidates agree on the same deduplicated recipe set (e.g.
     * unified material aliases); broad multi-material tags return empty so compact cycling
     * templates stay intact.
     */
    public static List<Recipe> resolveQuery(
            FocusQuery query,
            Function<ItemStack, List<Recipe>> byOutput,
            Function<ItemStack, List<Recipe>> byInput,
            Function<FluidAmount, List<Recipe>> byFluid) {
        return resolveQuery(query, byOutput, byInput, fluid -> List.of(), byFluid);
    }

    /** Variant of {@link #resolveQuery} supporting both fluid outputs and fluid inputs. */
    public static List<Recipe> resolveQuery(
            FocusQuery query,
            Function<ItemStack, List<Recipe>> byItemOutput,
            Function<ItemStack, List<Recipe>> byItemInput,
            Function<FluidAmount, List<Recipe>> byFluidOutput,
            Function<FluidAmount, List<Recipe>> byFluidInput) {
        if (query == null || query.isEmpty()) {
            return List.of();
        }
        if (query.isOutput()) {
            if (query.isItem()) {
                return deduplicate(byItemOutput.apply(query.item()));
            }
            if (query.isFluid()) {
                return deduplicate(byFluidOutput.apply(query.fluid()));
            }
            return List.of();
        }
        if (query.isFluid()) {
            return deduplicate(byFluidInput.apply(query.fluid()));
        }
        List<ItemStack> candidates = query.candidateItems();
        if (candidates.size() == 1) {
            return deduplicate(byItemInput.apply(candidates.get(0)));
        }
        if (candidates.size() > 1) {
            return resolveNarrowCandidates(candidates, byItemInput);
        }
        return query.isItem() ? deduplicate(byItemInput.apply(query.item())) : List.of();
    }

    private static List<Recipe> resolveNarrowCandidates(
            List<ItemStack> candidates, Function<ItemStack, List<Recipe>> byInput) {
        List<Recipe> narrowed = null;
        Set<RecipeIdentity> narrowedKeys = null;
        for (ItemStack candidate : candidates) {
            if (candidate.isEmpty()) {
                continue;
            }
            List<Recipe> matched = deduplicate(byInput.apply(candidate));
            if (matched.isEmpty()) {
                continue;
            }
            Set<RecipeIdentity> keys = recipeIdentities(matched);
            if (narrowed == null) {
                narrowed = matched;
                narrowedKeys = keys;
            } else if (!narrowedKeys.equals(keys)) {
                return List.of();
            }
        }
        return narrowed == null ? List.of() : narrowed;
    }

    /** Preserves first-seen order while deduplicating recipes with identical canonical identities. */
    public static List<Recipe> deduplicate(@Nullable List<Recipe> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return List.of();
        }
        var unique = new LinkedHashMap<RecipeIdentity, Recipe>(recipes.size());
        for (Recipe recipe : recipes) {
            if (recipe != null) {
                unique.putIfAbsent(recipeIdentity(recipe), recipe);
            }
        }
        return unique.isEmpty() ? List.of() : List.copyOf(unique.values());
    }

    private static Set<RecipeIdentity> recipeIdentities(List<Recipe> recipes) {
        var keys = new LinkedHashSet<RecipeIdentity>(recipes.size());
        for (Recipe recipe : recipes) {
            keys.add(recipeIdentity(recipe));
        }
        return keys;
    }

    /**
     * Deterministic synthetic EMI ID with leading {@code '/'} for one concrete dynamic machine
     * recipe row (e.g. {@code gt6ce:/arc_welder/focus/iron_block/0_<hash>}), derived directly from
     * the same canonical {@link RecipeIdentity} used by {@link #deduplicate}.
     */
    public static ResourceLocation dynamicRecipeId(String familyId, Recipe recipe, int index) {
        String outputHint = "recipe";
        if (recipe.itemOutputs != null) {
            for (ItemStack out : recipe.itemOutputs) {
                if (out != null && !out.isEmpty()) {
                    outputHint = BuiltInRegistries.ITEM.getKey(out.getItem()).getPath();
                    break;
                }
            }
        }
        if ("recipe".equals(outputHint) && recipe.fluidOutputs != null) {
            for (FluidAmount fluid : recipe.fluidOutputs) {
                if (fluid != null && !fluid.isEmpty()) {
                    outputHint = BuiltInRegistries.FLUID.getKey(fluid.fluid()).getPath();
                    break;
                }
            }
        }
        String hash =
                Integer.toUnsignedString(formatIdentity(recipeIdentity(recipe)).hashCode(), 36);
        return Mc.gregtechId("/" + familyId + "/focus/" + outputHint + "/" + index + "_" + hash);
    }

    static String recipeSignature(Recipe recipe) {
        return formatIdentity(recipeIdentity(recipe));
    }

    private static RecipeIdentity recipeIdentity(Recipe recipe) {
        return new RecipeIdentity(
                recipe.energyPerTick,
                recipe.durationTicks,
                recipe.specialValue,
                itemInputIdentities(recipe),
                fluidInputIdentities(recipe),
                itemOutputIdentities(recipe),
                fluidOutputIdentities(recipe));
    }

    private static List<ItemSlotIdentity> itemInputIdentities(Recipe recipe) {
        if (recipe.itemInputs == null || recipe.itemInputs.length == 0) {
            return List.of();
        }
        var keys = new ArrayList<ItemSlotIdentity>(recipe.itemInputs.length);
        for (int i = 0; i < recipe.itemInputs.length; i++) {
            ItemStack stack = recipe.itemInputs[i];
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            keys.add(new ItemSlotIdentity(
                    BuiltInRegistries.ITEM.getKey(stack.getItem()),
                    stack.getCount(),
                    StackData.hasAnyData(stack) ? StackData.dataKey(stack) : null,
                    recipe.isCatalystInput(i),
                    10000,
                    canonicalItemChoices(recipe.itemChoices(i))));
        }
        return keys.isEmpty() ? List.of() : List.copyOf(keys);
    }

    private static List<ItemSlotIdentity> itemOutputIdentities(Recipe recipe) {
        if (recipe.itemOutputs == null || recipe.itemOutputs.length == 0) {
            return List.of();
        }
        var keys = new ArrayList<ItemSlotIdentity>(recipe.itemOutputs.length);
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            ItemStack stack = recipe.itemOutputs[i];
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            keys.add(new ItemSlotIdentity(
                    BuiltInRegistries.ITEM.getKey(stack.getItem()),
                    stack.getCount(),
                    StackData.hasAnyData(stack) ? StackData.dataKey(stack) : null,
                    false,
                    recipe.getOutputChance(i),
                    null));
        }
        return keys.isEmpty() ? List.of() : List.copyOf(keys);
    }

    private static List<FluidSlotIdentity> fluidInputIdentities(Recipe recipe) {
        if (recipe.fluidInputs == null || recipe.fluidInputs.length == 0) {
            return List.of();
        }
        var keys = new ArrayList<FluidSlotIdentity>(recipe.fluidInputs.length);
        for (int i = 0; i < recipe.fluidInputs.length; i++) {
            FluidAmount fluid = recipe.fluidInputs[i];
            if (fluid == null || fluid.isEmpty()) {
                continue;
            }
            int mode = recipe.isCatalystFluidInput(i)
                    ? FLUID_MODE_CATALYST
                    : recipe.isPresenceFluidInput(i) ? FLUID_MODE_PRESENCE : FLUID_MODE_NORMAL;
            keys.add(new FluidSlotIdentity(
                    BuiltInRegistries.FLUID.getKey(fluid.fluid()),
                    fluid.amount(),
                    FluidCompat.dataKey(fluid),
                    mode,
                    canonicalFluidChoices(recipe.fluidChoices(i))));
        }
        return keys.isEmpty() ? List.of() : List.copyOf(keys);
    }

    private static List<FluidSlotIdentity> fluidOutputIdentities(Recipe recipe) {
        if (recipe.fluidOutputs == null || recipe.fluidOutputs.length == 0) {
            return List.of();
        }
        var keys = new ArrayList<FluidSlotIdentity>(recipe.fluidOutputs.length);
        for (FluidAmount fluid : recipe.fluidOutputs) {
            if (fluid == null || fluid.isEmpty()) {
                continue;
            }
            keys.add(new FluidSlotIdentity(
                    BuiltInRegistries.FLUID.getKey(fluid.fluid()),
                    fluid.amount(),
                    FluidCompat.dataKey(fluid),
                    FLUID_MODE_NORMAL,
                    null));
        }
        return keys.isEmpty() ? List.of() : List.copyOf(keys);
    }

    private static @Nullable CanonicalChoices canonicalItemChoices(@Nullable InputChoices<Item> choices) {
        if (choices == null) {
            return null;
        }
        var values = new TreeSet<ResourceLocation>(Comparator.naturalOrder());
        for (Item item : choices.values()) {
            values.add(BuiltInRegistries.ITEM.getKey(item));
        }
        var tags = new TreeSet<ResourceLocation>(Comparator.naturalOrder());
        for (TagKey<Item> tag : choices.tags()) {
            tags.add(tag.location());
        }
        return new CanonicalChoices(List.copyOf(values), List.copyOf(tags));
    }

    private static @Nullable CanonicalChoices canonicalFluidChoices(@Nullable InputChoices<Fluid> choices) {
        if (choices == null) {
            return null;
        }
        var values = new TreeSet<ResourceLocation>(Comparator.naturalOrder());
        for (Fluid fluid : choices.values()) {
            values.add(BuiltInRegistries.FLUID.getKey(fluid));
        }
        var tags = new TreeSet<ResourceLocation>(Comparator.naturalOrder());
        for (TagKey<Fluid> tag : choices.tags()) {
            tags.add(tag.location());
        }
        return new CanonicalChoices(List.copyOf(values), List.copyOf(tags));
    }

    private static String formatIdentity(RecipeIdentity identity) {
        var sb = new StringBuilder(128);
        sb.append(identity.energyPerTick()).append('@').append(identity.durationTicks());
        if (identity.specialValue() != 0L) {
            sb.append("|sp:").append(identity.specialValue());
        }
        sb.append("|in:");
        for (ItemSlotIdentity slot : identity.itemInputs()) {
            if (slot.catalyst()) {
                sb.append("C:");
            }
            sb.append(slot.itemId()).append('x').append(slot.count());
            if (slot.dataKey() != null) {
                sb.append('#').append(slot.dataKey());
            }
            appendCanonicalChoices(sb, slot.choices());
            sb.append(';');
        }
        sb.append("|fin:");
        for (FluidSlotIdentity slot : identity.fluidInputs()) {
            if (slot.mode() == FLUID_MODE_CATALYST) {
                sb.append("C:");
            } else if (slot.mode() == FLUID_MODE_PRESENCE) {
                sb.append("P:");
            }
            sb.append(slot.fluidId()).append('x').append(slot.amount());
            if (slot.dataKey() != null) {
                sb.append('#').append(slot.dataKey());
            }
            appendCanonicalChoices(sb, slot.choices());
            sb.append(';');
        }
        sb.append("|out:");
        for (ItemSlotIdentity slot : identity.itemOutputs()) {
            sb.append(slot.itemId()).append('x').append(slot.count());
            if (slot.dataKey() != null) {
                sb.append('#').append(slot.dataKey());
            }
            if (slot.chance() != 10000) {
                sb.append('@').append(slot.chance());
            }
            sb.append(';');
        }
        if (!identity.fluidOutputs().isEmpty()) {
            sb.append("|fout:");
            for (FluidSlotIdentity slot : identity.fluidOutputs()) {
                sb.append(slot.fluidId()).append('x').append(slot.amount());
                if (slot.dataKey() != null) {
                    sb.append('#').append(slot.dataKey());
                }
                sb.append(';');
            }
        }
        return sb.toString();
    }

    private static void appendCanonicalChoices(StringBuilder sb, @Nullable CanonicalChoices choices) {
        if (choices == null) {
            return;
        }
        sb.append('[');
        for (ResourceLocation value : choices.values()) {
            sb.append(value).append(',');
        }
        for (ResourceLocation tag : choices.tags()) {
            sb.append('#').append(tag).append(',');
        }
        sb.append(']');
    }
}

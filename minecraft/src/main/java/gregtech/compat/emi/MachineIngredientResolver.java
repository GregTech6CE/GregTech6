package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerDisplayBinding;
import gregtech.engine.material.MaterialDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** One cache per EMI reload; mutable amounts/chances are copied, alias lists are shared. */
final class MachineIngredientResolver {
    private final EmiItemCandidates candidates;
    private final Map<List<ItemStack>, MaterialUnitEmiRecipe> unitPages;

    MachineIngredientResolver(EmiItemCandidates candidates, Map<List<ItemStack>, MaterialUnitEmiRecipe> unitPages) {
        this.candidates = candidates;
        this.unitPages = unitPages;
    }

    private final Map<Item, EmiIngredient> plain = new IdentityHashMap<>();
    private final Map<List<ItemStack>, List<EmiStack>> unitAliases = new IdentityHashMap<>();

    private record FluidGroupKey(InputChoices<Fluid> group, long amount) {}

    private record FluidCandidates(List<EmiStack> fluids, List<EmiStack> containers) {}

    private final Map<FluidAmount, FluidCandidates> fluidAliases = new java.util.HashMap<>();
    private final Map<FluidGroupKey, FluidCandidates> fluidGroupAliases = new java.util.HashMap<>();

    void addFluidInputs(Recipe recipe, List<EmiIngredient> inputs, List<EmiIngredient> catalysts) {
        for (int i = 0; i < recipe.fluidInputs.length; i++) {
            var fluid = recipe.fluidInputs[i];
            if (fluid == null || fluid.isEmpty()) continue;
            var choices = fluidCandidates(recipe, i);
            if (choices.fluids().isEmpty()) continue;
            // EMI's tree reads the ingredient amount, its inventory check reads each stack amount.
            EmiIngredient volume = choices.fluids().size() == 1
                    ? choices.fluids().get(0).copy()
                    : new MachineEmiIngredient(choices.fluids(), fluid.amount());
            (recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i) ? catalysts : inputs).add(volume);
            // Both lists are indexed for U lookup. Buckets are search keys, never mB alternatives.
            if (!choices.containers().isEmpty()) catalysts.add(EmiSlots.candidates(choices.containers(), 1));
        }
    }

    private FluidCandidates fluidCandidates(Recipe recipe, int index) {
        var fluid = recipe.fluidInputs[index];
        var group = recipe.fluidChoices(index);
        if (group == null) return fluidAliases.computeIfAbsent(fluid, single -> candidates(List.of(single)));
        return fluidGroupAliases.computeIfAbsent(
                new FluidGroupKey(group, fluid.amount()),
                ignored -> candidates(recipe.viewerFluidInputAlternatives(index)));
    }

    private static FluidCandidates candidates(List<FluidAmount> members) {
        var fluids = new java.util.LinkedHashSet<EmiStack>();
        var containers = new java.util.LinkedHashSet<EmiStack>();
        for (var member : members) {
            fluids.add(EmiBridge.fluidStack(member));
            for (var container : FluidContainerDisplayBinding.containers(member))
                containers.add(EmiStack.of(container));
        }
        return new FluidCandidates(List.copyOf(fluids), List.copyOf(containers));
    }

    EmiIngredient ingredient(RecipeMap map, Recipe recipe, int index) {
        var unit = recipe.materialInputDisplay(index);
        if (unit != null) {
            var stack = recipe.itemInputs[index];
            var inputs = map.viewerMaterialInputs(recipe, unit);
            var aliases = unitAliases.computeIfAbsent(inputs, members -> {
                var all = new ArrayList<EmiStack>();
                all.add(EmiStack.of(stack.copyWithCount(1)));
                all.addAll(candidates.of(members));
                return EmiSlots.distinct(all);
            });
            return new MaterialUnitEmiIngredient(
                    EmiStack.of(stack.copyWithCount(1)), aliases, unit, unitPages.get(inputs));
        }
        if (recipe.itemTag(index) != null)
            return EmiIngredient.of(recipe.itemTag(index), recipe.itemInputs[index].getCount());
        var choices = recipe.viewerInputAlternatives(index);
        if (recipe.hasItemAlternatives(index)) {
            if (choices.isEmpty()) return EmiStack.EMPTY;
            if (choices.size() == 1) return EmiStack.of(choices.get(0));
            // Group members are fresh stacks. Normalize before sharing so only the slot owns its count.
            choices.forEach(stack -> stack.setCount(1));
            var options = candidates.of(choices);
            return EmiSlots.candidates(options, recipe.itemInputs[index].getCount());
        }
        if (choices.isEmpty() && (recipe.exactItemInputs || recipe.hasItemInputGuard(index)))
            return EmiStack.of(recipe.itemInputs[index]);
        if (choices.isEmpty()) return ingredient(recipe.itemInputs[index]);
        var expanded = new ArrayList<ItemStack>();
        for (var stack : choices) {
            if (!recipe.exactItemInputs && !recipe.hasItemInputGuard(index)) {
                var preferred = gregtech.engine.material.MaterialUnification.canonical(stack);
                if (preferred.getItem() != stack.getItem()) expanded.add(preferred.copyWithCount(1));
            }
            expanded.add(stack.copyWithCount(1));
        }
        return EmiSlots.candidates(candidates.of(expanded), recipe.itemInputs[index].getCount());
    }

    EmiIngredient ingredient(ItemStack stack) {
        if (gregtech.bridge.stack.StackData.hasAnyData(stack)) return create(stack);
        return plain.computeIfAbsent(stack.getItem(), item -> create(new ItemStack(item)))
                .copy()
                .setAmount(stack.getCount());
    }

    private static EmiIngredient create(ItemStack stack) {
        var aliases = MaterialDisplayBinding.alternatives(stack);
        var preferred = gregtech.engine.material.MaterialUnification.canonical(stack);
        boolean unified = preferred.getItem() != stack.getItem();
        if (aliases.isEmpty() && !unified) return EmiStack.of(stack);
        var alternatives = new ArrayList<EmiStack>(aliases.size() + 1);
        if (unified) alternatives.add(EmiStack.of(preferred.copyWithCount(1)));
        alternatives.add(EmiStack.of(stack.copyWithCount(1)));
        for (var alias : aliases) alternatives.add(EmiStack.of(alias.copyWithCount(1)));
        return EmiSlots.candidates(alternatives, stack.getCount());
    }
}

package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.compat.common.ViewerCandidates;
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

    private record FluidCandidates(List<EmiStack> fluids, List<EmiStack> containers) {}

    private final Map<FluidAmount, FluidCandidates> fluidAliases = new java.util.HashMap<>();
    private final Map<InputChoices<Fluid>, FluidCandidates> fluidGroupAliases = new java.util.HashMap<>();

    void addFluidInputs(Recipe recipe, List<EmiIngredient> inputs, List<EmiIngredient> catalysts) {
        for (int i = 0; i < recipe.fluidInputs.length; i++) {
            var fluid = recipe.fluidInputs[i];
            if (fluid == null || fluid.isEmpty()) continue;
            var choices = fluidCandidates(recipe, i);
            if (choices.fluids().isEmpty()) continue;
            EmiIngredient volume = EmiSlots.candidates(choices.fluids(), fluid.amount());
            (recipe.isCatalystFluidInput(i) || recipe.isPresenceFluidInput(i) ? catalysts : inputs).add(volume);
            // Both lists are indexed for U lookup. Buckets are search keys, never mB alternatives.
            if (!choices.containers().isEmpty()) catalysts.add(EmiSlots.candidates(choices.containers(), 1));
        }
    }

    private FluidCandidates fluidCandidates(Recipe recipe, int index) {
        var fluid = recipe.fluidInputs[index];
        var group = recipe.fluidChoices(index);
        if (group == null)
            return fluidAliases.computeIfAbsent(fluid.withAmount(1), single -> candidates(List.of(single)));
        return fluidGroupAliases.computeIfAbsent(
                group, ignored -> candidates(recipe.viewerFluidInputAlternatives(index)));
    }

    private static FluidCandidates candidates(List<FluidAmount> members) {
        var fluids = new java.util.LinkedHashSet<EmiStack>();
        var containers = new java.util.LinkedHashSet<EmiStack>();
        for (var member : members) {
            fluids.add(EmiBridge.fluidStack(member).setAmount(1));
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
        var choices = recipe.viewerInputAlternatives(index);
        if (recipe.itemChoices(index) != null) {
            // Tags and explicit groups both come from Recipe.itemInputMembers, as in the machine matcher.
            choices.forEach(stack -> stack.setCount(1));
            return EmiSlots.candidates(candidates.of(choices), recipe.itemInputs[index].getCount());
        }
        if (choices.isEmpty() && !recipe.allowsViewerAliases(index)) return EmiStack.of(recipe.itemInputs[index]);
        if (choices.isEmpty()) return ingredient(recipe.itemInputs[index]);
        var expanded = recipe.allowsViewerAliases(index) ? ViewerCandidates.withPreferred(choices) : choices;
        // EMI reads the slot amount for its tree. Mixed display amounts instead belong to each option.
        int count = recipe.itemInputs[index].getCount();
        if (count > 1 && expanded.stream().allMatch(stack -> stack.getCount() == count)) {
            expanded.forEach(stack -> stack.setCount(1));
            return EmiSlots.candidates(candidates.of(expanded), count);
        }
        return EmiSlots.candidates(candidates.of(expanded), 1);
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

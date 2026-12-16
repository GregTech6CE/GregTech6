package gregtech.compat.emi;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.engine.material.MaterialDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** One cache per EMI reload; mutable amounts/chances are copied, alias lists are shared. */
final class MachineEmiIngredients {
    private final EmiItemCandidates candidates;
    private final Map<List<ItemStack>, MaterialUnitEmiRecipe> unitPages;

    MachineEmiIngredients(EmiItemCandidates candidates, Map<List<ItemStack>, MaterialUnitEmiRecipe> unitPages) {
        this.candidates = candidates;
        this.unitPages = unitPages;
    }
    private final Map<Item, EmiIngredient> plain = new IdentityHashMap<>();
    private final Map<List<ItemStack>, List<EmiStack>> unitAliases = new IdentityHashMap<>();
    private record FluidKey(Fluid fluid, Object data, int amount) {}
    private record FluidGroupKey(InputChoices<Fluid> group, int amount) {}
    // Container aliases are one bucket even when the native fluid amount is larger; keep that ratio.
    private final Map<FluidKey, List<EmiStack>> fluidAliases = new java.util.HashMap<>();
    private final Map<FluidGroupKey, List<EmiStack>> fluidGroupAliases = new java.util.HashMap<>();

    EmiIngredient fluidIngredient(gregtech.engine.recipe.Recipe recipe, int index) {
        var fluid = recipe.fluidInputs[index];
        List<EmiStack> aliases;
        var group = recipe.fluidChoices(index);
        if (group != null) {
            aliases = fluidGroupAliases.computeIfAbsent(new FluidGroupKey(group, fluid.getAmount()), ignored -> {
                var choices = new java.util.LinkedHashSet<EmiStack>();
                for (var member : recipe.viewerFluidInputAlternatives(index)) choices.addAll(fluidAliases(member));
                return List.copyOf(choices);
            });
        } else aliases = fluidAliases(fluid);
        return aliases.isEmpty() ? EmiStack.EMPTY : new MachineEmiIngredient(aliases, 1);
    }
    private List<EmiStack> fluidAliases(FluidStack fluid) {
//? if >=1.21.1 {
        /*var key = new FluidKey(fluid.getFluid(), fluid.getComponentsPatch(), fluid.getAmount());
*///?} else {
        var key = new FluidKey(fluid.getFluid(), fluid.getTag() == null ? null : fluid.getTag().copy(), fluid.getAmount());
//?}
        return fluidAliases.computeIfAbsent(key, ignored -> {
            var choices = new java.util.LinkedHashSet<EmiStack>();
//? if >=1.21.1 {
            /*choices.add(EmiStack.of(fluid.getFluid(), fluid.getComponentsPatch(), fluid.getAmount()));
*///?} else {
            choices.add(EmiStack.of(fluid.getFluid(), fluid.getTag(), fluid.getAmount()));
//?}
            for (var container : gregtech.engine.fluid.FluidContainerDisplayBinding.containers(fluid)) choices.add(EmiStack.of(container));
            return List.copyOf(choices);
        });
    }
    EmiIngredient ingredient(RecipeMap map, Recipe recipe, int index, boolean visible) {
        var unit = recipe.materialInputDisplay(index);
        if (unit != null) {
            var stack = recipe.itemInputs[index];
            var inputs = map.viewerMaterialInputs(recipe, unit);
            var aliases = unitAliases.computeIfAbsent(inputs, members -> {
                var all = new ArrayList<EmiStack>();
                all.add(EmiStack.of(stack.copyWithCount(1)));
                all.addAll(candidates.of(members));
                return List.copyOf(all);
            });
            return new MaterialUnitEmiIngredient(EmiStack.of(stack.copyWithCount(1)), aliases, unit,
                    unitPages.get(inputs));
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
            int count = recipe.itemInputs[index].getCount();
            // Only the visible slot needs EMI's native list for R and click navigation.
            return visible ? EmiIngredient.of(options, count) : new MachineEmiIngredient(options, count);
        }
        if (choices.isEmpty() && (recipe.exactItemInputs || recipe.hasItemInputGuard(index))) return EmiStack.of(recipe.itemInputs[index]);
        if (choices.isEmpty()) return ingredient(recipe.itemInputs[index]);
        var expanded = new ArrayList<ItemStack>();
        for (var stack : choices) {
            if (!recipe.exactItemInputs && !recipe.hasItemInputGuard(index)) {
                var preferred = gregtech.engine.material.MaterialUnification.canonical(stack);
                if (preferred.getItem() != stack.getItem()) expanded.add(preferred.copyWithCount(1));
            }
            expanded.add(stack.copyWithCount(1));
        }
        return new MachineEmiIngredient(candidates.of(expanded), recipe.itemInputs[index].getCount());
    }
    EmiIngredient ingredient(ItemStack stack) {
        if (gregtech.engine.stack.StackData.hasAnyData(stack)) return create(stack);
        return plain.computeIfAbsent(stack.getItem(), item -> create(new ItemStack(item)))
                .copy().setAmount(stack.getCount());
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
        return new MachineEmiIngredient(alternatives, stack.getCount());
    }
}

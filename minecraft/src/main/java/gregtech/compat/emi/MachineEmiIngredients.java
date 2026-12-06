package gregtech.compat.emi;

import gregtech.compat.common.MaterialUnitAliases;
import gregtech.content.recipe.CrucibleDisplayItems;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.stack.StackData;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

    MachineEmiIngredients(EmiItemCandidates candidates) {
        this.candidates = candidates;
    }
    private final Map<Item, EmiIngredient> plain = new IdentityHashMap<>();
    private final Map<Item, Map<List<ItemStack>, List<EmiStack>>> unitAliases = new IdentityHashMap<>();
    private final Map<List<ItemStack>, List<EmiStack>> unitPhysicalAliases = new IdentityHashMap<>();
    private final Map<Item, List<EmiStack>> crucibleOutputAliases = new IdentityHashMap<>();
    private final Map<Item, List<EmiStack>> crucibleInputAliases = new IdentityHashMap<>();
    private Map<ItemMaterialForm, List<Item>> formAliases;
    private record FluidKey(net.minecraft.world.level.material.Fluid fluid, Object data, int amount) {}
    private record FluidTagKey(net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> tag, int amount) {}
    // Container aliases are one bucket even when the native fluid amount is larger; keep that ratio.
    private final Map<FluidKey, java.util.List<EmiStack>> fluidAliases = new java.util.HashMap<>();
    private final Map<FluidTagKey, java.util.List<EmiStack>> fluidTagAliases = new java.util.HashMap<>();
    private final Map<net.minecraft.tags.TagKey<Item>, EmiIngredient> unitTags = new java.util.HashMap<>();

    EmiIngredient fluidIngredient(gregtech.engine.recipe.Recipe recipe, int index) {
        var fluid = recipe.fluidInputs[index];
        java.util.List<EmiStack> aliases;
        var tag = recipe.fluidTag(index);
        if (tag != null) {
            aliases = fluidTagAliases.computeIfAbsent(new FluidTagKey(tag, fluid.getAmount()), ignored -> {
                var choices = new java.util.LinkedHashSet<EmiStack>();
                for (var holder : net.minecraft.core.registries.BuiltInRegistries.FLUID.getTagOrEmpty(tag))
                    if (holder.value() != net.minecraft.world.level.material.Fluids.EMPTY)
                        choices.addAll(fluidAliases(new FluidStack(holder.value(), fluid.getAmount())));
                return java.util.List.copyOf(choices);
            });
        } else aliases = fluidAliases(fluid);
        return aliases.isEmpty() ? EmiStack.EMPTY : new MachineEmiIngredient(aliases, 1);
    }
//? if >=1.21.1 {
    /*private java.util.List<EmiStack> fluidAliases(net.neoforged.neoforge.fluids.FluidStack fluid) {
        var key = new FluidKey(fluid.getFluid(), fluid.getComponentsPatch(), fluid.getAmount());
*///?} else {
    private java.util.List<EmiStack> fluidAliases(net.minecraftforge.fluids.FluidStack fluid) {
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
            return java.util.List.copyOf(choices);
        });
    }
    EmiIngredient ingredient(Recipe recipe, int index) {
        var unit = recipe.materialInputDisplay(index);
        if (unit != null) {
            var stack = recipe.itemInputs[index];
            var icon = EmiStack.of(stack.copyWithCount(1));
            var aliases = unitAliases(stack, icon, unit);
            return new MaterialUnitEmiIngredient(icon, aliases, unit,
                    unit.tag() == null ? null : unitTags.computeIfAbsent(unit.tag(), EmiIngredient::of));
        }
        if (recipe.itemTag(index) != null)
            return EmiIngredient.of(recipe.itemTag(index), recipe.itemInputs[index].getCount());
        var choices = recipe.viewerInputAlternatives(index);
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
        if (StackData.hasAnyData(stack)) return create(stack);
        return plain.computeIfAbsent(stack.getItem(), item -> create(new ItemStack(item)))
                .copy().setAmount(stack.getCount());
    }

    EmiIngredient crucibleInput(ItemStack stack) {
        if (StackData.hasAnyData(stack)) {
            var search = new ArrayList<EmiStack>();
            search.add(EmiStack.of(stack.copyWithCount(1)));
            for (var alias : CrucibleDisplayItems.aliases(stack)) search.add(EmiStack.of(alias));
            return new MachineEmiIngredient(search, stack.getCount());
        }
        var search = crucibleInputAliases.computeIfAbsent(stack.getItem(), item -> {
            var aliases = crucibleAliases(new ItemStack(item));
            var all = new ArrayList<EmiStack>(aliases.size() + 1);
            all.add(EmiStack.of(new ItemStack(item)));
            all.addAll(aliases);
            return List.copyOf(all);
        });
        return new MachineEmiIngredient(search, stack.getCount());
    }

    List<EmiStack> crucibleAliases(ItemStack stack) {
        if (StackData.hasAnyData(stack)) {
            var aliases = CrucibleDisplayItems.aliases(stack);
            if (aliases.isEmpty()) return List.of();
            var result = new ArrayList<EmiStack>(aliases.size());
            for (var alias : aliases) result.add(EmiStack.of(alias));
            return List.copyOf(result);
        }
        return crucibleOutputAliases.computeIfAbsent(stack.getItem(), item -> {
            var aliases = CrucibleDisplayItems.aliases(new ItemStack(item));
            if (aliases.isEmpty()) return List.of();
            var result = new ArrayList<EmiStack>(aliases.size());
            for (var alias : aliases) result.add(EmiStack.of(alias));
            return List.copyOf(result);
        });
    }

    private List<EmiStack> unitAliases(ItemStack stack, EmiStack icon, Recipe.MaterialInputDisplay unit) {
        var alternatives = unit.alternatives();
        if (StackData.hasAnyData(stack)) return buildUnitAliases(icon, physicalUnitAliases(alternatives));
        return unitAliases
                .computeIfAbsent(stack.getItem(), ignored -> new IdentityHashMap<>())
                .computeIfAbsent(alternatives, ignored -> buildUnitAliases(icon, physicalUnitAliases(alternatives)));
    }

    private List<EmiStack> physicalUnitAliases(List<ItemStack> alternatives) {
        return unitPhysicalAliases.computeIfAbsent(alternatives, list -> {
            var physical = MaterialUnitAliases.physicalAlternatives(list, formAliases());
            if (physical.isEmpty()) return List.of();
            var result = new ArrayList<EmiStack>(physical.size());
            for (var stack : physical) result.add(EmiStack.of(stack));
            return List.copyOf(result);
        });
    }

    private static List<EmiStack> buildUnitAliases(EmiStack icon, List<EmiStack> physical) {
        var all = new ArrayList<EmiStack>(physical.size() + 1);
        all.add(icon);
        for (var stack : physical) {
            if (!stack.equals(icon)) all.add(stack);
        }
        return List.copyOf(all);
    }

    private Map<ItemMaterialForm, List<Item>> formAliases() {
        if (formAliases == null) formAliases = ItemMaterialForms.aliases();
        return formAliases;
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

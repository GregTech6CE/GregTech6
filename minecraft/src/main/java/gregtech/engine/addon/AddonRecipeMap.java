package gregtech.engine.addon;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.addon.recipe.RecipeOutputChances;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.MachineRecipeAdapter;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeKeptInputs;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;

/** Live view of the map resolved by the addon lookup. */
final class AddonRecipeMap implements AddonRecipes.RecipeMap {
    private final RecipeMap map;

    AddonRecipeMap(RecipeMap map) {
        this.map = map;
    }

    @Override
    public String name() {
        return map.internalName;
    }

    private ItemStack[] checkedOutputs(AddonRecipes.Line line) {
        ItemStack[] outputs = line.itemOutputs();
        ExclusiveOutputMaps.requireRow(map, outputs);
        return outputs;
    }

    @Override
    public AddonRecipes.Line add(AddonRecipes.Line line) {
        return add(line, checkedOutputs(line));
    }

    private AddonRecipes.Line add(AddonRecipes.Line line, ItemStack[] outputs) {
        Recipe recipe = recipe(line, outputs);
        if (!line.materialInputs().isEmpty()) {
            var entry = line.materialInputs().entrySet().iterator().next();
            recipe = MachineRecipeAdapter.addMaterial(
                    map, recipe, entry.getKey(), entry.getValue(), MachineRecipeAdapter.SOURCE_ADDON);
        } else {
            recipe = MachineRecipeAdapter.addStatic(map, recipe, MachineRecipeAdapter.SOURCE_ADDON);
        }
        return recipe == null ? null : line(recipe);
    }

    @Override
    public AddonRecipes.Line addMaterial(AddonRecipes.Line line, int inputIndex, MaterialUnitIngredient ingredient) {
        ItemStack[] outputs = checkedOutputs(line);
        return add(line.withMaterialInput(inputIndex, ingredient), outputs);
    }

    @Override
    public AddonRecipes.Line addDisplay(AddonRecipes.Line line) {
        if (!line.materialInputs().isEmpty())
            throw new IllegalArgumentException("Register material rules with add or addMaterial");
        Recipe recipe = MachineRecipeAdapter.addStatic(
                map,
                recipe(line, checkedOutputs(line)),
                MachineRecipeAdapter.SOURCE_ADDON,
                RecipeMap.Registration.DISPLAY);
        return recipe == null ? null : line(recipe);
    }

    @Override
    public AddonRecipes.Line collision(AddonRecipes.Line line) {
        if (!line.materialInputs().isEmpty()) return null;
        Recipe recipe = map.findCollision(recipe(line, line.itemOutputs()));
        return recipe == null ? null : line(recipe);
    }

    @Override
    public boolean hasItemInput(ItemStack stack) {
        return stack != null && !stack.isEmpty() && map.containsInput(stack);
    }

    @Override
    public void addDynamic(AddonRecipes.Dynamic provider) {
        if (provider == null) throw new IllegalArgumentException("dynamic recipe provider");
        MachineRecipeAdapter.addDynamic(map, MachineRecipeAdapter.ADDON_DYNAMIC_PRIORITY, (items, fluids) -> {
            AddonRecipes.Line line = provider.find(itemSnapshot(items), toAddonFluids(fluids));
            if (line == null) return null;
            if (!line.materialInputs().isEmpty())
                throw new IllegalArgumentException(
                        "Dynamic providers must return a concrete batch; register material rules with addMaterial");
            return recipe(line, line.itemOutputs());
        });
    }

    @Override
    public AddonRecipes.Line find(
            List<ItemStack> items,
            List<AddonFluidStack> fluids,
            boolean needsOutputs,
            int inputSlots,
            int outputSlots) {
        Recipe recipe =
                map.findRecipe(itemSnapshot(items), fromAddonFluids(fluids), needsOutputs, inputSlots, outputSlots);
        return recipe == null ? null : line(recipe);
    }

    private static List<ItemStack> itemSnapshot(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) return List.of();
        List<ItemStack> copy = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) copy.add(stack == null ? null : stack.copy());
        return Collections.unmodifiableList(copy);
    }

    private static AddonFluidStack toAddonFluid(FluidAmount amount) {
        return amount == null || amount.isEmpty()
                ? AddonFluidStack.EMPTY
                : AddonFluidStack.of(amount.fluid(), amount.amountInt());
    }

    private static FluidAmount fromAddonFluid(AddonFluidStack stack) {
        return stack == null || stack.isEmpty() ? FluidAmount.EMPTY : FluidAmount.of(stack.fluid(), stack.amount());
    }

    private static List<AddonFluidStack> toAddonFluids(List<FluidAmount> amounts) {
        if (amounts == null || amounts.isEmpty()) return List.of();
        List<AddonFluidStack> copy = new ArrayList<>(amounts.size());
        for (FluidAmount amount : amounts) copy.add(toAddonFluid(amount));
        return Collections.unmodifiableList(copy);
    }

    private static List<FluidAmount> fromAddonFluids(List<AddonFluidStack> stacks) {
        if (stacks == null || stacks.isEmpty()) return List.of();
        List<FluidAmount> copy = new ArrayList<>(stacks.size());
        for (AddonFluidStack stack : stacks) copy.add(fromAddonFluid(stack));
        return Collections.unmodifiableList(copy);
    }

    private static AddonFluidStack[] toAddonArray(FluidAmount[] amounts) {
        if (amounts == null || amounts.length == 0) return new AddonFluidStack[0];
        AddonFluidStack[] stacks = new AddonFluidStack[amounts.length];
        for (int i = 0; i < amounts.length; i++) stacks[i] = toAddonFluid(amounts[i]);
        return stacks;
    }

    private static Recipe recipe(AddonRecipes.Line line, ItemStack[] outputs) {
        // Line.read preserves empty slots from stored rows. They cannot be submitted as new inputs.
        ItemStack[] inputs = line.itemInputs();
        for (int i = 0; i < inputs.length; i++) {
            ItemStack stack = inputs[i];
            RecipeKeptInputs.requirePositiveCount(stack.isEmpty() ? 0 : stack.getCount(), i);
        }
        AddonFluidStack[] rawFluidInputs = line.fluidInputs();
        FluidAmount[] fluidInputs = new FluidAmount[rawFluidInputs.length];
        for (int i = 0; i < rawFluidInputs.length; i++) {
            AddonFluidStack stack = rawFluidInputs[i];
            if (stack.isEmpty() || stack.fluid() == Fluids.EMPTY)
                throw new IllegalArgumentException("Fluid input " + i + " is empty");
            RecipeKeptInputs.requirePositiveFluid(stack.amount(), i);
            fluidInputs[i] = fromAddonFluid(stack);
        }
        AddonFluidStack[] rawFluidOutputs = line.fluidOutputs();
        FluidAmount[] fluidOutputs = new FluidAmount[rawFluidOutputs.length];
        for (int i = 0; i < rawFluidOutputs.length; i++) {
            fluidOutputs[i] = fromAddonFluid(rawFluidOutputs[i]);
        }
        int[] outputChances = line.outputChances();
        long[] chances = new long[outputChances.length];
        for (int i = 0; i < chances.length; i++) chances[i] = outputChances[i];
        var recipe = new Recipe(
                        inputs,
                        outputs,
                        chances,
                        fluidInputs,
                        fluidOutputs,
                        line.duration(),
                        line.energyPerTick(),
                        line.special())
                .withCatalystInputs(line.keptInputs())
                .withCatalystFluidInputs(line.keptFluidInputs())
                .withPresenceFluidInputs(line.presenceFluidInputs());
        line.itemChoices().forEach(recipe::withItemChoices);
        line.fluidChoices().forEach(recipe::withFluidChoices);
        return recipe;
    }

    private static AddonRecipes.Line line(Recipe recipe) {
        int outputs = recipe.itemOutputs == null ? 0 : recipe.itemOutputs.length;
        int[] chances = new int[outputs];
        for (int i = 0; i < outputs; i++)
            chances[i] = recipe.outputChances != null && i < recipe.outputChances.length
                    ? (int) recipe.outputChances[i]
                    : RecipeOutputChances.CERTAIN;
        var snapshot = AddonRecipes.Line.read(
                        recipe.itemInputs,
                        recipe.itemOutputs,
                        toAddonArray(recipe.fluidInputs),
                        toAddonArray(recipe.fluidOutputs),
                        recipe.durationTicks,
                        recipe.energyPerTick,
                        recipe.specialValue,
                        chances,
                        recipe.explicitCatalystInputs(),
                        recipe.explicitCatalystFluidInputs(),
                        recipe.explicitPresenceFluidInputs())
                .withInputChoices(recipe.itemChoices(), recipe.fluidChoices());
        for (var declaration : recipe.materialDeclarations.entrySet())
            snapshot = snapshot.withMaterialInput(declaration.getKey(), declaration.getValue());
        return snapshot;
    }
}

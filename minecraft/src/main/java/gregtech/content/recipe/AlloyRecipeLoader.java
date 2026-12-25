package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.InitializationStep;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/** Registers the original alloy table using literal source fluid names and millibuckets. */
public class AlloyRecipeLoader implements InitializationStep {
    private static final Logger LOGGER = LogUtils.getLogger();
    private int added, skipped;

    @Override
    public void run() {
        added = skipped = 0;
        for (var row : SourceAlloyRecipes.smelter()) register(MachineRecipeMaps.Smelter, row);
        for (var row : SourceAlloyRecipes.mixer()) register(MachineRecipeMaps.Mixer, row);

        crucibleAlloyingDisplay();

        LOGGER.info("[gregtech] Alloy recipes: {} added, {} skipped (unresolved or rejected)", added, skipped);
    }

    /**
     * Informational recipes for the Combination Smelting (crucible alloying) JEI tab:
     * one fake recipe per ALLOY material with composition data, shown with physical ingots or dust where available.
     * The actual conversion happens inside {@code SmeltingCrucibleBlockEntity}.
     */
    private void crucibleAlloyingDisplay() {
        int shown = 0;
        for (var reaction : gregtech.engine.machine.crucible.CrucibleReactions.allRecipes()) {
            List<net.minecraft.world.item.ItemStack> inputs = new ArrayList<>();
            boolean complete = reaction.yield() > 0 && reaction.yield() <= 64;
            for (var part : reaction.parts()) {
                if (part.ratio() > 64) {
                    complete = false;
                    break;
                }
                var stack = CrucibleDisplayItems.units(part.material(), (int) part.ratio());
                if (stack.isEmpty()) {
                    complete = false;
                    break;
                }
                inputs.add(stack);
            }
            if (!complete || inputs.isEmpty()) continue;
            var output = CrucibleDisplayItems.units(reaction.output(), (int) reaction.yield());
            if (output.isEmpty()) continue;
            MachineRecipeMaps.CrucibleAlloying.register(
                    RecipeBuilder.of(0, 0)
                            .itemInputs(inputs.toArray(RecipeMap.ZL_IS))
                            .itemOutputs(output)
                            .specialValue(reaction.requiredTemperature()),
                    RecipeMap.Registration.DISPLAY);
            shown++;
        }
        for (var item : new net.minecraft.world.item.Item[] {
            net.minecraft.world.item.Items.COAL, net.minecraft.world.item.Items.CHARCOAL
        }) {
            var carbon = CrucibleDisplayItems.units(gregtech.content.material.Materials.Carbon, 1);
            MachineRecipeMaps.CrucibleAlloying.register(
                    RecipeBuilder.of(0, 0)
                            .itemInputs(new net.minecraft.world.item.ItemStack(item, 2))
                            .itemOutputs(carbon)
                            .specialValue(1700),
                    RecipeMap.Registration.DISPLAY);
        }
        LOGGER.info("[gregtech] Crucible alloying display recipes: {}", shown);
    }

    private void register(RecipeMap map, SourceAlloyRecipes.Row row) {
        FluidAmount result = sourceFluid(row.output());
        if (result == null) {
            skipped++;
            return;
        }
        FluidAmount[] inputs = new FluidAmount[row.inputs().size()];
        for (int i = 0; i < inputs.length; i++) {
            inputs[i] = sourceFluid(row.inputs().get(i));
            if (inputs[i] == null) {
                skipped++;
                return;
            }
        }
        ItemStack[] itemInputs = RecipeMap.ZL_IS;
        if (row.selector() != 0) {
            var selector = GTTechnological.selectorTag(row.selector());
            if (selector == null) {
                skipped++;
                return;
            }
            itemInputs = new ItemStack[] {new ItemStack(selector, 1)};
        }
        // Native count-one selectors retain their identity. Every fixed source row has fluid gcd 1,
        // so this representation does not change the source's optimize=true coefficients or ticks.
        var recipe = RecipeBuilder.of(SourceAlloyRecipes.POWER, row.ticks())
                .optimize(true)
                .itemInputs(itemInputs)
                .fluidInputs(inputs)
                .fluidOutputs(result)
                .build();
        if (recipe == null) {
            skipped++;
            return;
        }
        if (row.selector() != 0) recipe.withCatalystInputs(0);
        // Keep normal collision rejection; never replace another producer's recipe.
        if (map.addRecipe(recipe) != null) added++;
        else skipped++;
    }

    /** Resolve the declared source fluid, not a material alias or a guessed GenMolten field. */
    private static FluidAmount sourceFluid(SourceAlloyRecipes.Amount amount) {
        String path = RegisteredFluids.sanitizePath(amount.fluidName());
        FluidAmount resolved = null;
        for (var field : RegisteredFluids.all().entrySet()) {
            if (!RegisteredFluids.sanitizePath(field.getValue().registryName()).equals(path)) continue;
            FluidAmount candidate = GTFluids.amount(field.getKey(), amount.millibuckets());
            if (candidate == null || candidate.isEmpty()) continue;
            // Multiple catalog fields are safe only when they bind to the same native fluid.
            if (resolved != null && resolved.fluid() != candidate.fluid()) return null;
            resolved = candidate;
        }
        return resolved;
    }
}

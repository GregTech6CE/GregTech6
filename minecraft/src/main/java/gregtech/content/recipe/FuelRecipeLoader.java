package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.InitializationStep;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.RecipeBuilder;
import org.slf4j.Logger;

/**
 * Fuel tables, ported from GT6 {@code Loader_Fuels}.
 *
 * <p>Convention (matching GT6's fuel maps): {@code mEUt} is negative (energy
 * produced per tick), {@code mDuration} is burn time in ticks for the listed input
 * amount, so total energy = {@code |EUt| * duration} per charge. Exhaust fluids
 * (CO2 / water / pahoehoe lava) are recipe outputs. Missing fluids skip silently.</p>
 *
 * <p>These rows stay static because their input is a fluid key, not a material item form;
 * {@link gregtech.engine.recipe.MaterialUnitRecipe} only applies to item-side rules. The
 * fluidized-bed charges are item forms and are published through that rule instead.</p>
 */
public class FuelRecipeLoader implements InitializationStep {
    private static final Logger LOGGER = LogUtils.getLogger();

    private int added, skipped, rejected;

    @Override
    public void run() {
        OriginalFluidBedRecipes.register();
        registerEngineFuels();
        registerTurbineFuel();
        for (var row : gregtech.content.recipe.OriginalFuelRecipeRows.ROWS)
            switch (row.kind()) {
                case "burn" -> burn(row.eut(), row.duration(), row.input());
                case "gas" ->
                    gas(
                            row.eut(),
                            row.duration(),
                            row.input(),
                            row.amount(),
                            rowFluid(row.output(), row.outputAmount()),
                            rowFluid(row.output2(), row.output2Amount()));
                case "hot" -> hot(row);
                default -> throw new IllegalStateException("Unknown original fuel kind " + row.kind());
            }

        OriginalSupplementalFuelRecipes.register();

        LOGGER.info(
                "[gregtech] Fuel tables: {} added, {} skipped (missing fluids), {} rejected", added, skipped, rejected);
    }

    private static FluidAmount rowFluid(String key, int amount) {
        return key == null ? null : key.equals("water") ? water(amount) : make(key, amount);
    }

    private void registerEngineFuels() {
        // Exact prepared catalog identity preserves dedicated and generated aliases without
        // mistaking a legacy registry name (ethanol/nitrofuel) for a Java field key.
        var seen = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<net.minecraft.world.level.material.Fluid, Boolean>());
        var entries = new java.util.TreeMap<>(gregtech.content.data.RegisteredFluids.all());
        for (var row : OriginalEngineFuelRows.ROWS) {
            boolean resolved = false;
            for (var entry : entries.entrySet()) {
                var definition = entry.getValue();
                boolean matches = row.category() != 0
                        ? definition.hasFlag(row.category())
                        : row.registryNames().contains(definition.registryName());
                if (!matches) continue;
                FluidAmount in = make(entry.getKey(), 1);
                if (in == null) continue;
                resolved = true;
                if (!seen.add(in.fluid())) continue;
                FluidAmount exhaust = co2(1);
                // Source's declared output is required; never silently turn it into fuel voiding.
                if (exhaust == null) {
                    skipped++;
                    continue;
                }
                record(FuelRecipeMaps.Engine.register(RecipeBuilder.of(-row.eut(), row.duration())
                        .optimize(true)
                        .fluidInputs(in)
                        .fluidOutputs(exhaust)));
            }
            if (!resolved) skipped++;
        }
    }

    /** Loader_Fuels: the turbine map's only original row, 160 mB steam -> 1 mB distilled water. */
    private void registerTurbineFuel() {
        FluidAmount steam = make("Steam", 160);
        FluidAmount distilledWater = make("DistW", 1);
        if (steam == null || distilledWater == null) {
            skipped++;
            return;
        }
        record(FuelRecipeMaps.Turbine.register(
                RecipeBuilder.of(-16, 5).optimize(true).fluidInputs(steam).fluidOutputs(distilledWater)));
    }

    private void gas(long eut, long duration, String key, int amount, FluidAmount out1, FluidAmount out2) {
        FluidAmount in = make(key, amount);
        if (in == null) {
            skipped++;
            return;
        }
        if (out1 != null && out2 != null) {
            record(FuelRecipeMaps.Gas.register(RecipeBuilder.of(-eut, duration)
                    .optimize(true)
                    .fluidInputs(in)
                    .fluidOutputs(out1, out2)));
        } else if (out1 != null) {
            record(FuelRecipeMaps.Gas.register(RecipeBuilder.of(-eut, duration)
                    .optimize(true)
                    .fluidInputs(in)
                    .fluidOutputs(out1)));
        } else {
            record(FuelRecipeMaps.Gas.register(
                    RecipeBuilder.of(-eut, duration).optimize(true).fluidInputs(in)));
        }
    }

    private void burn(long eut, long duration, String key) {
        FluidAmount in = make(key, 1);
        if (in == null) {
            skipped++;
            return;
        }
        FluidAmount exhaust = co2(1);
        if (exhaust != null) {
            record(FuelRecipeMaps.Burn.register(RecipeBuilder.of(-eut, duration)
                    .optimize(true)
                    .fluidInputs(in)
                    .fluidOutputs(exhaust)));
        } else {
            record(FuelRecipeMaps.Burn.register(
                    RecipeBuilder.of(-eut, duration).optimize(true).fluidInputs(in)));
        }
    }

    private void hot(gregtech.content.recipe.OriginalFuelRecipeRows.Row row) {
        FluidAmount in = make(row.input(), row.amount());
        FluidAmount out = rowFluid(row.output(), row.outputAmount());
        // A declared exhaust is part of the recipe: never turn a missing output into voiding fuel.
        if (in == null || row.output() != null && out == null) {
            skipped++;
            return;
        }
        if (out != null) {
            record(FuelRecipeMaps.Hot.register(RecipeBuilder.of(-row.eut(), row.duration())
                    .optimize(true)
                    .fluidInputs(in)
                    .fluidOutputs(out)));
        } else {
            record(FuelRecipeMaps.Hot.register(
                    RecipeBuilder.of(-row.eut(), row.duration()).optimize(true).fluidInputs(in)));
        }
    }

    private void record(gregtech.engine.recipe.Recipe recipe) {
        if (recipe == null) rejected++;
        else added++;
    }

    private static FluidAmount water(int mb) {
        return FluidAmount.of(net.minecraft.world.level.material.Fluids.WATER, mb);
    }

    private static FluidAmount co2(int mb) {
        return make("CarbonDioxide", mb);
    }

    /** FluidAmount from an FL registry key, or null when not registered. */
    private static FluidAmount make(String key, int mb) {
        // Original FL.Lava/Water reuse vanilla fluids and intentionally have no GT still holder.
        var fluid = GTFluids.amount(key, mb);
        return fluid.isEmpty() ? null : fluid;
    }
}

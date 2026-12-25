/* Copyright (c) 2026 GregTech-6 Team */
package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.world.level.material.Fluid;

/** Resolves original FL.list/category declarations against the actual prepared fluid catalog. */
final class OriginalSupplementalFuelRecipes {
    private OriginalSupplementalFuelRecipes() {}

    static void register() {
        var entries = new TreeMap<>(RegisteredFluids.all());
        Map<RecipeMap, Set<Fluid>> seen = new IdentityHashMap<>();
        for (var map : java.util.List.of(FuelRecipeMaps.Burn, FuelRecipeMaps.Gas)) {
            Set<Fluid> fluids = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var recipe : map.recipeRows)
                for (var input : recipe.fluidInputs) if (input != null && !input.isEmpty()) fluids.add(input.fluid());
            seen.put(map, fluids);
        }
        int added = 0;
        int skipped = 0;
        int rejected = 0;
        for (var row : OriginalSupplementalFuelRows.ROWS) {
            var map = switch (row.kind()) {
                case "burn" -> FuelRecipeMaps.Burn;
                case "gas" -> FuelRecipeMaps.Gas;
                default -> throw new IllegalArgumentException("Unknown original fuel map " + row.kind());
            };
            FluidAmount output = GTFluids.amount(row.output(), row.outputAmount());
            FluidAmount output2 =
                    row.output2() == null ? FluidAmount.EMPTY : GTFluids.amount(row.output2(), row.output2Amount());
            if (output == null || output.isEmpty() || output2 == null || row.output2() != null && output2.isEmpty()) {
                skipped++;
                continue;
            }
            boolean resolved = false;
            for (var entry : entries.entrySet()) {
                var definition = entry.getValue();
                if (!(row.category() != 0
                        ? definition.hasFlag(row.category())
                        : row.registryNames().contains(definition.registryName()))) continue;
                FluidAmount input = GTFluids.amount(entry.getKey(), row.amount());
                if (input == null || input.isEmpty()) continue;
                resolved = true;
                if (seen.get(map).contains(input.fluid())) continue;
                var recipe = output2.isEmpty()
                        ? map.register(RecipeBuilder.of(-row.eut(), row.duration())
                                .optimize(true)
                                .fluidInputs(input)
                                .fluidOutputs(output))
                        : map.register(RecipeBuilder.of(-row.eut(), row.duration())
                                .optimize(true)
                                .fluidInputs(input)
                                .fluidOutputs(output, output2));
                if (recipe == null) rejected++;
                else {
                    seen.get(map).add(input.fluid());
                    added++;
                }
            }
            if (!resolved) skipped++;
        }
        LogUtils.getLogger()
                .info(
                        "[gregtech] Supplemental Burn/Gas fuels: {} added, {} skipped (missing fluids), {} rejected",
                        added,
                        skipped,
                        rejected);
    }
}

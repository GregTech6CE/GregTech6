package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.WelderFamilyRecipeRows.Row;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's remaining Welder rows: {@code Loader_Recipes_Handlers}.
 * <p>
 * Beyond the machine casings (which {@link MachineCasingRecipes} owns), GT6 welds
 * </p>
 * <ul>
 *   <li>{@code ingot 2/3/4/5/9 + ST.tag(n) -> ingotDouble/Triple/Quadruple/Quintuple/blockSolid},
 *       </li>
 *   <li>{@code casingSmall 2 + tag2 -> plate},</li>
 *   <li>{@code bolt 4 + tag4 -> stick}, {@code bolt 8 + tag8 -> stickLong},
 *       {@code stick 2 + tag2 -> stickLong},</li>
 *   <li>{@code plateCurved 4 + ring 1 -> rotor} (/).</li>
 * </ul>
 * <p>
 * Every row exists twice in GT6: an easy-heatable pass with a fixed duration (16 ticks per material
 * unit) and a hard pass with the quality-scaled multiplier 64. GT6 keys that split on
 * {@code tEasyHeatable = Or(FURNACE)} — the port imports {@code FURNACE} through
 * {@code tools/extract_gt6_workability.py}, so both passes are registered for the materials that get
 * them in the original. The common conditions {@code SMITHABLE} / {@code FLAMMABLE.NOT} are material
 * properties in the port; GT6's {@code COATED.NOT} has no port counterpart and is noted in
 * {@link #skipped()}.
 */
public final class WelderFamilyRecipes {
    /** One registered welding row, for tests and reports. */
    public record Entry(String route, RecipeMap map, Recipe recipe) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<String> SKIPPED = List.of(
            "the plateCurved -> pipe rows (:324-328) belong to PipeRecipes, which resolves the block form",
            "GT6's COATED.NOT condition has no port counterpart; SMITHABLE and FLAMMABLE.NOT are applied");

    /** One GT6 row: input prefix, input count, optional second input, circuit tag, output. */
    private static final List<Row> ROWS = WelderFamilyRecipeRows.ROWS;

    private static boolean registered;

    private WelderFamilyRecipes() {}

    public static List<Entry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    public static List<String> skipped() {
        return SKIPPED;
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Welder family registered twice");
        registered = true;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (material.has(MaterialProperty.ANTIMATTER) || material.has(MaterialProperty.FLAMMABLE)) continue;
            if (!material.has(MaterialProperty.SMITHABLE)) continue;
            for (Row row : ROWS) weld(material, row);
        }
        Mc.logger()
                .info(
                        "Registered {} GT6 welder rows ({} GT6 rows skipped: {})",
                        ENTRIES.size(),
                        SKIPPED.size(),
                        SKIPPED);
        return ENTRIES.size();
    }

    private static void weld(GTMaterial material, Row row) {
        ItemStack input = GTItems.getStack(row.input(), material, row.inCount());
        ItemStack second =
                row.second() == null ? ItemStack.EMPTY : GTItems.getStack(row.second(), material, row.secondCount());
        ItemStack output = row.output() != null
                ? GTItems.getStack(row.output(), material, 1)
                : GTBlocks.getStack(row.blockOutput(), material);
        if (input.isEmpty() || output.isEmpty()) return;
        if (row.second() != null && second.isEmpty()) return;

        boolean easyHeatable = MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FURNACE);
        long unitsIn = row.inUnits();
        long units = Math.max(unitsIn, row.outUnits());
        // Easy pass: GT6 passes the duration explicitly (16 ticks per material unit).
        // Hard pass: RecipeMapHandlerPrefix#getCosts with multiplier 64.
        // Original easy rotor passes explicit16*4, not16*(4+ring1/4).
        long easyTicks = row.output() == MaterialPrefix.rotor ? 64L : 16L * unitsIn / gregtech.api.material.GTValues.U;
        long hardTicks = Math.max(
                1,
                (units * 64L * (material.getToolQuality() + 1) + gregtech.api.material.GTValues.U - 1)
                        / gregtech.api.material.GTValues.U);
        long ticks = easyHeatable ? Math.max(1, easyTicks) : hardTicks;

        ItemStack tag =
                row.circuit() <= 0 ? ItemStack.EMPTY : new ItemStack(GTTechnological.selectorTag(row.circuit()));
        Recipe recipe = tag.isEmpty()
                ? (second.isEmpty()
                        ? MachineRecipeMaps.Welder.register(RecipeBuilder.of(16, ticks)
                                .optimize(true)
                                .itemInputs(input)
                                .itemOutputs(output))
                        : MachineRecipeMaps.Welder.register(RecipeBuilder.of(16, ticks)
                                .optimize(true)
                                .itemInputs(input, second)
                                .itemOutputs(output)))
                : (second.isEmpty()
                        ? MachineRecipeMaps.Welder.register(RecipeBuilder.of(16, ticks)
                                .optimize(true)
                                .itemInputs(input, tag)
                                .itemOutputs(output))
                        : MachineRecipeMaps.Welder.register(RecipeBuilder.of(16, ticks)
                                .optimize(true)
                                .itemInputs(input, second, tag)
                                .itemOutputs(output)));
        if (recipe != null) {
            ENTRIES.add(new Entry(
                    row.input().getName() + " x" + row.inCount()
                            + (row.second() == null ? "" : " + " + row.second().getName() + " x" + row.secondCount())
                            + " -> "
                            + (row.output() != null
                                    ? row.output().getName()
                                    : row.blockOutput().getName())
                            + (easyHeatable ? " (easy)" : " (hard)"),
                    MachineRecipeMaps.Welder,
                    recipe));
        }
    }
}

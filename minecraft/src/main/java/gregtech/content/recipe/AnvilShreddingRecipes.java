package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.Recipe;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's Anvil shredding rows: {@code Loader_Recipes_Handlers}
 * ({@code RecipeMapHandlerPrefixShredding} in {@code RM.Anvil}).
 * <p>
 * These are the hand-grinding rows of the ore chain: an anvil (hammer) turns rock and ore chunks into
 * dust and dust piles before any machine exists. Eight external-prefix rows bind actual tagged items
 * through {@link ExternalOreProcessing} after tags load, rather than creating GT-owned items.
 * <p>
 * The {@code selfcrush()} condition is GT6's
 * {@code aMaterial.mTargetCrushing.mMaterial == aMaterial} ({@code OreDictMaterialCondition}),
 * modelled here with {@link GTMaterial#getTargetCrushingMaterial()}; {@code MORTAR} comes from the
 * workability import. GT6's {@code ST.emptySlot()} second input (the anvil slot has to stay empty) is
 * expressed as an empty stack in the second input slot, the idiom the port's other anvil rows use.
 * {@code StoneAndToolSurvivalRecipes} owns the independent {@code rockGt} row from
 * {@code Loader_Recipes_Handlers}; it is intentionally absent from this table.
 */
public final class AnvilShreddingRecipes {
    /** One registered anvil grinding row, for tests and reports. */
    public record Entry(String route, Recipe recipe) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<String> SKIPPED = List.of(
            "eight external-prefix rows (:158-165) bind actual external items through ExternalOreProcessing after"
                    + " tags");

    /** GT6 row; {@code selfCrush} mirrors GT6's selfcrush() condition, {@code mortar} its MORTAR flag. */
    private record Row(
            MaterialPrefix input,
            MaterialPrefix output,
            int outCount,
            MaterialPrefix byproduct,
            int byproductCount,
            boolean selfCrush,
            boolean mortar) {}

    private static final List<Row> ROWS = List.of(
            new Row(MaterialPrefix.oreRaw, MaterialPrefix.crushed, 1, MaterialPrefix.crushedTiny, 6, true, true),
            new Row(MaterialPrefix.crushed, MaterialPrefix.dust, 1, MaterialPrefix.dustDiv72, 9, false, true),
            new Row(MaterialPrefix.crushedPurified, MaterialPrefix.dust, 1, MaterialPrefix.dustDiv72, 18, false, true),
            new Row(
                    MaterialPrefix.crushedCentrifuged,
                    MaterialPrefix.dust,
                    1,
                    MaterialPrefix.dustDiv72,
                    27,
                    false,
                    true),
            new Row(MaterialPrefix.crushedTiny, MaterialPrefix.dustDiv72, 9, null, 0, false, true),
            new Row(MaterialPrefix.crushedPurifiedTiny, MaterialPrefix.dustDiv72, 10, null, 0, false, true),
            new Row(MaterialPrefix.crushedCentrifugedTiny, MaterialPrefix.dustDiv72, 11, null, 0, false, true));

    private static boolean registered;

    private AnvilShreddingRecipes() {}

    public static List<Entry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    public static List<String> skipped() {
        return SKIPPED;
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Anvil shredding recipes registered twice");
        registered = true;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            if (material.has(MaterialProperty.ANTIMATTER)) continue;
            for (Row row : ROWS) grind(material, row);
        }
        Mc.logger()
                .info(
                        "Registered {} GT6 anvil shredding recipes ({} notes: {})",
                        ENTRIES.size(),
                        SKIPPED.size(),
                        SKIPPED);
        return ENTRIES.size();
    }

    private static void grind(GTMaterial material, Row row) {
        if (row.mortar() && !MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.MORTAR)) return;
        if (row.selfCrush() && material.getTargetCrushingMaterial() != material) return;
        ItemStack input = GTItems.getStack(row.input(), material, 1);
        var composition = ItemMaterialRegistry.base(input.getItem()).orElse(null);
        if (composition == null
                || ItemMaterialRegistry.recoveryRejection(input) != ItemMaterialRegistry.RecoveryRejection.ELIGIBLE
                || composition.components().size() != 1
                || composition.material().resolve() != material.resolve()) return;
        GTMaterial target = material.getTargetPulverMaterial().resolve();
        ItemStack output = GTItems.getStack(row.output(), target, row.outCount());
        ItemStack byproduct = row.byproduct() == null
                ? ItemStack.EMPTY
                : GTItems.getStack(row.byproduct(), target, row.byproductCount());
        if (input.isEmpty() || output.isEmpty()) return;
        if (row.byproduct() != null && byproduct.isEmpty()) return;
        // OP.setOreStats stores oreRaw mAmount=-1 and mWeight=2U. Handler costs use mAmount,
        // hence this row is governed by its15U/8 outputs (30*(quality+1)), not ore weight2U.
        long inputUnits =
                row.input() == MaterialPrefix.oreRaw ? -1 : row.input().getMaterialWeight();
        long units = Math.max(
                inputUnits,
                row.output().getMaterialWeight() * row.outCount()
                        + (row.byproduct() == null ? 0 : row.byproduct().getMaterialWeight() * row.byproductCount()));
        // GT6 Row 16 EU/t with multiplier 16 on the shredding handler.
        long duration = Math.max(1, (units * 16L * (material.getToolQuality() + 1) + GTValues.U - 1) / GTValues.U);
        // GT6's ST.emptySlot() second input (the second anvil slot has to stay empty). RecipeBuilder
        // rejects an empty stack ("declared input failed to resolve"), so the recipe is built directly
        // the way AnvilRecipeDefinitions does it — the anvil's 2-item minimum counts slots, not entries.
        Recipe recipe = new Recipe(
                        new ItemStack[] {input, ItemStack.EMPTY},
                        byproduct.isEmpty() ? new ItemStack[] {output} : new ItemStack[] {output, byproduct},
                        null,
                        null,
                        null,
                        duration,
                        16,
                        0)
                .withMaterialRecovery();
        recipe.withSource("recovery:anvil-generic");
        if (RecoveryRecipePublisher.publish(
                        MachineRecipeMaps.Anvil, RecoveryRecipePublisher.generic(recipe, "anvil-shredding"))
                != null) {
            ENTRIES.add(new Entry(
                    row.input().getName() + " -> " + row.output().getName() + " x" + row.outCount()
                            + (byproduct.isEmpty()
                                    ? ""
                                    : " + " + row.byproduct().getName() + " x" + row.byproductCount()),
                    recipe));
        }
    }
}

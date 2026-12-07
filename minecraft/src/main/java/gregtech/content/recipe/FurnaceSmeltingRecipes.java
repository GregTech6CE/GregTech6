package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.platform.Mc;
import gregtech.util.OM;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * GT6's furnace smelting rows for ore-processing forms: {@code Loader_Recipes_Furnace} and
 * the {@code Listener_Furnace_Smelting} class at the end of that file.
 *
 * <p>Every material form — dust, small/tiny pile, gem ladder, rock, raw ore, crushed ore — can be
 * smelted in a furnace into the metal/gem it belongs to. This is the mechanic that makes GT6's early
 * game work: without it a player who crushes an ore has no way back to an ingot until the first
 * crucible. The amount follows the original exactly:</p>
 *
 * <pre>
 * targetAmount = units(units(mTargetSmelting.mAmount, U, mTargetSolidifying.mAmount, round),
 *                      U, row.fixedAmount &lt; 0 ? prefix.mAmount : row.fixedAmount, round)
 * output       = OM.ingot(mTargetSmelting.mMaterial.mTargetSolidifying.mMaterial, targetAmount)
 * experience   = row.exp ? units(targetAmount, U, toolQuality + 1, ceil) : 0
 * </pre>
 *
 * <p>{@code mTargetSolidifying} is not modelled by the port: in GT6 only H2O → Ice and Lava → Obsidian
 * set it ({@code MT}) and neither is furnace-smeltable, so the smelting target is its
 * own solidifying target for every row this table touches. {@code OM.ingot}'s cascade
 * (block → ingot → chunk → nugget) is the port's, so a small pile of dust comes back as one chunk and
 * a nugget stays a nugget, exactly as in the original.</p>
 *
 * <p>External listener rows bind actual tagged items through ExternalOreProcessing after tags load.
 * Cooking metadata retains source experience and smoker/blast selection for the native oven bridge.</p>
 */
public final class FurnaceSmeltingRecipes {
    /** One row of GT6's listener list: prefix, fixed target amount in units (-1 = the prefix's own) and exp flag. */
    private record Row(String prefix, long fixedAmount, boolean exp) {
        static Row of(String prefix) {
            return new Row(prefix, -1, false);
        }

        static Row exp(String prefix) {
            return new Row(prefix, -1, true);
        }

        static Row fixed(String prefix, long units) {
            return new Row(prefix, units, true);
        }
    }

    /** GT6 {@code Loader_Recipes_Furnace}, in the original's order. */
    private static final List<Row> ROWS = List.of(
            Row.of("scrapGt"),
            Row.of("dust"),
            Row.of("dustSmall"),
            Row.of("dustTiny"),
            Row.of("gemChipped"),
            Row.of("gemFlawed"),
            Row.of("gem"),
            Row.of("gemFlawless"),
            Row.of("gemExquisite"),
            Row.of("gemLegendary"),
            Row.exp("rockGt"),
            Row.exp("rawOreChunk"),
            Row.fixed("oreRaw", GTValues.U),
            Row.fixed("chunk", GTValues.U * 2),
            Row.fixed("rubble", GTValues.U * 2),
            Row.fixed("pebbles", GTValues.U * 3),
            Row.fixed("cluster", GTValues.U * 3),
            Row.exp("cleanGravel"),
            Row.exp("dirtyGravel"),
            Row.exp("crystalline"),
            Row.exp("reduced"),
            Row.exp("crushed"),
            Row.exp("crushedTiny"),
            Row.exp("crushedPurified"),
            Row.exp("crushedPurifiedTiny"),
            Row.exp("crushedCentrifuged"),
            Row.exp("crushedCentrifugedTiny"));

    /** GT6 {@code Loader_Recipes_Furnace}: clay-family forms that fire into ceramic ones. */
    private static final String[][] CERAMIC_ROWS = {
        {"dust", "dust"},
        {"dustSmall", "dustSmall"},
        {"dustTiny", "dustTiny"},
        {"dustDiv72", "dustDiv72"},
        {"plate", "plate"},
        {"plateTiny", "plateTiny"},
        {"plateCurved", "plateCurved"}
    };

    private static final List<String> SKIPPED = new ArrayList<>();
    private static final List<Entry> ENTRIES = new ArrayList<>();

    public record CookingData(float experience, boolean food) {}

    private static final java.util.Map<Item, CookingData> COOKING = new java.util.IdentityHashMap<>();

    static void recordCooking(Item item, CookingData data) {
        if (item != null && data != null) COOKING.put(item, data);
    }

    public static java.util.Optional<CookingData> cooking(Item item) {
        var own = COOKING.get(item);
        if (own != null) return java.util.Optional.of(own);
        var single = SingleItemSourceRecipes.cooking(item);
        return single.isPresent() ? single : ExternalOreProcessing.cooking(item);
    }

    private static boolean registered;

    private FurnaceSmeltingRecipes() {}

    /** One registered row: the form that goes in and the solid form that comes out. */
    public record Entry(String prefix, GTMaterial material, ItemStack input, ItemStack output) {}

    /** Every registered row, for tests and reports. */
    public static List<Entry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    public static List<String> skipped() {
        return Collections.unmodifiableList(SKIPPED);
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Furnace smelting recipes registered twice");
        registered = true;
        for (Row row : ROWS) {
            MaterialPrefix prefix = PrefixRegistry.byName(row.prefix());
            if (prefix == null) {
                SKIPPED.add(row.prefix() + ": the port registers no such prefix");
                continue;
            }
            for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
                form(material, prefix, row);
            }
        }
        glass();
        ceramic();
        ClayMoldRecipes.register();
        Mc.logger()
                .info(
                        "Registered {} GT6 furnace smelting rows ({} GT6 rows skipped: {})",
                        ENTRIES.size(),
                        SKIPPED.size(),
                        SKIPPED);
        return ENTRIES.size();
    }

    /** One {@code <form> -> <metal>} row for one material (GT6 {@code Listener_Furnace_Smelting}). */
    private static void form(GTMaterial material, MaterialPrefix prefix, Row row) {
        if (material == null || !material.isValid()) return;
        ItemStack input = GTItems.getStack(prefix, material, 1);
        if (input.isEmpty()) return;
        if (!FurnaceSmeltingRules.allows(material)) return;

        GTMaterial smelting = material.getTargetSmeltingMaterial();
        if (smelting == null || !smelting.isValid()) return;
        long smeltingAmount = Math.max(0, material.getTargetSmeltingAmount());
        if (smeltingAmount <= 0) return;

        long formAmount = row.fixedAmount() < 0 ? prefix.getMaterialWeight() : row.fixedAmount();
        long target = FurnaceSmeltingRules.amount(formAmount, smeltingAmount);
        if (target <= 0) return;

        ItemStack output = OM.ingot(smelting, target);
        if (output.isEmpty()) return;
        long experience = row.exp() ? FurnaceSmeltingRules.experience(target, material.getToolQuality()) : 0;
        boolean food = MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FOOD);
        // GT6 passes aRemoveOthers = !RUNNING, and RUNNING is true while the loader registers.
        if (MachineRecipeMaps.addSmelting(input, output)) {
            ENTRIES.add(new Entry(prefix.getName(), material, input, output));
            COOKING.put(input.getItem(), new CookingData(experience, food));
        }
    }

    /** Explicit glass recycling listeners, not metal-smelting fallback (GT6 OreDict; Vanilla). */
    private static void glass() {
        for (String name : List.of("Glass", "Sand", "RedSand", "EndSandWhite")) {
            var material = GTMaterialRegistry.get(name);
            if (material == null || !material.isValid()) continue;
            glassRow(
                    "dust",
                    material,
                    GTItems.getStack(MaterialPrefix.dust, material, 1),
                    new ItemStack(Items.GLASS_PANE));
        }
        // Requested port extension: Glass is one unit of SiO2; preserve that 1 U -> 1 U ratio.
        var silica = GTMaterialRegistry.get("SiliconDioxide");
        glassRow("dust", silica, GTItems.getStack(MaterialPrefix.dust, silica, 1), new ItemStack(Items.GLASS_PANE));
        glassRow(
                "bottle",
                GTMaterialRegistry.get("Glass"),
                new ItemStack(Items.GLASS_BOTTLE),
                new ItemStack(Items.GLASS_PANE));
    }

    private static void glassRow(String prefix, GTMaterial material, ItemStack input, ItemStack output) {
        if (input.isEmpty()) return;
        if (MachineRecipeMaps.addSmelting(input, output)) {
            ENTRIES.add(new Entry(prefix, material, input, output));
            // No cooking metadata: these explicit rows are furnace-only, not blast-furnace rows.
        }
    }

    /** — the clay family fires into the same ceramic form, ingots into bricks. */
    private static void ceramic() {
        GTMaterial ceramic = GTMaterialRegistry.get("Ceramic");
        if (ceramic == null || !ceramic.isValid()) {
            SKIPPED.add("clay family rows: the port has no Ceramic material");
            return;
        }
        for (GTMaterial material : MaterialGroups.members(MaterialGroups.Clay)) {
            if (material == null || !material.isValid()) continue;
            for (String[] pair : CERAMIC_ROWS) {
                MaterialPrefix from = PrefixRegistry.byName(pair[0]);
                MaterialPrefix to = PrefixRegistry.byName(pair[1]);
                if (from == null || to == null) continue;
                ItemStack input = GTItems.getStack(from, material, 1);
                ItemStack output = GTItems.getStack(to, ceramic, 1);
                if (input.isEmpty() || output.isEmpty()) continue;
                if (MachineRecipeMaps.addSmelting(input, output)) {
                    ENTRIES.add(new Entry(from.getName(), material, input, output));
                }
            }
            MaterialPrefix ingot = PrefixRegistry.byName("ingot");
            ItemStack clayIngot = ingot == null ? ItemStack.EMPTY : GTItems.getStack(ingot, material, 1);
            if (!clayIngot.isEmpty()) {
                ItemStack brick = new ItemStack(Items.BRICK);
                if (MachineRecipeMaps.addSmelting(clayIngot, brick)) {
                    ENTRIES.add(new Entry("ingot", material, clayIngot, brick));
                }
            }
        }
        // MultiItemFood's colored balls are unprefixed items. They fire in the GT furnace and the
        // mirrored vanilla furnace; no cooking metadata keeps them out of the blast furnace.
        DiggableRecipes.clayBalls().forEach((material, ball) -> {
            if (ball.is(Items.CLAY_BALL)) return;
            ItemStack brick = new ItemStack(Items.BRICK);
            if (MachineRecipeMaps.addSmelting(ball, brick)) {
                ENTRIES.add(new Entry("clay_ball", material, ball, brick));
            }
        });
    }
}

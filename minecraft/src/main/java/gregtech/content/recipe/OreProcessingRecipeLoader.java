package gregtech.content.recipe;

import static gregtech.api.material.GTValues.*;

import gregtech.api.material.*;
import gregtech.bootstrap.InitializationStep;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.data.*;
import gregtech.engine.material.*;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.util.OM;
import java.util.Collections;
import java.util.IdentityHashMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * GT6 ore-processing machine recipes.
 *
 * <p>Port of {@code gregtech.loaders.b.Loader_OreProcessing} (ore smelting, maceration,
 * thermal recycling, and initialization of the dynamic ore-processing producers).</p>
 *
 * <p>Standard GT6 ore crushing, hammering, and OilSand centrifuging are owned directly by
 * {@link SharedOreCrushingRows} and {@link SharedOilSandRows}. Small ore mining is handled by
 * SmallOreDrops, not a standard-ore recipe.</p>
 */
public class OreProcessingRecipeLoader implements InitializationStep {
    private static final long EU_TIER = 16;

    @Override
    public void run() {
        processOreBlocks();
        processDenseIconOres();
        processVanillaOres();
        processMaceration();
        SharedOreCrushingRows.initialize();
        SharedOilSandRows.initialize();
        SharedOreWashingRows.initialize();
        SharedPurifiedCentrifugeRows.initialize();
        SharedOreMagneticRows.initialize();
        SharedOreSiftingRows.initialize();
        SharedSpecialProcessRows.initialize();
        SharedThermalRecyclingRows.initialize();
        SharedMineralSteamCrackingRows.initialize();
        processRecycling();
    }

    // ========================================================================
    //  1.  Ore Smelting & Vanilla Raw Ore Crushing
    // ========================================================================

    /** Native oreRaw smelting belongs to FurnaceSmeltingRecipes; ore/dense/vanilla blocks smelt here. */
    private void registerSmelting(GTMaterial material, GTMaterial crushing, ItemStack input) {
        if (input.isEmpty()) return;

        if (input.getItem() instanceof BlockItem item
                && (item.getBlock() instanceof OreBlock || item.getBlock() instanceof DenseOreBlock)) {
            if (!FurnaceSmeltingRules.allows(crushing)) return;
            GTMaterial target = crushing.getTargetSmeltingMaterial();
            long amount = crushing.getTargetSmeltingAmount();
            if (target == null || !target.isValid() || amount <= 0) return;
            ItemStack output = OM.ingot(target, amount);
            if (output.isEmpty()) output = OM.gem(target, amount);
            if (output.isEmpty()) return;
            Recipe row = RecipeBuilder.of(EU_TIER, 16)
                    .optimize(true)
                    .itemInputs(input)
                    .itemOutputs(MachineRecipeMaps.neverFurnaceOutput(output))
                    .build();
            if (row == null) return;
            if (item.getBlock() instanceof OreBlock)
                row.withItemInputGuard(0, stack -> OreBlock.validHost(stack) != null);
            Recipe accepted = MachineRecipeMaps.Furnace.addRecipe(row);
            if (accepted != null) {
                FurnaceSmeltingRecipes.recordCooking(
                        input.getItem(),
                        new FurnaceSmeltingRecipes.CookingData(
                                0, MaterialInfoRegistry.hasProcessingFlag(target, MaterialProcessingFlag.FOOD)));
            }
            return;
        }

        if (!FurnaceSmeltingRules.allows(material)) return;
        long smeltAmount = material.getTargetSmeltingAmount();
        GTMaterial smeltTarget = material.getTargetSmeltingMaterial();
        if (smeltTarget == null || !smeltTarget.isValid() || smeltAmount <= 0) return;

        ItemStack smeltOutput = OM.dustOrIngot(smeltTarget, smeltAmount);
        if (smeltOutput.isEmpty()) smeltOutput = OM.gem(smeltTarget, smeltAmount);
        if (smeltOutput.isEmpty()) return;

        MachineRecipeMaps.replaceSmelting(input, smeltOutput.copy());
    }

    private void processOreBlocks() {
        for (GTMaterial mat : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = mat.resolve();
            if (!material.isValid() || !MaterialPrefix.crushed.isValidFor(material) || isOilsands(material)) continue;

            int baseMultiplier =
                    Math.max(1, Math.min(64, material.getOreMultiplier() * material.getOreProcessingMultiplier()));
            ItemStack oreBlock = blockStack(gregtech.engine.prefix.BlockMaterialPrefix.ore, material);
            if (!oreBlock.isEmpty()) {
                registerOreBlockSmelting(material, oreBlock, baseMultiplier);
            }
        }
    }

    /** GT6 BlockRockOres and BlockCrystalOres are OP.oreDense: twice a standard ore yield. */
    private void processDenseIconOres() {
        for (var denseOre : SharedOreCrushingRows.denseOreBlocks()) {
            GTMaterial material = denseOre.material();
            if (!material.isValid() || isOilsands(material)) continue;
            int multiplier =
                    Math.max(1, Math.min(64, material.getOreMultiplier() * material.getOreProcessingMultiplier() * 2));
            registerOreBlockSmelting(material, new ItemStack(denseOre.block()), multiplier);
        }
    }

    private void processVanillaOres() {
        for (String[] pair : new String[][] {
            {"nether_quartz_ore", "NetherQuartz"},
            {"nether_gold_ore", "Gold"},
            {"ancient_debris", "AncientDebris"}
        }) {
            GTMaterial material = lookup(pair[1]);
            var item = Mc.item(net.minecraft.resources.ResourceLocation.parse("minecraft:" + pair[0]));
            if (material != null && material.isValid() && item != null) {
                registerOreBlockSmelting(
                        material,
                        new ItemStack(item),
                        Math.max(1, material.getOreMultiplier() * material.getOreProcessingMultiplier()));
            }
        }
        for (String[] pair : new String[][] {
            {"iron", "Iron"},
            {"gold", "Gold"},
            {"copper", "Copper"},
            {"coal", "Coal"},
            {"redstone", "Redstone"},
            {"lapis", "Lapis"},
            {"diamond", "Diamond"},
            {"emerald", "Emerald"}
        }) {
            GTMaterial material = lookup(pair[1]);
            if (material == null || !material.isValid()) continue;
            if (pair[0].equals("iron") || pair[0].equals("gold") || pair[0].equals("copper")) {
                for (String suffix : new String[] {"", "_block"}) {
                    var raw = Mc.item(
                            net.minecraft.resources.ResourceLocation.parse("minecraft:raw_" + pair[0] + suffix));
                    if (raw != null && raw != net.minecraft.world.item.Items.AIR) {
                        registerVanillaRawOreRecipes(
                                material,
                                new ItemStack(raw),
                                Math.max(1, material.getOreMultiplier() * material.getOreProcessingMultiplier())
                                        * (suffix.isEmpty() ? 1 : 9));
                    }
                }
            }
            for (String prefix : new String[] {"", "deepslate_"}) {
                var item = Mc.item(
                        net.minecraft.resources.ResourceLocation.parse("minecraft:" + prefix + pair[0] + "_ore"));
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    registerOreBlockSmelting(
                            material,
                            new ItemStack(item),
                            Math.max(1, material.getOreMultiplier() * material.getOreProcessingMultiplier()));
                }
            }
        }
    }

    private void registerOreBlockSmelting(GTMaterial material, ItemStack oreInput, int multiplier) {
        GTMaterial target = material.getTargetCrushingMaterial().resolve();
        int count = (int) Math.min(64, material.getTargetCrushingAmount() * multiplier / U);
        if (count <= 0) return;
        ItemStack out = mat(MaterialPrefix.crushed, target, count);
        if (out.isEmpty()) out = mat(MaterialPrefix.dust, target, count);
        if (out.isEmpty()) return;
        registerSmelting(material, target, oreInput);
    }

    private void registerVanillaRawOreRecipes(GTMaterial material, ItemStack rawInput, int multiplier) {
        GTMaterial target = material.getTargetCrushingMaterial().resolve();
        int count = (int) Math.min(64, material.getTargetCrushingAmount() * multiplier / U);
        if (count <= 0) return;
        ItemStack out = mat(MaterialPrefix.crushed, target, count);
        if (out.isEmpty()) out = mat(MaterialPrefix.dust, target, count);
        if (out.isEmpty()) return;
        long quality = Math.max(1, material.getToolQuality() + 1);
        MachineRecipeMaps.Crusher.register(RecipeBuilder.of(EU_TIER, 128L * count * quality)
                .optimize(true)
                .itemInputs(rawInput)
                .itemOutputs(out, out.copy()));
        MachineRecipeMaps.Hammer.register(RecipeBuilder.of(EU_TIER, 32L * count * quality)
                .optimize(true)
                .itemInputs(rawInput)
                .itemOutputs(out.copy()));
        registerSmelting(material, target, rawInput);
    }

    private static ItemStack blockStack(gregtech.engine.prefix.BlockMaterialPrefix prefix, GTMaterial material) {
        if (prefix == null) return ItemStack.EMPTY;
        net.minecraft.world.level.block.Block block = Mc.block(Mc.gregtechId(prefix.getBlockId(material)));
        if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(block);
        return stack.isEmpty() ? ItemStack.EMPTY : stack;
    }

    // ========================================================================
    //  2.  Maceration  (OreProcessing_Maceration)
    // ========================================================================

    private void processMaceration() {
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (GTMaterial mat : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = mat.resolve();
            if (!seen.add(material)
                    || !material.isValid()
                    || material.has(MaterialProperty.ANTIMATTER)
                    || !MaterialInfoRegistry.hasOreInput(material)) continue;
            GTMaterial target = material.getTargetPulverMaterial().resolve();
            if (!target.isValid()) continue;
            boolean mortar = MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.MORTAR);
            int quality = material.getToolQuality();
            for (var shape : SourceOreShreddingRules.shapes()) {
                ItemStack input = SharedOreCrushingRows.directForm(shape.input(), material, 1);
                if (input.isEmpty()) continue;
                var outputs = new ItemStack[shape.outputs().size()];
                boolean missingOutput = false;
                for (int i = 0; i < outputs.length; i++) {
                    ItemStack out =
                            SharedOreCrushingRows.directForm(shape.outputs().get(i), target, 1);
                    if (out.isEmpty()) {
                        missingOutput = true;
                        break;
                    }
                    outputs[i] = out;
                }
                if (missingOutput) continue;
                long duration = SourceOreShreddingRules.duration(shape, mortar, quality);
                Recipe recipe = RecipeBuilder.of(SourceOreShreddingRules.POWER, duration)
                        .optimize(SourceOreShreddingRules.OPTIMIZE)
                        .itemInputs(input)
                        .itemOutputs(outputs)
                        .build();
                if (recipe != null) {
                    RecoveryRecipePublisher.publishIsolated(
                            MachineRecipeMaps.Shredder,
                            RecoveryRecipePublisher.explicit(recipe, "ore-processing/maceration"));
                }
            }
        }
    }

    // ========================================================================
    //  3.  Recycling Processing (Melter + Smelter)
    // ========================================================================

    private void processRecycling() {
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (GTMaterial mat : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = mat.resolve();
            if (!material.isValid() || !seen.add(material)) continue;
            if (material.has(MaterialProperty.ANTIMATTER)) continue;
            ItemStack recyclableInput = OM.dustOrIngot(material, U);
            SharedThermalRecyclingRows.emitStatic(recyclableInput);
        }
    }

    // ========================================================================
    //  Utility helpers
    // ========================================================================

    private static ItemStack mat(MaterialPrefix prefix, GTMaterial material, int count) {
        if (prefix == null || !prefix.isValidFor(material)) return ItemStack.EMPTY;
        return MaterialStackItemHelper.mat(prefix, material, count);
    }

    private static GTMaterial lookup(String name) {
        GTMaterial m = GTMaterialRegistry.get(name);
        return m != null && m.isValid() ? m.resolve() : null;
    }

    private static boolean isOilsands(GTMaterial material) {
        return "OilSand".equals(material.getName());
    }
}

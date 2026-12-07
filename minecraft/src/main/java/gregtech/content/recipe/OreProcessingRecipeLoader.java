package gregtech.content.recipe;

import static gregtech.api.material.GTValues.*;

import gregtech.api.material.*;
import gregtech.bootstrap.InitializationStep;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.data.*;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.RegisteredBlock;
import gregtech.engine.material.*;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.platform.Mc;
import gregtech.util.OM;
import java.util.Collections;
import java.util.IdentityHashMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/**
 * GT6 ore-processing machine recipes.
 *
 * <p>Port of {@code gregtech.loaders.b.Loader_OreProcessing} (OreProcessing_Ore,
 * OreProcessing_Maceration, and thermal recycling).</p>
 *
 * <p>Registered standard ores use GT6 crushing targets and separate hammer/crusher yields.
 * Small ore mining is handled by SmallOreDrops, not a standard-ore recipe.</p>
 */
public class OreProcessingRecipeLoader implements InitializationStep {
    private static final long EU_TIER = 16;

    @Override
    public void run() {
        SharedOreCrushingRows.begin();
        SharedOilSandRows.begin();
        processOreToCrushed();
        processOreBlocks();
        processDenseIconOres();
        processVanillaOres();
        processMaceration();
        SharedOreWashingRows.initialize();
        SharedPurifiedCentrifugeRows.initialize();
        SharedOreMagneticRows.initialize();
        SharedOreSiftingRows.initialize();
        SharedSpecialProcessRows.initialize();
        SharedThermalRecyclingRows.initialize();
        SharedMineralSteamCrackingRows.initialize();
        processRecycling();
        SharedOreCrushingRows.seal();
        SharedOilSandRows.seal();
    }

    // ========================================================================
    //  1.  Ore-to-Crushed  (OreProcessing_Ore)
    // ========================================================================

    private void processOreToCrushed() {
        for (GTMaterial mat : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = mat.resolve();
            if (!material.isValid() || !MaterialPrefix.crushed.isValidFor(material)) continue;

            boolean hasOreItem = MaterialPrefix.oreRaw.isValidFor(material);
            int baseMultiplier =
                    Math.max(1, Math.min(64, material.getOreMultiplier() * material.getOreProcessingMultiplier()));

            if (isOilsands(material)) {
                registerOilsandsRecipe(hasOreItem);
                continue;
            }

            if (!hasOreItem) continue;
            ItemStack oreInput = mat(MaterialPrefix.oreRaw, material, 1);
            if (oreInput.isEmpty()) continue;

            registerOreEntryRecipes(material, oreInput, baseMultiplier, true);
        }
    }

    /** Oilsands centrifuge: oreRaw → Oil fluid + sand dust + byproducts. */
    private void registerOilsandsRecipe(boolean hasOreItem) {
        if (hasOreItem) registerOilsandsInput(mat(MaterialPrefix.oreRaw, lookup("OilSand"), 1));
    }

    private void registerOilsandsInput(ItemStack input) {
        if (input.isEmpty()) return;
        var oil = GTFluids.still("Oil_Normal");
        if (oil == null || !GTFluids.isPresent(oil)) {
            throw new IllegalStateException("Oilsands require registered crude oil");
        }
        var candidate = SharedOilSandRows.candidate(input);
        SharedOreCrushingRows.capture(candidate, MachineRecipeMaps.Crusher, null);
        SharedOreCrushingRows.capture(candidate, MachineRecipeMaps.Hammer, null);
        ItemStack sand = OM.dust(lookup("Sand"), 4 * U);
        SharedOilSandRows.capture(
                candidate,
                MachineRecipeMaps.Centrifuge.register(RecipeBuilder.of(EU_TIER, 128)
                        .optimize(true)
                        .itemInputs(input)
                        .itemOutputs(sand)
                        .fluidOutputs(new FluidStack(oil.get(), 500))));
    }

    /** Native oreRaw smelting belongs to FurnaceSmeltingRecipes; ore/dense/vanilla blocks smelt here. */
    private void registerSmelting(GTMaterial material, GTMaterial crushing, ItemStack input, boolean builtinRaw) {
        if (input.isEmpty() || builtinRaw) return;

        if (input.getItem() instanceof BlockItem item
                && (item.getBlock() instanceof OreBlock || item.getBlock() instanceof DenseOreBlock)) {
            if (!FurnaceSmeltingRules.allows(crushing)) return;
            GTMaterial target = crushing.getTargetSmeltingMaterial();
            long amount = crushing.getTargetSmeltingAmount();
            if (target == null || !target.isValid() || amount <= 0) return;
            ItemStack output = OM.ingot(target, amount);
            if (output.isEmpty()) output = OM.gem(target, amount);
            if (output.isEmpty()) return;
            Recipe accepted = MachineRecipeMaps.Furnace.register(RecipeBuilder.of(EU_TIER, 16)
                    .optimize(true)
                    .itemInputs(input)
                    .itemOutputs(MachineRecipeMaps.neverFurnaceOutput(output)));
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

    // ========================================================================
    //  1b.  Ore Blocks → Crushed
    // ========================================================================

    private void processOreBlocks() {
        for (GTMaterial mat : GTMaterialRegistry.allMaterials()) {
            GTMaterial material = mat.resolve();
            if (!material.isValid() || !MaterialPrefix.crushed.isValidFor(material)) continue;

            int baseMultiplier =
                    Math.max(1, Math.min(64, material.getOreMultiplier() * material.getOreProcessingMultiplier()));

            ItemStack oreBlock = blockStack(gregtech.engine.prefix.BlockMaterialPrefix.ore, material);
            if (!oreBlock.isEmpty()) {
                registerOreEntryRecipes(material, oreBlock, baseMultiplier);
            }
        }
    }

    /** GT6 BlockRockOres and BlockCrystalOres are OP.oreDense: twice a standard ore yield. */
    private void processDenseIconOres() {
//? if >=1.21.1 {
        /*for (var entry
                : gregtech.content.registry.GTSpecialOreBlocks.all()) {
            if (!entry.isBound() || !(entry.get() instanceof DenseOreBlock denseOre))
*///?} else {
        for (RegisteredBlock<net.minecraft.world.level.block.Block> entry
                : gregtech.content.registry.GTIconSetBlocks.all()) {
            if (!entry.isPresent() || !(entry.get() instanceof DenseOreBlock denseOre))
//?}
                continue;
            net.minecraft.world.level.block.Block block = entry.get();
            GTMaterial material = denseOre.material().resolve();
            if (!material.isValid()) continue;
            int multiplier = Math.max(1, Math.min(64,
                    material.getOreMultiplier() * material.getOreProcessingMultiplier() * 2));
            registerOreEntryRecipes(material, new ItemStack(block), multiplier);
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
                registerOreEntryRecipes(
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
                    var raw = Mc.item(net.minecraft.resources.ResourceLocation.parse("minecraft:raw_" + pair[0] + suffix));
                    if (raw != null && raw != net.minecraft.world.item.Items.AIR) {
                        registerOreEntryRecipes(
                                material,
                                new ItemStack(raw),
                                Math.max(1, material.getOreMultiplier() * material.getOreProcessingMultiplier())
                                        * (suffix.isEmpty() ? 1 : 9));
                    }
                }
            }
            for (String prefix : new String[] {"", "deepslate_"}) {
                var item = Mc.item(net.minecraft.resources.ResourceLocation.parse("minecraft:" + prefix + pair[0] + "_ore"));
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    registerOreEntryRecipes(
                            material,
                            new ItemStack(item),
                            Math.max(1, material.getOreMultiplier() * material.getOreProcessingMultiplier()));
                }
            }
        }
    }

    private void registerOreEntryRecipes(GTMaterial material, ItemStack oreInput, int multiplier) {
        registerOreEntryRecipes(material, oreInput, multiplier, false);
    }

    private void registerOreEntryRecipes(GTMaterial material, ItemStack oreInput, int multiplier, boolean builtinRaw) {
        if (isOilsands(material)) {
            registerOilsandsInput(oreInput);
            return;
        }
        GTMaterial target = material.getTargetCrushingMaterial().resolve();
        if (builtinRaw && !MaterialInfoRegistry.hasOreInput(material)) {
            registerSmelting(material, target, oreInput, true);
            return;
        }

        var crushing = SharedOreCrushingRows.candidate(material, oreInput, builtinRaw);
        int count = (int) Math.min(64, material.getTargetCrushingAmount() * multiplier / U);
        if (count <= 0) {
            SharedOreCrushingRows.capture(crushing, MachineRecipeMaps.Crusher, null);
            SharedOreCrushingRows.capture(crushing, MachineRecipeMaps.Hammer, null);
            return;
        }
        ItemStack out = mat(MaterialPrefix.crushed, target, count);
        if (out.isEmpty()) out = mat(MaterialPrefix.dust, target, count);
        if (out.isEmpty()) {
            SharedOreCrushingRows.capture(crushing, MachineRecipeMaps.Crusher, null);
            SharedOreCrushingRows.capture(crushing, MachineRecipeMaps.Hammer, null);
            return;
        }
        long quality = Math.max(1, material.getToolQuality() + 1);
        SharedOreCrushingRows.capture(
                crushing,
                MachineRecipeMaps.Crusher,
                MachineRecipeMaps.Crusher.register(RecipeBuilder.of(EU_TIER, 128L * count * quality)
                        .optimize(true)
                        .itemInputs(oreInput)
                        .itemOutputs(out, out.copy())));
        SharedOreCrushingRows.capture(
                crushing,
                MachineRecipeMaps.Hammer,
                MachineRecipeMaps.Hammer.register(RecipeBuilder.of(EU_TIER, 32L * count * quality)
                        .optimize(true)
                        .itemInputs(oreInput)
                        .itemOutputs(out.copy())));
        registerSmelting(material, target, oreInput, builtinRaw);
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
                    ItemStack out = SharedOreCrushingRows.directForm(shape.outputs().get(i), target, 1);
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
    //  5.  Recycling Processing (Melter + Smelter)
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

package gregtech.gametest;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.material.GTValues;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.DyeProcessingRecipes;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRecipeExecutionTests {
    @GameTest(template = "test_empty")
    public static void noBuiltinBeeMachinesOrWildHives(GameTestHelper helper) {
        var hives = ResourceLocation.parse("gt6ce:gt_bumble_hives");
        var registries = helper.getLevel().registryAccess();
        helper.assertTrue(!BuiltInRegistries.FEATURE.containsKey(hives)
                        && !registries.registryOrThrow(Registries.CONFIGURED_FEATURE).containsKey(hives)
                        && !registries.registryOrThrow(Registries.PLACED_FEATURE).containsKey(hives),
                "GT wild hives must not be registered in the base mod");
        for (String path : List.of("wild_bumblebee_princess", "wild_bumblebee_scanned_queen", "honey_comb",
                "bumble_hive_yellow", "bumbliary", "advanced_bumbliary", "bumblelyzer_galvanized_steel")) {
            helper.assertTrue(!BuiltInRegistries.ITEM.containsKey(ResourceLocation.fromNamespaceAndPath("gt6ce", path)),
                    "Retired beekeeping item is still registered: " + path);
        }
        helper.assertTrue(!RecipeMap.RECIPE_MAPS.containsKey("gt.recipe.bumblelyzer")
                        && !RecipeMap.RECIPE_MAPS.containsKey("gt.recipe.bumblequeen")
                        && RecipeMap.RECIPE_MAPS.containsKey("gt.recipe.plantalyzer")
                        && RecipeMap.RECIPE_MAPS.containsKey("gt.recipe.centrifuge"),
                "Only the beekeeping recipe maps should be retired");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void vanillaHoneycombProducesRadaway(GameTestHelper helper) {
        var level = helper.getLevel();
        var nest = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(nest, Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            player.setPos(nest.above().getCenter());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
            var hit = new BlockHitResult(nest.getCenter(), Direction.UP, nest, false);
            var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(result.consumesAction() && level.getBlockState(nest).getValue(BeehiveBlock.HONEY_LEVEL) == 0,
                    "Shears did not harvest the full vanilla bee nest");
        } finally {
            player.discard();
        }
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(nest), e -> e.getItem().is(Items.HONEYCOMB));
        helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().getCount() == 3,
                "Expected three vanilla honeycombs from the nest");

        var shredder = (BasicMachineBlockEntity) place(helper, "shredder_bronze");
        var wax = processItems(helper, shredder, drops.get(0).getItem().split(1));
        helper.assertTrue(wax.is(GTItems.getStack(MaterialPrefix.dust, Materials.WaxBee).getItem()),
                "One honeycomb must shred into beeswax dust, got " + wax);

        var extruder = (BasicMachineBlockEntity) place(helper, "extruder_steel");
        var mold = GTTechnological.get("low_heat_extruder_shape_bottle");
        var pill = processItems(helper, extruder, wax, new ItemStack(mold));
        helper.assertTrue(pill.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("gt6ce:empty_wax_pill")))
                && extruder.autoIOInventory().items().getStackInSlot(1).is(mold),
                "Beeswax must produce an empty pill without consuming the bottle mold");

        var boxinator = (BasicMachineBlockEntity) place(helper, "boxinator_galvanized_steel");
        var medicine = processItems(helper, boxinator, GTItems.getStack(MaterialPrefix.dust, Materials.Iodine), pill);
        helper.assertTrue(medicine.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("gt6ce:radaway")))
                && boxinator.autoIOInventory().items().getStackInSlot(1).isEmpty(),
                "The boxinator must consume iodine and the empty pill to produce Radaway");
        helper.succeed();
    }

    private static ItemStack processItems(GameTestHelper helper, BasicMachineBlockEntity machine, ItemStack... inputs) {
        // An open outlet ejects the finished item into the world on the same tick.
        var outlet = machine.autoIORelativeToAbsolute(machine.faceConfig().itemAutoOutput());
        helper.getLevel().setBlockAndUpdate(machine.getBlockPos().relative(outlet), Blocks.STONE.defaultBlockState());
        var slots = machine.autoIOInventory().items();
        for (int i = 0; i < inputs.length; i++) slots.setStackInSlot(i, inputs[i]);
        var spec = machine.spec();
        for (int tick = 0; tick < 256 && !machine.autoIOInventory().hasItemOutput(); tick++) {
            machine.doInject(spec.energyTag(), null, spec.energyInMax(), 1, true);
            BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
        var output = slots.extractItem(slots.inputCount(), 64, false);
        helper.assertTrue(slots.getStackInSlot(0).isEmpty() && output.getCount() == 1,
                spec.id() + " did not consume the input and produce one item, got " + output);
        return output;
    }

    @GameTest(template = "test_empty")
    public static void mixingBowlUsesHighestExecutablePriority(GameTestHelper helper) {
        var bowl = (ProcessingToolBlockEntity) place(helper, "mixing_bowl");
        var map = bowl.recipes();
        var gold = mixerRow(Items.GOLD_INGOT, 1, 10);
        var diamond = mixerRow(Items.DIAMOND, 1, 20);
        var tooPowerful = mixerRow(Items.EMERALD, 64, 30);
        var missingInput = mixerRow(Items.IRON_INGOT, 1, 40);
        var resolved = mixerRow(Items.IRON_INGOT, 1, 40);
        resolved.itemInputs[0] = new ItemStack(Items.NETHER_STAR);
        missingInput.withRuntimeResolver(inputs -> resolved);
        var rows = List.of(gold, diamond, tooPowerful, missingInput);
        try {
            for (var row : rows) helper.assertTrue(map.addRecipe(row) == row, "Mixer fixture row rejected");
            var slots = bowl.inventory();
            slots.setStackInSlot(0, new ItemStack(Items.HEART_OF_THE_SEA, 3));
            slots.setStackInSlot(1, new ItemStack(Items.POPPED_CHORUS_FRUIT, 3));
            int output = map.itemInputSlots;
            helper.assertTrue(bowl.process(null) && slots.getStackInSlot(output).is(Items.DIAMOND),
                    "Bowl must choose the highest priority row it can power and consume");
            slots.setStackInSlot(output, new ItemStack(Items.GOLD_INGOT));
            helper.assertTrue(bowl.process(null) && slots.getStackInSlot(output).getCount() == 2
                    && slots.getStackInSlot(output).is(Items.GOLD_INGOT),
                    "A blocked higher priority output should allow the compatible row");
            slots.setStackInSlot(output, new ItemStack(Items.COBBLESTONE, 64));
            helper.assertTrue(!bowl.process(null) && slots.getStackInSlot(0).getCount() == 1
                    && slots.getStackInSlot(1).getCount() == 1, "Rejected recipes must keep their inputs");
        } finally {
            map.removeAll(rows);
        }
        helper.succeed();
    }

    private static Recipe mixerRow(Item output, int power, int priority) {
        return new Recipe(new ItemStack[]{new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.POPPED_CHORUS_FRUIT)},
                new ItemStack[]{new ItemStack(output)}, null, null, null, 20, power, 0).withPriority(priority);
    }

    @GameTest(template = "test_empty")
    public static void mixingBowlAgreesWithNativeDyeRecipes(GameTestHelper helper) {
        var bowl = (ProcessingToolBlockEntity) place(helper, "mixing_bowl");
        var map = bowl.recipes();
//? if >=1.21.1 {
        /*var fluids = bowl.fluidHandler();
*///?} else {
        var fluids = bowl.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
//?}
        var colors = DyeColor.values();
        var water = new FluidStack(Fluids.WATER, 144);
        for (int first = 0; first < colors.length; first++) {
            for (int second = first + 1; second < colors.length; second++) {
                var left = dye(colors[first]);
                var right = dye(colors[second]);
                var expected = map.findRecipe(List.of(left, right), List.of(water), false, map.itemInputSlots, map.itemOutputSlots);
                helper.assertTrue(expected != null && expected.fluidOutputs.length == 1, "Missing dye row for " + left + " and " + right);
                bowl.inventory().setStackInSlot(0, left);
                bowl.inventory().setStackInSlot(1, right);
                helper.assertTrue(fluids.fill(water.copy(), IFluidHandler.FluidAction.EXECUTE) == 144 && bowl.process(null),
                        "Bowl failed to process " + left + " and " + right);
                var actual = fluids.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
                helper.assertTrue(actual.getFluid() == expected.fluidOutputs[0].getFluid() && actual.getAmount() == 216,
                        "Bowl and mixer disagreed for " + colors[first] + " and " + colors[second]);
            }
        }
        helper.succeed();
    }

    private static ItemStack dye(DyeColor color) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", color.getName() + "_dye")));
    }

    @GameTest(template = "test_empty")
    public static void machineKeepsInputsWithoutOutputPorts(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "compressor_bronze");
        var spec = machine.spec();
        helper.assertTrue(machine.getTanksOutput().length == 0, "Expected a compressor without an output tank");
        var row = new Recipe(new ItemStack[]{new ItemStack(Items.ECHO_SHARD)}, new ItemStack[]{new ItemStack(Items.DIAMOND)},
                null, null, new FluidStack[]{new FluidStack(Fluids.WATER, 1)}, 1, 1, 0).withPriority(20);
        assertRefusedWithoutConsumption(helper, machine, row);

        var noItemSlots = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.no_item_output", "Test", "textures/gui/test")
                .items(1, 0, 1).fluids(0, 1, 0).build());
        try {
            machine.setSpec(new BasicMachineSpec(spec.id(), spec.namespace(), spec.machineName(), spec.casing(), noItemSlots,
                    spec.energy(), spec.processing(), spec.layout(), spec.auxiliaryEnergy()));
            assertRefusedWithoutConsumption(helper, machine, row);
        } finally {
            machine.setSpec(spec);
            RecipeMap.unregister(noItemSlots);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void centrifugeFillsAndProcessesTaggedIsotopeWaters(GameTestHelper helper) {
        var level = helper.getLevel();
        var waters = List.of("Water", "MnWtr", "DistW");
        for (int index = 0; index < waters.size(); index++) {
            String field = waters.get(index);
            var pos = helper.absolutePos(new BlockPos(1 + index, 1, 1));
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "centrifuge_titanium"));
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
            var water = DyeProcessingRecipes.fluid(field, 100_000);
            IFluidHandler inputFace = null;
            for (Direction side : Direction.values()) {
                var candidate = fluidCapability(level, pos, side);
                if (candidate != null && candidate.fill(water.copy(), IFluidHandler.FluidAction.SIMULATE) == 100_000) {
                    inputFace = candidate;
                    break;
                }
            }
            helper.assertTrue(inputFace != null,
                    "Centrifuge fluid capability did not expose 100,000 mB capacity for " + field);
            helper.assertTrue(inputFace.fill(water.copy(), IFluidHandler.FluidAction.EXECUTE) == 100_000,
                    "Centrifuge did not accept 100,000 mB of " + field);
            helper.assertTrue(
                    machine.getTanksInput()[0].getAmount() == 100_000
                            && machine.getTanksInput()[0].capacity() >= 200_000,
                    "Centrifuge input tank capacity did not scale for tagged fluid " + field);
            helper.assertTrue(
                    machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                    "Centrifuge did not accept its rated energy packet for " + field);
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            helper.assertTrue(
                    machine.recipeDetails() != null
                            && machine.getTanksInput()[0].getAmount() == 0
                            && !machine.inspectionPendingFluids().isEmpty(),
                    "Centrifuge did not start isotope processing and consume 100,000 mB of " + field);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void taggedFluidTankSizesStaySymmetricForMaterialUnitsAndRemoval(GameTestHelper helper) {
        var map = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.tagged_tank_symmetry", "Test", "textures/gui/test")
                .items(1, 0, 1).fluids(1, 0, 0).build());
        var waters = RecipeInputGroups.waters();
        var keys = List.of("Water", "MnWtr", "DistW").stream()
                .map(field -> BuiltInRegistries.FLUID.getKey(DyeProcessingRecipes.fluid(field, 1).getFluid()).toString())
                .toList();
        try {
            var direct = waters.apply(new Recipe(
                    new ItemStack[] {new ItemStack(Items.COBBLESTONE)},
                    new ItemStack[] {new ItemStack(Items.STONE)},
                    null,
                    new FluidStack[] {waters.stack(12_000)},
                    null,
                    20,
                    16,
                    0), 0);
            helper.assertTrue(map.addRecipe(direct) == direct, "Tagged fixture row rejected");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 12_000L,
                        "Expected 12,000 mB minTankSize for " + key + ", got " + map.minTankSize(key));
            }
            helper.assertTrue(map.removeAll(List.of(direct)) == 1, "Failed to remove tagged fixture row");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 0L,
                        "Expected symmetric reset to 0 mB after removal for " + key + ", got " + map.minTankSize(key));
            }

            var template = waters.apply(new Recipe(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                    null,
                    new FluidStack[] {waters.stack(25_000)},
                    null,
                    20,
                    16,
                    0), 0);
            var rule = new MaterialUnitRecipe(
                    template, 0, GTMaterialRegistry.get("Iron"), GTValues.U, MaterialUnitIngredient.Rounding.EXACT_RATIO)
                    .source(new ItemStack(Items.IRON_INGOT), GTValues.U);
            helper.assertTrue(rule.publish(map) != null, "MaterialUnitRecipe fixture failed to publish");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 25_000L,
                        "Expected 25,000 mB MaterialUnitRecipe minTankSize for " + key + ", got " + map.minTankSize(key));
            }
            rule.remove();
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 0L,
                        "Expected symmetric reset to 0 mB after MaterialUnitRecipe removal for " + key);
            }
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    private static IFluidHandler fluidCapability(
            net.minecraft.server.level.ServerLevel level, BlockPos pos, Direction side) {
//? if >=1.21.1 {
        /*return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, side);
*///?} else {
        return level.getBlockEntity(pos)
                .getCapability(ForgeCapabilities.FLUID_HANDLER, side)
                .orElse(null);
//?}
    }

    private static void assertRefusedWithoutConsumption(GameTestHelper helper, BasicMachineBlockEntity machine, Recipe row) {
        var map = machine.recipeMap();
        try {
            helper.assertTrue(map.addRecipe(row) == row, "Fixture row was rejected");
            var items = machine.autoIOInventory().items();
            items.setStackInSlot(0, new ItemStack(Items.ECHO_SHARD));
            helper.assertTrue(machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                    "Compressor did not accept its rated energy packet");
            BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
            helper.assertTrue(items.getStackInSlot(0).is(Items.ECHO_SHARD) && machine.recipeDetails() == null
                    && machine.inspectionPendingFluids().isEmpty() && machine.inspectionPendingItemCount() == 0,
                    "Machine started a batch that cannot deliver all its products");
        } finally {
            map.removeAll(List.of(row));
        }
    }

    private static BlockEntity place(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return helper.getLevel().getBlockEntity(pos);
    }
}

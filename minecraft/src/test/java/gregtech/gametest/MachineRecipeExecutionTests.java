package gregtech.gametest;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTValues;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.CokeOvenControllerBlockEntity;
import gregtech.content.blockentity.machine.FusionReactorControllerBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.multiblock.ControllerDeclarations;
import gregtech.content.recipe.DyeProcessingRecipes;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRecipeExecutionTests {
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
        var fluids = BlockCapabilities.fluidHandler(bowl, null);
        var colors = DyeColor.values();
        var water = FluidAmount.of(Fluids.WATER, 144);
        for (int first = 0; first < colors.length; first++) {
            for (int second = first + 1; second < colors.length; second++) {
                var left = dye(colors[first]);
                var right = dye(colors[second]);
                var expected = map.findRecipe(List.of(left, right), List.of(water), false, map.itemInputSlots, map.itemOutputSlots);
                helper.assertTrue(expected != null && expected.fluidOutputs.length == 1, "Missing dye row for " + left + " and " + right);
                bowl.inventory().setStackInSlot(0, left);
                bowl.inventory().setStackInSlot(1, right);
                helper.assertTrue(fluids.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 144 && bowl.process(null),
                        "Bowl failed to process " + left + " and " + right);
                var actual = fluids.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
                helper.assertTrue(actual.fluid() == expected.fluidOutputs[0].fluid() && actual.amount() == 216,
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
                null, null, new FluidAmount[]{FluidAmount.of(Fluids.WATER, 1)}, 1, 1, 0).withPriority(20);
        assertRefusedWithoutConsumption(helper, machine, row);

        var noItemSlots = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.no_item_output", "Test", "textures/gui/test")
                .items(1, 0, 1).fluids(0, 1, 0).build());
        try {
            machine = replaceMachine(machine, new BasicMachineSpec(spec.id(), spec.namespace(), spec.machineName(), spec.casing(), noItemSlots,
                    spec.energy(), spec.processing(), spec.layout(), spec.auxiliaryEnergy()));
            assertRefusedWithoutConsumption(helper, machine, row);
        } finally {
            replaceMachine(machine, spec);
            RecipeMap.unregister(noItemSlots);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void cachedRecipePortsFollowTheWorldFaceNotTheMachine(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "centrifuge_titanium");
        var level = helper.getLevel();
        var pos = machine.getBlockPos();
        var spec = machine.spec();
        var layout = spec.layout();
        var faces = FaceConfig.builder().itemOut(FaceConfig.FRONT).fluidOut(FaceConfig.FRONT).build();
        var frontOnly = new BasicMachineSpec.Layout(layout.kind(), faces, layout.structureKeys(), layout.io(),
                layout.energySources(), layout.suppressSideAutoInput(), layout.unlimitedOutputTanks());
        machine = replaceMachine(machine, new BasicMachineSpec(spec.id(), spec.namespace(), spec.machineName(), spec.casing(),
                spec.recipeMap(), spec.energy(), spec.processing(), frontOnly, spec.auxiliaryEnergy()));
        var north = machine.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, north);
        int slot = machine.visibleInputSlots();
        int tank = machine.getTanksInput().length;
        machine.inventory().setStackInSlot(machine.inputSlots(), new ItemStack(Items.IRON_INGOT, 4));
        machine.getTanksOutput()[0].setFluid(FluidAmount.of(Fluids.WATER, 3_000_000_000L));
        var items = BlockCapabilities.itemHandler(level, pos, Direction.NORTH);
        var fluids = BlockCapabilities.fluidHandler(level, pos, Direction.NORTH);
        var unsided = machine.resolveGTFluidCapability(null);
        helper.assertTrue(items.extractItem(slot, 1, true).is(Items.IRON_INGOT)
                        && fluids.drain(30, GTFluidHandler.FluidAction.SIMULATE).amount() == 30
                        && unsided.getTankCapacityLong(tank) == Long.MAX_VALUE,
                "The active face did not expose the output slots and long tank");
        items.getStackInSlot(slot).shrink(2);
        level.setBlockAndUpdate(pos, north.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        helper.assertTrue(items.extractItem(slot, 1, false).isEmpty()
                        && fluids.drain(30, GTFluidHandler.FluidAction.EXECUTE).isEmpty()
                        && BlockCapabilities.itemHandler(level, pos, Direction.NORTH) == null
                        && BlockCapabilities.fluidHandler(level, pos, Direction.NORTH) == null
                        && BlockCapabilities.itemHandler(level, pos, Direction.EAST).extractItem(slot, 1, true).is(Items.IRON_INGOT)
                        && unsided.getFluidInTank(tank).amount() == 3_000_000_000L,
                "A cached outlet rotated with the machine or the unsided view lost its contents");
        level.setBlockAndUpdate(pos, north);
        var control = machine.machineControl(null);
        machine.onChunkUnloaded();
        machine.tick();
        helper.assertTrue(!control.available() && !control.setEnabled(false)
                        && !control.setExternalSignal(Direction.NORTH, 15)
                        && items.extractItem(slot, 1, false).isEmpty()
                        && unsided.drain(30, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A suspended machine accepted transfers");
        machine.onLoad();
        helper.assertTrue(control.available() && control.enabled() && control.externalSignal(Direction.NORTH) == 0
                        && items.extractItem(slot, 1, false).is(Items.IRON_INGOT)
                        && fluids.drain(30, GTFluidHandler.FluidAction.EXECUTE).amount() == 30
                        && machine.inventory().getStackInSlot(machine.inputSlots()).getCount() == 3
                        && machine.getTanksOutput()[0].getAmount() == 2_999_999_970L,
                "The original cached outlets did not resume against the same storage");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, north);
        helper.assertTrue(!control.available() && !control.setEnabled(true)
                        && items.getSlots() == 0 && fluids.getTanks() == 0
                        && unsided.drain(30, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A stale outlet survived block replacement");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void cokeOvenRenewsIgnitionBeforeReservingTheNextBatch(GameTestHelper helper) {
        var oven = (CokeOvenControllerBlockEntity) place(helper, "coke_oven_main");
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var map = oven.recipeMap();
        var row = new Recipe(new ItemStack[] {new ItemStack(Items.ECHO_SHARD)},
                new ItemStack[] {new ItemStack(Items.DIAMOND)}, null, null, null, 2, 1, 0).withPriority(40);
        try {
            helper.assertTrue(map.addRecipe(row) == row, "Oven fixture row rejected");
            var detector = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                    "gt6ce", MachineCoverSpec.SUCCESS.id));
            helper.assertTrue(oven.attachCover(Direction.UP, new ItemStack(detector)), "Missing success detector");
            var slots = oven.inventory();
            slots.setStackInSlot(0, new ItemStack(Items.ECHO_SHARD));
            // Only drive the formed mirror. The structure tracker has its own integration tests.
            oven.structureFormedChanged(true);
            Runnable tick = () -> BasicMachineBlockEntity.serverTick(level, oven.getBlockPos(), oven.getBlockState(), oven);
            tick.run();
            helper.assertTrue(!slots.getStackInSlot(0).isEmpty() && oven.recipeDetails() == null,
                    "A cold oven must not consume inputs");
            var saved = NbtCompat.saveWithoutMetadata(oven, lookup);
            saved.putInt("gt.coke_ignition", 2);
            NbtCompat.loadBlockEntity(oven, saved, lookup);
            tick.run();
            helper.assertTrue(slots.getStackInSlot(0).isEmpty() && oven.recipeDetails() != null
                            && oven.getRedstoneSignal(Direction.UP) == 0, "Expected the first paid TU step");
            slots.setStackInSlot(0, new ItemStack(Items.ECHO_SHARD));
            tick.run();
            helper.assertTrue(oven.ignitionReady() && slots.getStackInSlot(oven.inputSlots()).is(Items.DIAMOND)
                            && oven.getRedstoneSignal(Direction.UP) == 15 && oven.coverState().success()
                            && oven.recipeDetails() != null && slots.getStackInSlot(0).isEmpty()
                            && oven.getProgressPercent() == 0,
                    "Completion should renew expired ignition, reserve the next job and spend no extra TU");
            tick.run();
            helper.assertTrue(!oven.coverState().success() && oven.getRedstoneSignal(Direction.UP) == 0
                            && oven.getProgressPercent() > 0, "A completion pulse should last just one work interval");
            int progress = oven.getProgressPercent();
            helper.assertTrue(oven.getBlockState().getValue(BasicMachineBlock.LIT), "The paid step should light the oven");
            saved = NbtCompat.saveWithoutMetadata(oven, lookup);
            saved.putBoolean("gt.control_stopped", true);
            NbtCompat.loadBlockEntity(oven, saved, lookup);
            tick.run();
            helper.assertTrue(!oven.getBlockState().getValue(BasicMachineBlock.RUNNING)
                            && !oven.getBlockState().getValue(BasicMachineBlock.LIT)
                            && oven.getProgressPercent() == progress, "Reloading stopped should clear the lights, not the job");
        } finally {
            oven.structureFormedChanged(false);
            map.removeAll(List.of(row));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void fusionWaitsForChargeAndFinishesOnlyAfterDelivery(GameTestHelper helper) {
        var machine = (FusionReactorControllerBlockEntity) place(helper, "fusion_reactor_main");
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        var job = new CompoundTag();
        job.putLong("totalCharge", 16);
        job.putLong("charge", 8);
        job.putLong("duration", 2);
        job.putLong("outputEU", 32);
        job.putBoolean("passive", true);
        job.putBoolean("processing", true);
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND, 2), lookup));
        var products = new CompoundTag();
        products.put("items", items);
        job.put("products", products);
        saved.put("gt.fusion", job);
        NbtCompat.loadBlockEntity(machine, saved, lookup);
        var control = machine.machineControl(null);
        helper.assertTrue(!control.active(), "A stale processing latch must not bypass unpaid startup energy");
        helper.assertTrue(machine.getEnergyTypes(null).isEmpty()
                        && !machine.isEnergyAcceptingFrom(EnergyType.LU, null, true)
                        && machine.doInject(EnergyType.LU, null, 8, 1, true) == 0
                        && machine.doEnergyInjection(EnergyType.TU, Direction.UP, 1, 1, true) == 0
                        && machine.getEnergyDemanded(EnergyType.TU, null, 1) == 0
                        && control.energy() == 0 && control.energyCapacity() == 0 && machine.chargeRemaining() == 8,
                "The controller must not offer a second input alongside its LU structure ports");

        // Drive the executor's formed mirror only. No ring, structure ports or external LU/EU transfers here.
        machine.structureFormedChanged(true);
        Runnable tick = () -> FusionReactorControllerBlockEntity.serverTick(
                level, machine.getBlockPos(), machine.getBlockState(), machine);
        tick.run();
        helper.assertTrue(control.running() && !control.active() && !machine.isRunning()
                        && control.progress() == 0 && control.progressMax() == 2 && control.progressPerTick() == 0
                        && machine.chargeRemaining() == 8 && machine.inspectionPendingItemCount() == 1,
                "Waiting for LU must keep the reserved job without advancing it");
        control.setEnabled(false);
        tick.run();
        saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        helper.assertTrue(saved.contains("gt.fusion") && saved.contains("gt.energy") && saved.getLong("gt.energy") == 0
                        && !saved.contains("gt.machine")
                        && !saved.contains("gt.progress") && !saved.contains("gt.pending_outputs"),
                "Only the fusion executor may own the reserved job");
        NbtCompat.loadBlockEntity(machine, saved, lookup);
        helper.assertTrue(!control.enabled() && !control.running() && !control.active()
                        && machine.chargeRemaining() == 8 && control.progress() == 0,
                "A stopped reactor must reload stopped with its charge debt intact");
        helper.assertTrue(control.setEnabled(true), "The reactor refused to restart");
        tick.run();
        helper.assertTrue(control.running() && !control.active() && machine.chargeRemaining() == 8,
                "Restart must resume the charging phase, not grant a free start");

        var auto = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", MachineCoverSpec.AUTO_REDSTONE.id));
        helper.assertTrue(machine.attachCover(Direction.UP, new ItemStack(auto))
                        && control.setExternalSignal(Direction.UP, 15), "Auto redstone switch was not installed");
        saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        saved.getCompound("gt.fusion").putLong("charge", 0);
        NbtCompat.loadBlockEntity(machine, saved, lookup);
        var inventory = machine.inventory();
        int first = machine.inputSlots();
        helper.assertTrue(inventory.getSlots() >= first + 2, "Fusion fixture needs at least two output slots");
        inventory.setStackInSlot(first, new ItemStack(Items.DIAMOND, 63));
        for (int slot = first + 1; slot < inventory.getSlots(); slot++)
            inventory.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
        tick.run();
        helper.assertTrue(control.running() && control.active() && machine.isRunning()
                        && control.progress() == 1 && control.progressPerTick() == 1,
                "A paid job must advance one timed step without an EU receiver");
        helper.assertTrue(control.setExternalSignal(Direction.UP, 0), "Could not remove the start pulse");
        tick.run();
        helper.assertTrue(control.progress() == 2 && machine.isRunning() && !machine.coverState().success()
                        && inventory.getStackInSlot(first).getCount() == 64
                        && machine.inspectionPendingItemCount() == 1
                        && machine.inspectionPendingItems().get(0).getCount() == 1,
                "The switch must let the last pulse run, but partial delivery is not completion");
        saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        NbtCompat.loadBlockEntity(machine, saved, lookup);
        inventory = machine.inventory();
        tick.run();
        helper.assertTrue(control.active() && !machine.isRunning() && control.progress() == 2
                        && control.progressPerTick() == 0 && !machine.coverState().success()
                        && inventory.getStackInSlot(first).getCount() == 64,
                "A blocked retry after reload must not signal another generation pulse");
        inventory.setStackInSlot(first + 1, ItemStack.EMPTY);
        tick.run();
        var delivered = inventory.getStackInSlot(first + 1);
        helper.assertTrue(machine.coverState().success() && machine.inspectionPendingItemCount() == 0
                        && delivered.is(Items.DIAMOND) && delivered.getCount() == 1,
                "Opening an outlet must deliver only the retained remainder");
        tick.run();
        helper.assertTrue(!control.enabled() && !control.running() && !control.active() && !machine.coverState().success(),
                "Auto redstone must sample the completion edge before the executor clears it");
        machine.structureFormedChanged(false);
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
            GTFluidHandler inputFace = null;
            for (Direction side : Direction.values()) {
                var candidate = BlockCapabilities.fluidHandler(level, pos, side);
                if (candidate != null && candidate.fill(water, GTFluidHandler.FluidAction.SIMULATE) == 100_000) {
                    inputFace = candidate;
                    break;
                }
            }
            helper.assertTrue(inputFace != null,
                    "Centrifuge fluid capability did not expose 100,000 mB capacity for " + field);
            helper.assertTrue(inputFace.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 100_000,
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
                .map(field -> BuiltInRegistries.FLUID.getKey(DyeProcessingRecipes.fluid(field, 1).fluid()).toString())
                .toList();
        try {
            var direct = waters.apply(new Recipe(
                    new ItemStack[] {new ItemStack(Items.COBBLESTONE)},
                    new ItemStack[] {new ItemStack(Items.STONE)},
                    null,
                    new FluidAmount[] {waters.stack(12_000)},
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
                    new FluidAmount[] {waters.stack(25_000)},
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

    /** Exercise custom ratings and layouts on a new sealed host, never reconfigure a live store. */
    static BasicMachineBlockEntity replaceMachine(BasicMachineBlockEntity previous, BasicMachineSpec spec) {
        var level = previous.getLevel();
        var machine = ControllerDeclarations.recipe(spec).create(
                previous.getType(), previous.getBlockPos(), previous.getBlockState());
        level.setBlockEntity(machine);
        return machine;
    }

    private static BlockEntity place(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return helper.getLevel().getBlockEntity(pos);
    }
}

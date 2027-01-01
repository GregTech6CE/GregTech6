package gregtech.gametest;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.machine.BlockFace;
import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.CokeOvenControllerBlockEntity;
import gregtech.content.blockentity.machine.FusionReactorControllerBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.multiblock.ControllerDeclarations;
import gregtech.content.recipe.DyeProcessingRecipes;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineDirections;
import gregtech.engine.inventory.menu.MachineMenuHost;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testcompat.TestGameCompat;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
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
    public static void latheFitsPartAndExactRemainsInTwoSlots(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "lathe_bronze");
        var facing = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var outlet = MachineDirections.absolute(facing, machine.faceConfig().itemAutoOutput());
        helper.getLevel().setBlockAndUpdate(machine.getBlockPos().relative(outlet), Blocks.STONE.defaultBlockState());
        helper.assertTrue(machine.inputSlots() == 1 && machine.outputSlots() == 2, "Expected the standard lathe layout");
        var rod = GTItems.getStack(MaterialPrefix.stick, Materials.Copper);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.billet, Materials.Copper), rod,
                GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Copper, 12));
        assertLatheBatch(helper, machine, new ItemStack(Items.COPPER_INGOT), rod,
                GTItems.getStack(MaterialPrefix.dustSmall, Materials.Copper, 2));
        var dust = GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Diamond, 9);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.gemChipped, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.bolt, Materials.Diamond), dust);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.gemFlawed, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.bolt, Materials.Diamond, 3), dust);
        helper.succeed();
    }

    private static void assertLatheBatch(GameTestHelper helper, BasicMachineBlockEntity machine,
            ItemStack input, ItemStack part, ItemStack dust) {
        var map = machine.recipeMap();
        var row = map.findRecipe(List.of(input), List.of(), false, map.itemInputSlots, map.itemOutputSlots);
        helper.assertTrue(map.containsInput(input) && row != null && row.itemOutputs.length == 2
                && ItemStack.matches(row.itemOutputs[0], part) && ItemStack.matches(row.itemOutputs[1], dust),
                "Expected an executable two-stack lathe recipe for " + input);
        var facing = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var inlet = MachineDirections.absolute(facing, machine.faceConfig().itemAutoInput());
        var port = BlockCapabilities.itemHandler(machine, inlet);
        helper.assertTrue(port != null && port.insertItem(0, input.copy(), false).isEmpty(), "Lathe rejected " + input);
        var inventory = machine.inventory();
        for (int tick = 0; tick < 150 && inventory.getStackInSlot(1).isEmpty(); tick++) {
            machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true);
            BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
        helper.assertTrue(inventory.getStackInSlot(0).isEmpty()
                && ItemStack.matches(inventory.extractItem(1, 64, false), part)
                && ItemStack.matches(inventory.extractItem(2, 64, false), dust),
                "Wrong lathe output or lost remains for " + input);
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
        var offer = items.extractItem(slot, 4, true);
        helper.assertTrue(offer.is(Items.IRON_INGOT) && offer.getCount() == 4
                        && fluids.drain(30, GTFluidHandler.FluidAction.SIMULATE).amount() == 30
                        && unsided.getTankCapacityLong(tank) == Long.MAX_VALUE,
                "The active face did not expose the output slots and long tank");
        // The queried stack is borrowed. A simulated extraction, in contrast, must be independent.
        offer.shrink(2);
        helper.assertTrue(items.getStackInSlot(slot).getCount() == 4,
                "Changing a simulated offer must not consume the cached outlet");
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
    public static void basicMachinePressureReportsOnlyInputTanks(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "centrifuge_titanium");
        machine.getTanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 125));
        machine.getTanksOutput()[0].setFluid(FluidAmount.of(Fluids.LAVA, 500));
        assertPressure(helper, machine, 125);
        helper.succeed();
    }

    private static void assertPressure(GameTestHelper helper, MachineMenuHost target, long amount) {
        long capacity = 0;
        for (int tank = 0; tank < target.spec().recipeMap().fluidInputTanks; tank++)
            capacity += target.getTankCapacityLong(tank);
        for (var side : Direction.values()) {
            var face = BlockFace.of(side.ordinal());
            helper.assertTrue(target instanceof CompressionSensorSource source
                            && ProtocolSlot.COMPRESSION.find(target, side) == source
                            && source.gibblValue(face) == amount && source.gibblMaximum(face) == capacity,
                    "Public pressure source and sensor lookup must agree on " + side);
        }
    }

    @GameTest(template = "test_empty")
    public static void fusionScrewdriverGatesInputMergingAndNewReactions(GameTestHelper helper) {
        var machine = (FusionReactorControllerBlockEntity) place(helper, "fusion_reactor_main");
        var level = helper.getLevel();
        var player = TestGameCompat.mockPlayer(helper);
        var pos = machine.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        Runnable cycle = () -> {
            var tool = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            helper.assertTrue(machine.consumesTool(tool) && TestGameCompat.useItemOn(
                    machine.getBlockState(), tool, level, player, InteractionHand.MAIN_HAND, hit),
                    "A screwdriver on the bare controller must change processing mode");
        };
        var map = machine.spec().recipeMap();
        var row = new Recipe(new ItemStack[] {new ItemStack(Items.ECHO_SHARD)}, null, null,
                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)},
                new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 50)}, 1, 0, 0);
        try {
            helper.assertTrue(map.addRecipe(row) == row, "Fusion fixture row rejected");
            machine.structureFormedChanged(true);
            var items = machine.componentItems(Direction.UP);
            var fluids = machine.componentFluids(Direction.UP);
            var shard = new ItemStack(Items.ECHO_SHARD);
            helper.assertTrue(items.insertItem(0, new ItemStack(Items.ECHO_SHARD, 2), false).isEmpty()
                            && fluids.fill(FluidAmount.of(Fluids.WATER, 300), GTFluidHandler.FluidAction.EXECUTE) == 300,
                    "Could not supply the reactor");

            cycle.run();
            int outputSlot = machine.inputSlots();
            int outputTank = map.fluidInputTanks;
            machine.inventory().setStackInSlot(outputSlot, new ItemStack(Items.DIAMOND));
            machine.tick();
            helper.assertTrue(items.getStackInSlot(0).getCount() == 2 && items.insertItem(0, shard, true).isEmpty(),
                    "Mode 1 must wait for item outputs but permit input merging");
            machine.inventory().setStackInSlot(outputSlot, ItemStack.EMPTY);
            machine.tick();
            helper.assertTrue(items.getStackInSlot(0).getCount() == 1 && machine.getFluidInTank(outputTank).amount() == 50,
                    "A filled output tank must prevent an immediate second reservation");
            assertPressure(helper, machine, 200);

            cycle.run();
            helper.assertTrue(!items.insertItem(0, shard, false).isEmpty(), "Mode 2 must reject input merging");
            machine.tick();
            helper.assertTrue(items.getStackInSlot(0).isEmpty() && machine.getFluidInTank(outputTank).amount() == 100,
                    "Mode 2 must allow a new reaction with occupied outputs");

            cycle.run();
            helper.assertTrue(items.insertItem(0, shard.copy(), false).isEmpty()
                            && !items.insertItem(0, shard, true).isEmpty(), "Mode 3 must fill only empty slots");
            machine.tick();
            helper.assertTrue(items.getStackInSlot(0).getCount() == 1, "Mode 3 must also wait for fluid outputs");

            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.MAGNIFYING_GLASS));
            var messages = new ArrayList<Component>();
            machine.useMultiblockTool(new UseOnContext(player, InteractionHand.MAIN_HAND, hit), messages);
            helper.assertTrue(messages.size() >= 3
                            && messages.get(0).equals(Component.translatable("message.gt6ce.machine.output_empty"))
                            && messages.get(1).equals(Component.translatable("message.gt6ce.machine.input_empty")),
                    "The magnifier must report both settings before the structure status");

            cycle.run();
            helper.assertTrue(items.insertItem(0, shard, true).isEmpty(), "Default mode must allow merging again");
            machine.tick();
            helper.assertTrue(machine.getFluidInTank(outputTank).amount() == 150, "Default mode must resume processing");
        } finally {
            machine.structureFormedChanged(false);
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
        var inspection = ProtocolSlot.INSPECTION.find(machine, null);
        helper.assertTrue(!gregtech.api.addon.platform.EnergyBlock.class.isInstance(machine)
                        && inspection != null && inspection.inspectionItems().program().isEmpty()
                        && machine.autocraftingProgram() == null
                        && control.energy() == 0 && control.energyCapacity() == 0 && machine.chargeRemaining() == 8,
                "The controller must not offer a second input alongside its LU structure ports");

        // Drive the executor's formed mirror only. No ring, structure ports or external LU/EU transfers here.
        machine.structureFormedChanged(true);
        Runnable tick = () -> FusionReactorControllerBlockEntity.serverTick(
                level, machine.getBlockPos(), machine.getBlockState(), machine);
        tick.run();
        helper.assertTrue(control.running() && !control.active() && !machine.isRunning()
                        && control.progress() == 0 && control.progressMax() == 2 && control.progressPerTick() == 0
                        && machine.chargeRemaining() == 8 && inspection.inspectionPendingItemCount() == 1,
                "Waiting for LU must keep the reserved job without advancing it");
        control.setEnabled(false);
        tick.run();
        helper.assertTrue(!machine.getBlockState().getValue(BasicMachineBlock.RUNNING)
                        && !machine.getBlockState().getValue(BasicMachineBlock.LIT),
                "A stopped reactor must stay dark even with a reserved job");
        saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        helper.assertTrue(saved.contains("gt.fusion") && saved.contains("gt.energy") && saved.getLong("gt.energy") == 0
                        && !saved.contains("gt.machine") && !saved.contains("gt.machine_tools")
                        && !saved.contains("gt.autocrafting.program")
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
        machine.structureFormedChanged(false);
        tick.run();
        helper.assertTrue(!machine.getBlockState().getValue(BasicMachineBlock.RUNNING)
                        && machine.chargeRemaining() == 8, "Losing the ring must suspend the reserved job");
        machine.structureFormedChanged(true);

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
                        && inspection.inspectionPendingItemCount() == 1
                        && inspection.inspectionPendingItems().get(0).getCount() == 1,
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
        helper.assertTrue(machine.coverState().success() && inspection.inspectionPendingItemCount() == 0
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
                            && !ProtocolSlot.INSPECTION.find(machine, null).inspectionPendingFluids().isEmpty(),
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

    @GameTest(template = "test_empty")
    public static void rollingAndSawingCastBlocksRespectContentsButNotNames(GameTestHelper helper) {
        var copper = GTMaterialRegistry.get("Copper");
        var block = GTBlocks.getStack(BlockMaterialPrefix.blockSolid, copper);
        helper.assertTrue(!block.isEmpty() && !block.is(Items.COPPER_BLOCK), "Expected the GT cast copper block");
        var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
        anvil.getSlot(0).set(block.copy());
        anvil.setItemName("Lucky");
        var named = anvil.getSlot(2).getItem().copy();
        var plain = MaterialEquivalence.pureBlockForm(block);
        helper.assertTrue(named.is(block.getItem()) && named.getHoverName().getString().equals("Lucky")
                        && plain != null && plain.equals(MaterialEquivalence.processingBlockForm(named))
                        && MaterialEquivalence.pureBlockForm(named) == null,
                "Anvil naming preserves the processing form but forbids plain substitution");
        var loaded = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), helper.getLevel().registryAccess()));
        StackData.update(loaded, tag -> tag.put("Items", items));
        assertCastCopperProcessing(helper, "rollingmill_steel", block, named, loaded, 0,
                GTItems.getStack(MaterialPrefix.plateDense, copper));
        assertCastCopperProcessing(helper, "buzzsaw_steel", block, named, loaded, 448,
                GTItems.getStack(MaterialPrefix.plate, copper, 8), GTItems.getStack(MaterialPrefix.dust, copper));
        helper.succeed();
    }

    private static void assertCastCopperProcessing(GameTestHelper helper, String id, ItemStack block, ItemStack named,
            ItemStack loaded, int water, ItemStack... expected) {
        List<FluidAmount> fluids = water == 0 ? List.of() : List.of(FluidAmount.of(Fluids.WATER, water));
        int plainTicks = 0;
        for (var input : List.of(block, named)) {
            var machine = (BasicMachineBlockEntity) place(helper, id);
            // Both machines eject finished stacks into air on the right before serverTick returns.
            helper.getLevel().setBlockAndUpdate(machine.getBlockPos().west(), Blocks.STONE.defaultBlockState());
            var map = machine.recipeMap();
            var row = map.findRecipe(List.of(input), fluids, true, map.itemInputSlots, map.itemOutputSlots);
            helper.assertTrue(row != null && !row.matchesItemInput(0, new ItemStack(Items.COPPER_BLOCK))
                            && map.findRecipe(List.of(loaded), fluids, true, map.itemInputSlots, map.itemOutputSlots) == null,
                    id + " must process the cast block, not a storage block or a block carrying contents");
            var port = BlockCapabilities.itemHandler(machine, Direction.EAST);
            helper.assertTrue(port != null && ItemStack.matches(port.insertItem(0, loaded.copy(), false), loaded)
                            && port.insertItem(0, input.copy(), false).isEmpty(),
                    id + " automation must reject stored contents and accept " + input);
            if (water > 0) {
                var top = BlockCapabilities.fluidHandler(machine, Direction.UP);
                helper.assertTrue(top != null && top.fill(fluids.get(0), GTFluidHandler.FluidAction.EXECUTE) == water,
                        id + " must accept the exact coolant amount");
            }
            var slots = machine.inventory();
            int ticks = 0;
            while (slots.getStackInSlot(machine.inputSlots()).isEmpty() && ticks < 600) {
                machine.doInject(machine.spec().energyTag(), Direction.SOUTH, machine.spec().energyInMax(), 1, true);
                BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
                ticks++;
            }
            helper.assertTrue(slots.getStackInSlot(0).isEmpty() && (water == 0 || machine.getTanksInput()[0].getAmount() == 0),
                    id + " must consume one cast block and " + water + " mB water");
            for (int i = 0; i < expected.length; i++) {
                int slot = machine.inputSlots() + i;
                helper.assertTrue(ItemStack.matches(slots.getStackInSlot(slot), expected[i]),
                        id + " expected " + expected[i] + " in slot " + slot + " for " + input.getHoverName().getString()
                                + ", got " + slots.getStackInSlot(slot) + " after " + ticks + " ticks");
                slots.setStackInSlot(slot, ItemStack.EMPTY);
            }
            if (plainTicks == 0) plainTicks = ticks;
            else helper.assertTrue(ticks == plainTicks, id + " processing time must not depend on the name");
            helper.getLevel().removeBlock(machine.getBlockPos(), false);
        }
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
            var inspection = ProtocolSlot.INSPECTION.find(machine, null);
            helper.assertTrue(items.getStackInSlot(0).is(Items.ECHO_SHARD) && machine.recipeDetails() == null
                    && inspection.inspectionPendingFluids().isEmpty() && inspection.inspectionPendingItemCount() == 0,
                    "Machine started a batch that cannot deliver all its products");
        } finally {
            map.removeAll(List.of(row));
        }
    }

    /** Exercise custom ratings and layouts on a new sealed host, never reconfigure a live store. */
    static BasicMachineBlockEntity replaceMachine(BasicMachineBlockEntity previous, BasicMachineSpec spec) {
        var level = previous.getLevel();
        var machine = (BasicMachineBlockEntity) ControllerDeclarations.recipe(spec).create(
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

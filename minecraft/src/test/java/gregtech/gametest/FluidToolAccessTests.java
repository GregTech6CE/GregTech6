package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.blockentity.machine.FuelTurbineBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Tap and nozzle access searches output tanks, then input tanks, without opening the facing capability. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidToolAccessTests {

    private FluidToolAccessTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void drainCannotHarvestReplenishedOil(GameTestHelper helper) {
        var level = helper.getLevel();
        var fallingPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var directPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var fallingDrum = placeDrainedSteelDrum(helper, fallingPos);
        var directDrum = placeDrainedSteelDrum(helper, directPos);
        for (int y = 1; y <= 2; y++) {
            for (var side : Direction.Plane.HORIZONTAL)
                level.setBlockAndUpdate(fallingPos.above(y).relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(fallingPos.above(3), Blocks.STONE.defaultBlockState());
        for (var side : Direction.Plane.HORIZONTAL)
            level.setBlockAndUpdate(directPos.above().relative(side), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(directPos.above(2), Blocks.STONE.defaultBlockState());
        var oil = Mc.block(Mc.gregtechId("liquid_medium_oil")).defaultBlockState();
        level.setBlockAndUpdate(fallingPos.above(2), oil);
        level.setBlockAndUpdate(directPos.above(), oil);

        long start = level.getGameTime();
        int flowDelay = Math.max(1, oil.getFluidState().getType().getTickDelay(level));
        int minDrainTick = flowDelay + 3;
        int drainTick = minDrainTick
                + Math.floorMod(
                        CoverAttachmentBehaviors.DRAIN_PHASE - (start + minDrainTick),
                        CoverAttachmentBehaviors.DRAIN_PERIOD);
        helper.runAtTickTime(drainTick + 2, () -> {
            var column = level.getFluidState(fallingPos.above());
            helper.assertTrue(
                    !column.isEmpty() && !column.isSource() && level.getFluidState(fallingPos.above(2)).isSource(),
                    "a source feeds the falling column");
            helper.assertTrue(fallingDrum.getFluidInTank(0).isEmpty(), "falling oil must not fill a drum");
            helper.assertTrue(
                    directDrum.getFluidInTank(0).amount() == 1000 && level.isEmptyBlock(directPos.above()),
                    "direct oil source is collected exactly once");
            helper.succeed();
        });
    }

    private static TankBlockEntity placeDrainedSteelDrum(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(
                drum != null && drum.attachCover(Direction.UP, new ItemStack(Mc.item(Mc.gregtechId("drain")))),
                "drain installed on top of steel drum");
        return drum;
    }

    @GameTest(template = "test_empty")
    public static void onlyFiniteGasCanBeDrainedInQuanta(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var sink = new FluidTankGT(375);
        var water = Mc.block(Mc.gregtechId("watergeothermal")).defaultBlockState();
        level.setBlockAndUpdate(pos.above(), water);
        helper.assertFalse(CoverAttachmentBehaviors.tickDrain(level, pos, Direction.UP, sink, 5),
                "no partial drain of an ordinary source");
        helper.assertTrue(sink.isEmpty() && level.getFluidState(pos.above()).isSource(), "source retained intact");
        level.setBlockAndUpdate(pos.below(), Mc.block(Mc.gregtechId("gas_natural_gas")).defaultBlockState());
        helper.assertTrue(CoverAttachmentBehaviors.tickDrain(level, pos, Direction.DOWN, sink, 5)
                        && sink.getAmount() == 375 && level.getFluidState(pos.below()).getAmount() == 5,
                "finite gas transfers three quanta and retains five");
        var rest = new FluidTankGT(1000);
        helper.assertTrue(CoverAttachmentBehaviors.tickDrain(level, pos, Direction.DOWN, rest, 25)
                        && rest.getAmount() == 625 && level.isEmptyBlock(pos.below()),
                "the non-source gas remainder is still drainable");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void compositionHostDropsDoNotCarryWorkingInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        mixer.inventory().setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 3));
        helper.assertTrue(mixer.inventory().getStackInSlot(0).getCount() == 3, "missing mixer inventory");
        level.removeBlock(pos, false);
        var drops = net.minecraft.world.level.block.Block.getDrops(state, level, pos, mixer);
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem())
                        && !BlockEntityData.has(drops.get(0)),
                "A removed mixer kept its working data on the item: " + drops);
        helper.succeed();
    }

    private static FluidPipeBlockEntity verticalPipe(GameTestHelper helper, int x, int z) {
        return FluidNetworkTests.pipe(helper, x, z, "pipe_large_steel", Direction.UP, Direction.DOWN);
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void basicMachineUpdatesRedstoneAndFluidAccessWhenCoversChange(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var water = FluidAmount.of(Fluids.WATER, 50);
        var simulate = GTFluidHandler.FluidAction.SIMULATE;
        for (Direction side : Direction.values()) {
            var open = fluidCapability(level, pos, side);
            if (open == null || open.fill(water, simulate) == 0) continue;

            var detector = new ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "activity_detector_running")));
            gregtech.content.cover.CoverStackData.putBoolean(detector, "gt.cover.inverted", true);
            helper.assertTrue(machine.attachCover(side, detector)
                            && machine.hasRedstoneCover() && machine.getRedstoneSignal(side) == 15,
                    "The inverted activity detector did not signal on the idle mixer");
            helper.assertTrue(machine.panels().configure(side, true, false) && machine.getStrongRedstoneSignal(side) == 15,
                    "The detector did not switch to a strong redstone output");
            machine.removeCover(side);
            helper.assertTrue(machine.getRedstoneSignal(side) == 0, "Cover removal left a redstone signal behind");

            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "shutter_cover")));
            gregtech.content.cover.CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(machine.attachCover(side, shutter), "Could not attach the shutter");
            var closed = fluidCapability(level, pos, side);
            helper.assertTrue(closed != null && closed.fill(water, simulate) == 0 && open.fill(water, simulate) == 0,
                    "The shutter did not block both new and cached fluid handlers");
            machine.removeCover(side);
            var reopened = fluidCapability(level, pos, side);
            helper.assertTrue(reopened != null && reopened.fill(water, simulate) == water.amount(),
                    "Cover removal did not reopen the input face");
            helper.succeed();
            return;
        }
        helper.assertTrue(false, "The mixer fixture has no fluid input face");
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void toolAccessDrainsOutputTanksBeforeInputs(GameTestHelper helper) {
        var map = new RecipeMap(RecipeMapSpec.builder("gt6ce_test_fluid_tool", "Tool Access", "textures/gui/test")
                .items(1, 0, 0)
                .fluids(1, 1, 0)
                .build());
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksOutput()[0].setFluid(FluidAmount.of(Fluids.LAVA, 500));
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 500));

            var drain = inventory.tanks().tool(false);
            helper.assertTrue(drain.getTanks() == 2
                            && drain.getFluidInTank(0).fluid() == Fluids.LAVA
                            && drain.getFluidInTank(1).fluid() == Fluids.WATER,
                    "The tool view does not list output tanks before input tanks");
            helper.assertTrue(drain.drain(100, GTFluidHandler.FluidAction.SIMULATE).fluid() == Fluids.LAVA,
                    "A simulated tool drain did not prefer the output tank");
            helper.assertTrue(drain.drain(600, GTFluidHandler.FluidAction.EXECUTE).amount() == 500,
                    "The tool drain did not empty the output tank first");
            helper.assertTrue(inventory.tanksOutput()[0].isEmpty()
                            && drain.drain(100, GTFluidHandler.FluidAction.EXECUTE).fluid() == Fluids.WATER,
                    "The tool drain did not fall back to the input tank");

            helper.assertTrue(inventory.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                    "The facing capability drained an input tank");

            var fill = inventory.tanks().tool(true);
            helper.assertTrue(fill.getTanks() == 1 && fill.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                    "The fill view exposed output tanks or a drain path");
            helper.assertTrue(fill.fill(FluidAmount.of(Fluids.WATER, 100), GTFluidHandler.FluidAction.EXECUTE) == 100,
                    "The fill view could not fill the input tank");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 60)
    public static void attachmentsReachInputTanksWithoutOpeningTheFacingCapability(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block machineBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        level.setBlockAndUpdate(pos, machineBlock.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(machine != null && machine.getTanksInput().length > 0,
                "The mixer fixture has no input tank");

        machine.getTanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 600));

        var tap = (FluidAttachmentBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        var tapAccess = tap.access(ProtocolSlot.FLUID_TOOL.find(machine, Direction.UP).fluidToolHandler(Direction.UP, false));
        helper.assertTrue(tapAccess.drain(200, GTFluidHandler.FluidAction.SIMULATE).amount() == 200,
                "A tap did not drain a liquid from an input tank");
        helper.assertTrue(tapAccess.drain(200, GTFluidHandler.FluidAction.EXECUTE).amount() == 200,
                "Executing the tap drain changed nothing");
        helper.assertTrue(tapAccess.fill(FluidAmount.of(Fluids.WATER, 100), GTFluidHandler.FluidAction.EXECUTE) == 0,
                "A tap filled a tank");

        boolean inputFace = false;
        for (var side : Direction.values()) {
            var facing = fluidCapability(level, pos, side);
            if (facing == null) continue;
            if (facing.fill(FluidAmount.of(Fluids.WATER, 1), GTFluidHandler.FluidAction.SIMULATE) > 0) {
                inputFace = true;
                helper.assertTrue(facing.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                        "The facing capability drained a recipe input tank");
            }
        }
        helper.assertTrue(inputFace, "No facing fluid capability delivered to an input tank");

        var funnel = (FluidAttachmentBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        var funnelAccess = funnel.access(ProtocolSlot.FLUID_TOOL.find(machine, Direction.UP).fluidToolHandler(Direction.UP, true));
        helper.assertTrue(funnelAccess.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A funnel drained the machine");

        var steam = GTFluids.amount("Steam", 400);
        helper.assertTrue(!steam.isEmpty(), "Steam is not registered");
        machine.getTanksInput()[0].setEmpty();
        machine.getTanksInput()[0].setFluid(steam);
        helper.assertTrue(tapAccess.drain(300, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A tap drained a gas");
        var nozzle = (FluidAttachmentBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "nozzle_steel"));
        var nozzleAccess = nozzle.access(ProtocolSlot.FLUID_TOOL.find(machine, Direction.UP).fluidToolHandler(Direction.UP, false));
        helper.assertTrue(nozzleAccess.drain(300, GTFluidHandler.FluidAction.EXECUTE).fluid() == steam.fluid(),
                "A nozzle did not drain a gas from an input tank");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void reactorTapRecoversOutputThenInputCoolant(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "reactor_core"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var reactor = (ReactorCoreBlockEntity) level.getBlockEntity(pos);
        var distilled = GTFluids.amount("DistW", 1000);
        var steam = GTFluids.amount("Steam", 500);
        helper.assertTrue(reactor != null && !distilled.isEmpty() && !steam.isEmpty(), "The reactor fixture is incomplete");
        reactor.input.setFluid(distilled);
        reactor.output.setFluid(steam);

        var tap = reactor.fluidToolHandler(Direction.UP, false);
        helper.assertTrue(tap != null && tap.drain(100, GTFluidHandler.FluidAction.SIMULATE).fluid() == steam.fluid(),
                "A tap did not prefer the reactor's output tank");
        helper.assertTrue(tap.drain(600, GTFluidHandler.FluidAction.EXECUTE).amount() == 500
                        && reactor.output.isEmpty(),
                "The tool drain did not empty the reactor output tank first");
        helper.assertTrue(tap.drain(100, GTFluidHandler.FluidAction.EXECUTE).fluid() == distilled.fluid(),
                "A tap did not recover leftover coolant from the input tank");
        helper.assertTrue(reactor.fluids.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "The facing capability drained reactor coolant");

        var fill = reactor.fluidToolHandler(Direction.UP, true);
        helper.assertTrue(fill != null && fill.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A funnel drained the reactor");
        helper.assertTrue(fill.isFluidValid(0, distilled)
                        && !fill.isFluidValid(0, FluidAmount.of(Fluids.WATER, 100)),
                "The reactor fill view did not restrict itself to coolant");
        var control = reactor.machineControl(null);
        reactor.onChunkUnloaded();
        control.setEnabled(true);
        helper.assertTrue(!control.available() && reactor.stopped && tap.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty()
                        && fill.fill(distilled, GTFluidHandler.FluidAction.EXECUTE) == 0 && reactor.input.getAmount() == 900,
                "An unloaded reactor accepted a held tool or control operation");
        reactor.onLoad();
        helper.assertTrue(control.available() && tap.drain(100, GTFluidHandler.FluidAction.EXECUTE).amount() == 100,
                "Held tools did not resume with the reactor");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fuelGeneratorTapDrainsTheFuelTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "fuel_api_test"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        var diesel = GTFluids.amount("Diesel", 800);
        helper.assertTrue(generator != null && !diesel.isEmpty(), "The fuel generator fixture is incomplete");
        helper.assertTrue(generator.fill(diesel, GTFluidHandler.FluidAction.EXECUTE) == 800,
                "The fixture generator rejected its fuel");

        helper.assertTrue(generator.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "The facing capability drained the generator's fuel tank");
        var tap = generator.fluidToolHandler(Direction.UP, false);
        helper.assertTrue(tap != null
                        && tap.drain(300, GTFluidHandler.FluidAction.EXECUTE).fluid() == diesel.fluid(),
                "A tap did not drain the generator's fuel tank");
        helper.assertTrue(tap.fill(diesel, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "A tap filled the generator");

        var fill = generator.fluidToolHandler(Direction.UP, true);
        helper.assertTrue(fill != null && fill.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A funnel drained the generator");
        helper.assertTrue(fill.isFluidValid(0, diesel)
                        && fill.fill(diesel, GTFluidHandler.FluidAction.SIMULATE) > 0,
                "The generator fill view did not reach the fuel tank");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fuelCycleWaitsForExhaustAndSpendsOnlyDeliveredEnergy(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "fuel_api_test"))
                .defaultBlockState().setValue(FuelGeneratorBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        var control = generator.machineControl(Direction.UP);
        helper.assertTrue(generator.fill(GTFluids.amount("Diesel", 3), execute) == 3, "The generator rejected diesel");
        generator.tick();
        generator.tick();
        helper.assertTrue(generator.fuelAmount() == 2 && generator.exhaustAmount() == 1
                        && generator.storedEnergy() == 448 && control.running() && !control.active(),
                "Output backpressure must retain a whole charge and prevent the next burn");

        var lookup = level.registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(generator, lookup);
        var full = new GTFluidTank(4000);
        full.setFluid(generator.getFluidInTank(1).withAmount(4000));
        saved.put("gt.exhaust0", NbtCompat.writeTank(full, new CompoundTag(), lookup));
        saved.putLong("gt.energy", 0);
        NbtCompat.loadBlockEntity(generator, saved, lookup);
        generator.tick();
        helper.assertTrue(generator.fuelAmount() == 2 && generator.exhaustAmount() == 4000
                        && generator.storedEnergy() == 0 && !control.running(),
                "A blocked exhaust consumed fuel or produced energy");

        var receiver = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_receiver"));
        level.setBlockAndUpdate(pos.north(), receiver.defaultBlockState());
        var sink = (BasicMachineBlockEntity) level.getBlockEntity(pos.north());
        control.setEnabled(false);
        helper.assertTrue(generator.drain(1, execute).amount() == 1, "Could not free space for one fuel charge");
        generator.tick();
        helper.assertTrue(generator.fuelAmount() == 2 && generator.storedEnergy() == 0 && sink.getEnergyTick() == 0,
                "The disabled generator burned or emitted energy");
        control.setEnabled(true);
        generator.tick();
        helper.assertTrue(generator.fuelAmount() == 1 && generator.exhaustAmount() == 4000
                        && generator.storedEnergy() == 448 - 32 && sink.getEnergyTick() == 32 && control.active(),
                "Reopening the exhaust did not burn once and pay for one delivered packet");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void generatorRetainsLegacyTanksAndClosesHeldViews(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "fuel_api_test"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        var diesel = GTFluids.amount("Diesel", 2);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        var pipe = fluidCapability(level, pos, Direction.NORTH);
        var tap = generator.fluidToolHandler(Direction.SOUTH, false);
        var control = generator.machineControl(Direction.SOUTH);
        helper.assertTrue(pipe != null && pipe.fill(diesel, execute) == 2, "No fuel intake on placement");
        generator.tick();
        control.setEnabled(false);
        helper.assertTrue(generator.fuelAmount() == 1 && generator.exhaustAmount() == 1
                        && generator.storedEnergy() == 64 * 7 && generator.isStopped(),
                "The generator did not buffer one diesel charge");

        generator.onChunkUnloaded();
        control.setEnabled(true);
        generator.tick();
        helper.assertTrue(!control.available() && generator.isStopped() && pipe.fill(diesel, execute) == 0
                        && generator.fill(diesel, execute) == 0 && tap.drain(1, execute).isEmpty()
                        && fluidCapability(level, pos, Direction.NORTH) == null,
                "An unloaded generator reopened a held view");
        var lookup = level.registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(generator, lookup);
        helper.assertTrue(saved.contains("gt.fuel") && saved.contains("gt.exhaust0") && saved.getBoolean("gt.formed")
                        && saved.getBoolean("gt.stopped") && saved.getLong("gt.energy") == 64 * 7
                        && !saved.contains("gt.machine"),
                "The generator changed its published save format");
        var restored = (FuelGeneratorBlockEntity) generator.getType().create(pos, generator.getBlockState());
        NbtCompat.loadBlockEntity(restored, saved, lookup);
        helper.assertTrue(restored.fuelAmount() == 1 && restored.exhaustAmount() == 1
                        && restored.storedEnergy() == 64 * 7 && restored.isStopped() && restored.isFormed()
                        && restored.fill(diesel, execute) == 0,
                "Detached restore lost contents or allowed automation");
        var partial = saved.copy();
        partial.remove("gt.exhaust0");
        NbtCompat.loadBlockEntity(restored, partial, lookup);
        helper.assertTrue(restored.fuelAmount() == 1 && restored.exhaustAmount() == 0,
                "An absent exhaust tank retained the previous load");
        partial = saved.copy();
        partial.remove("gt.fuel");
        NbtCompat.loadBlockEntity(restored, partial, lookup);
        helper.assertTrue(restored.fuelAmount() == 0 && restored.exhaustAmount() == 1,
                "An absent fuel tank retained the previous load");
        var rewritten = NbtCompat.saveWithoutMetadata(restored, lookup);
        NbtCompat.loadBlockEntity(restored, saved, lookup);
        NbtCompat.loadBlockEntity(restored, rewritten, lookup);
        helper.assertTrue(rewritten.contains("gt.fuel") && rewritten.contains("gt.exhaust0")
                        && !rewritten.contains("gt.machine") && restored.fuelAmount() == 0 && restored.exhaustAmount() == 1,
                "Resaving the cleared generator did not preserve the flat tank mapping");

        generator.onLoad();
        helper.assertTrue(control.available() && tap.drain(1, execute).amount() == 1
                        && generator.exhaustAmount() == 0 && generator.fuelAmount() == 1 && pipe.fill(diesel, execute) == 2,
                "Reattachment did not restore the original views or tap priority");
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var replacement = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        control.setEnabled(true);
        helper.assertTrue(replacement != generator && !control.available() && generator.isStopped()
                        && pipe.fill(diesel, execute) == 0 && tap.drain(1, execute).isEmpty()
                        && generator.fuelAmount() == 3 && replacement.fuelAmount() == 0,
                "A replaced generator accepted work through its old handles");

        var larger = new GTFluidTank(5000);
        larger.setFluid(diesel.withAmount(5000));
        var legacy = new CompoundTag();
        legacy.put("gt.fuel", NbtCompat.writeTank(larger, new CompoundTag(), lookup));
        NbtCompat.loadBlockEntity(replacement, legacy, lookup);
        var recovery = replacement.fluidToolHandler(Direction.SOUTH, false);
        helper.assertTrue(replacement.getTankCapacity(0) == 4000 && replacement.fuelAmount() == 5000
                        && replacement.fill(diesel, execute) == 0 && recovery.drain(1001, execute).amount() == 1001
                        && replacement.fill(diesel, execute) == 1 && replacement.fuelAmount() == 4000,
                "A smaller capacity discarded saved fuel or allowed filling above the new rating");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void turbineRechecksWorldFacesAndOnlySyncsFormation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "turbine_api_test"))
                .defaultBlockState().setValue(FuelGeneratorBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var turbine = (FuelTurbineBlockEntity) level.getBlockEntity(pos);
        var north = fluidCapability(level, pos, Direction.NORTH);
        var unsided = fluidCapability(level, pos, null);
        var diesel = GTFluids.amount("Diesel", 2);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(north != null && unsided != null && fluidCapability(level, pos, Direction.EAST) == null
                        && north.fill(diesel, GTFluidHandler.FluidAction.SIMULATE) == 2 && turbine.fuelAmount() == 0,
                "The turbine changed its intake faces or simulation mutated fuel");
        level.setBlockAndUpdate(pos, state.setValue(FuelGeneratorBlock.FACING, Direction.EAST));
        helper.assertTrue(fluidCapability(level, pos, Direction.NORTH) == null && north.fill(diesel, execute) == 0
                        && fluidCapability(level, pos, Direction.EAST) != null && unsided.fill(diesel, execute) == 2,
                "A cached port followed the rotation or the unsided intake was lost");
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(north.fill(diesel, execute) == 2 && turbine.fuelAmount() == 4,
                "The original world-face view did not reopen");

        var lookup = level.registryAccess();
        var snapshot = NbtCompat.getUpdateTag(turbine, lookup);
        helper.assertTrue(snapshot.contains("gt.formed_sync") && !snapshot.contains("gt.energy")
                        && !snapshot.contains("gt.fuel"), "A turbine update exposed the persistent state");
        var saved = NbtCompat.saveWithoutMetadata(turbine, lookup);
        saved.putBoolean("gt.formed", true);
        NbtCompat.loadBlockEntity(turbine, saved, lookup);
        turbine.tick();
        helper.assertTrue(!turbine.isFormed() && turbine.fuelAmount() == 4 && turbine.storedEnergy() == 0,
                "The saved formed bit authorized work without a valid structure");
        saved.putLong("gt.energy", 123);
        saved.putBoolean("gt.stopped", true);
        var replica = (FuelTurbineBlockEntity) turbine.getType().create(pos, state);
        NbtCompat.loadBlockEntity(replica, saved, lookup);
        var client = new ClientPreviewTestLevel(level);
        client.attach(pos, state, replica);
        ClientPreviewTestLevel.applyUpdateTag(replica, snapshot, lookup);
        ClientPreviewTestLevel.applyDataPacket(replica, turbine.getUpdatePacket(), lookup);
        var control = replica.machineControl(Direction.NORTH);
        control.setEnabled(true);
        helper.assertTrue(control.available() && !replica.isFormed()
                        && replica.fill(diesel, execute) == 0 && replica.fuelAmount() == 4
                        && replica.storedEnergy() == 123 && replica.isStopped(),
                "Client tracking or control rewrote the generator's saved state");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void tankTapBypassesAutoOutputFacesAndClosedCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(drum != null && drum.fill(FluidAmount.of(Fluids.WATER, 1000),
                        GTFluidHandler.FluidAction.EXECUTE) == 1000,
                "The drum fixture rejected water");

        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "shutter_cover")));
        gregtech.content.cover.CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(drum.attachCover(Direction.UP, shutter) && drum.panels().shuttered(Direction.UP),
                "The drum shutter fixture did not close");
        var covered = fluidCapability(level, pos, Direction.UP);
        helper.assertTrue(covered != null && covered.drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "The closed cover did not block the facing capability");
        var tap = drum.fluidToolHandler(Direction.UP, false);
        helper.assertTrue(tap != null && tap.drain(200, GTFluidHandler.FluidAction.SIMULATE).amount() == 200,
                "A tap did not bypass the closed cover");

        drum.removeCover(Direction.UP);
        drum.toggleAutoOutput();
        helper.assertTrue(fluidCapability(level, pos, Direction.DOWN) == null,
                "The auto-output face still exposed a fluid handler");
        var autoTap = drum.fluidToolHandler(Direction.DOWN, false);
        helper.assertTrue(autoTap != null && autoTap.drain(200, GTFluidHandler.FluidAction.EXECUTE).amount() == 200,
                "A tap on the auto-output face could not drain");

        drum.toggleSoftHammerState();
        helper.assertTrue(drum.getSoftHammerState(), "The drum fixture did not seal");
        helper.assertTrue(drum.fluidToolHandler(Direction.DOWN, false)
                        .drain(100, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "A sealed drum drained through a tap");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void garbageDumpTapRecoversStoredFluids(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block block = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "ender_garbage_dump"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var dump = (EnderGarbageDumpBlockEntity) level.getBlockEntity(pos);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var steam = GTFluids.amount("Steam", 400);
        helper.assertTrue(dump != null && !steam.isEmpty(), "The garbage dump fixture is incomplete");
        GarbageData.get(level).trash(water);
        GarbageData.get(level).trash(steam);

        var facing = fluidCapability(level, pos, Direction.UP);
        helper.assertTrue(facing != null && facing.drain(water, GTFluidHandler.FluidAction.SIMULATE).amount() > 0,
                "The garbage dump exposed no fluid capability");
        var tap = dump.fluidToolHandler(Direction.UP, false);
        helper.assertTrue(tap != null && tap.drain(water, GTFluidHandler.FluidAction.EXECUTE).amount() == 1000,
                "A tap did not recover garbage water");
        helper.assertTrue(tap.drain(steam, GTFluidHandler.FluidAction.EXECUTE).amount() == 400,
                "A tap did not recover garbage steam");
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var replacement = (EnderGarbageDumpBlockEntity) level.getBlockEntity(pos);
        GarbageData.get(level).trash(steam);
        try {
            helper.assertTrue(tap.drain(steam, GTFluidHandler.FluidAction.EXECUTE).isEmpty()
                            && facing.drain(steam, GTFluidHandler.FluidAction.SIMULATE).isEmpty(),
                    "retained dump views must not reach the server-wide pool after removal");
        } finally {
            replacement.drain(steam, GTFluidHandler.FluidAction.EXECUTE);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void garbageDumpSettlesTheOriginalPileThroughTheDrumPort(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"))
                .defaultBlockState();
        var data = new GarbageData();
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        data.trash(water);
        var drum = MachineDefinition.finish(new TankBlockEntity(pos, state) {
            @Override
            public int fill(FluidAmount resource, FluidAction action) {
                int filled = super.fill(resource, action);
                if (action.execute() && filled > 0) data.trash(lava);
                return filled;
            }
        });
        level.setBlockAndUpdate(pos, state);
        level.setBlockEntity(drum);
        var target = fluidCapability(level, pos, Direction.UP);
        helper.assertTrue(target != null, "the drum must expose its top port");
        drum.onChunkUnloaded();
        data.pushFluid(target, 16_000);
        helper.assertTrue(data.viewFluid(0).equals(water) && drum.getFluidInTank(0).isEmpty(),
                "a paused port cannot drain the pile");
        drum.onLoad();
        data.pushFluid(target, 16_000);
        data.pushFluid(target, 16_000);
        helper.assertTrue(drum.getFluidInTank(0).equals(water) && data.fluidCount() == 1 && data.viewFluid(0).equals(lava),
                "the drum receives the water once and rejects the newly inserted lava");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fluidContainerInteractionAlignsWithVanillaCreativeAndSurvival(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block tankBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(pos, tankBlock.defaultBlockState());
        var be = level.getBlockEntity(pos);
        helper.assertTrue(be instanceof TankBlockEntity, "The tank fixture did not create a TankBlockEntity");
        var tank = (TankBlockEntity) be;

        var creative = mockCreativePlayer(helper);
        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Creative water bucket did not fill the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                        && countItem(creative, net.minecraft.world.item.Items.WATER_BUCKET) == 1
                        && countItem(creative, net.minecraft.world.item.Items.BUCKET) == 0
                        && tank.getFluidInTank(0).amount() == 1000,
                "Creative external water bucket fill did not preserve water bucket or fill 1000 mB");

        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.BUCKET));
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Creative empty bucket did not drain the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                        && countItem(creative, net.minecraft.world.item.Items.BUCKET) == 1
                        && countItem(creative, net.minecraft.world.item.Items.WATER_BUCKET) == 1
                        && tank.getFluidInTank(0).isEmpty(),
                "Creative external bucket drain did not preserve empty bucket and deliver one water bucket");

        creative.getInventory().clearContent();
        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        creative.getAbilities().instabuild = false;
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Survival water bucket did not fill the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                        && tank.getFluidInTank(0).amount() == 1000,
                "Survival fill did not swap to an empty bucket");

        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Survival empty bucket did not drain the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                        && tank.getFluidInTank(0).isEmpty(),
                "Survival drain did not swap to a water bucket");
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void creativeEmptyBucketDrainsTankButNotPipeWithExistingWaterBucket(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipe = verticalPipe(helper, 3, 2);
        var pipePos = pipe.getBlockPos();
        var drumPos = pipePos.below();
        var drum = FluidNetworkTests.drum(helper, drumPos);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var inlet = BlockCapabilities.fluidHandler(pipe, Direction.UP);
        helper.assertTrue(
                drum.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && inlet != null && inlet.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && drum.getFluidInTank(0).amount() == 2000,
                "the drum must receive a second bucket through the pipe");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BUCKET, 2));

            var drumHit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.NORTH, drumPos, false);
            var drumRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    drumRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == 1000
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Creative drum drain did not preserve stacked bucket and deduplicate existing water bucket");

            var pipeHit = new net.minecraft.world.phys.BlockHitResult(
                    pipePos.getCenter(), Direction.UP, pipePos, false);
            var pipeRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(
                    pipeRes.consumesAction()
                            && pipe.getFluidInTank(0).isEmpty() && drum.getFluidInTank(0).equals(water)
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "clicking the pipe must not draw back delivered water or duplicate the existing bucket");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void creativeStackedGlassBottlesExtractRepeatedlyIntoInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipe = verticalPipe(helper, 3, 2);
        var pipePos = pipe.getBlockPos();
        var drumPos = pipePos.below();
        var drum = FluidNetworkTests.drum(helper, drumPos);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        helper.assertTrue(pipe.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && drum.getFluidInTank(0).equals(water),
                "water must reach the drum before bottle interactions");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 4));
            var drumHit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.NORTH, drumPos, false);
            var pipeHit = new net.minecraft.world.phys.BlockHitResult(
                    pipePos.getCenter(), Direction.UP, pipePos, false);

            helper.assertTrue(
                    player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            pipeHit)
                                    .consumesAction(),
                    "Repeated creative glass bottle extractions failed");

            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE)
                            && player.getMainHandItem().getCount() == 4
                            && drum.getFluidInTank(0).amount() == 500
                            && pipe.getFluidInTank(0).isEmpty()
                            && countWaterBottles(player) == 1,
                    "Stacked creative glass bottles did not stay intact and deliver one deduplicated water bottle");

            // Survival glass bottles still consume per fill and deliver every water bottle.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 4));
            helper.assertTrue(player.gameMode.useItemOn(
                                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit)
                            .consumesAction()
                            && player.getMainHandItem().getCount() == 4 && countWaterBottles(player) == 0
                            && drum.getFluidInTank(0).amount() == 500,
                    "a survival bottle cannot drain the receiver through its pipe");
            helper.assertTrue(
                    player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE)
                            && player.getMainHandItem().getCount() == 2
                            && drum.getFluidInTank(0).isEmpty()
                            && countWaterBottles(player) == 2,
                    "Survival glass bottles did not consume per fill");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void clientPredictionConsumesFluidContainersAndPassesOthers(GameTestHelper helper) {
        var player = mockCreativePlayer(helper);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;

        for (var item : java.util.List.of(
                net.minecraft.world.item.Items.BUCKET,
                net.minecraft.world.item.Items.WATER_BUCKET,
                net.minecraft.world.item.Items.GLASS_BOTTLE)) {
            player.setItemInHand(hand, new ItemStack(item));
            helper.assertTrue(
                    gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                            && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                    == net.minecraft.world.InteractionResult.SUCCESS,
                    "Fluid container " + item + " must return SUCCESS on client prediction");
        }

        player.setItemInHand(hand, ItemStack.EMPTY);
        helper.assertTrue(
                !gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                        && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                == net.minecraft.world.InteractionResult.PASS,
                "Empty hand must return PASS on client prediction");

        player.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.DIRT));
        helper.assertTrue(
                !gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                        && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                == net.minecraft.world.InteractionResult.PASS,
                "Unrelated item must return PASS on client prediction");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void serverFluidContainerUseImmediatelySyncsInventoryMenuToRemote(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(drum != null, "The tank fixture did not create a TankBlockEntity");
        drum.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);

        var sent = new java.util.ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player = TestGameCompat.serverPlayer(
                level, "sync-test", net.minecraft.world.level.GameType.CREATIVE, sent::add);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            // Creative external bucket with no existing water bucket: keeps empty bucket untouched and
            // delivers one water bucket immediately synced to the remote client.
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.inventoryMenu.broadcastChanges();
            sent.clear();

            var hit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.UP, drumPos, false);
            var res = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(res.consumesAction(), "useItemOn did not consume the container click");

            boolean syncedWaterBucket = false;
            for (var pkt : sent) {
                if (pkt instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket slotPkt
                        && slotPkt.getItem().is(net.minecraft.world.item.Items.WATER_BUCKET)) {
                    syncedWaterBucket = true;
                    break;
                }
                if (pkt instanceof net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket contentPkt
                        && contentPkt.getItems().stream()
                                .anyMatch(s -> s.is(net.minecraft.world.item.Items.WATER_BUCKET))) {
                    syncedWaterBucket = true;
                    break;
                }
            }
            helper.assertTrue(
                    syncedWaterBucket
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 1
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Server useItemOn did not preserve creative empty bucket and immediately sync water bucket");

            // Clicking again when inventory already contains a water bucket must not duplicate it.
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Creative external bucket duplicated an already-carried water bucket");

            sent.clear();
            player.inventoryMenu.broadcastChanges();
            boolean extraSlotSync = sent.stream()
                    .anyMatch(p -> p instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket);
            helper.assertTrue(!extraSlotSync, "InventoryMenu still had unsynced slot diffs after immediate sync");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void partialPortableContainerTopsUpOnTapNozzleAndFullDrum(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var tapPos = drumPos.north();
        var nozzlePos = drumPos.east();

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block nozzleBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "nozzle_steel"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(
                nozzlePos, nozzleBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var gas = GTFluids.amount("Nitrogen", 4000);
        helper.assertTrue(drum != null && !gas.isEmpty(), "Tap/nozzle/drum fixture incomplete");

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        var gasCylinder = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_barometer_gas_cylinder"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            // 1. Failed tap interaction with non-drink measuring pot must consume the click and NOT place the pot block.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);
            var emptyTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    emptyTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && drum.getFluidInTank(0).isEmpty()
                            && level.getBlockState(tapPos.north()).isAir(),
                    "Failed non-drink measuring pot tap interaction unexpectedly mutated state or placed a block");

            // 2. Survival partial measuring pot clicking water tap tops up to 1000 mB.
            helper.assertTrue(
                    drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE) == 2000,
                    "Drum did not accept water");
            var survivalTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    survivalTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 1400,
                    "Survival partial measuring pot did not top up via tap");

            // Full measuring pot cannot empty into tap and fallback fill is refused cleanly without placing.
            var fullTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    fullTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 1400
                            && level.getBlockState(tapPos.north()).isAir(),
                    "Full measuring pot unexpectedly mutated tap or placed block");

            // 3. Creative partial measuring pot clicking tap tops up directly in hand (no creative cloning).
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 1000));
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var creativeTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    creativeTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 800
                            && countFilledContainerAmount(player, measuringPot, 1000) == 2,
                    "Creative partial measuring pot tap fallback did not swap hand container directly to 1000 mB");

            // 4. Survival partial gas cylinder on nozzle_steel (default rule=true).
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(drum.fill(gas, GTFluidHandler.FluidAction.EXECUTE) == 4000,
                    "Drum did not accept Nitrogen");
            var nozzleHit = new net.minecraft.world.phys.BlockHitResult(
                    nozzlePos.getCenter(), Direction.EAST, nozzlePos, false);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(gasCylinder), gas.fluid(), 1000));
            var survivalNozzleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, nozzleHit);
            helper.assertTrue(
                    survivalNozzleRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 5000
                            && drum.getFluidInTank(0).isEmpty(),
                    "Survival partial gas cylinder did not top up via nozzle: consumes="
                            + survivalNozzleRes.consumesAction()
                            + " res=" + survivalNozzleRes
                            + " hand=" + containedFluid(player.getMainHandItem()).amount()
                            + " drum=" + drum.getFluidInTank(0).amount());

            // 5. A full drum refuses the initial pour, so the partial cylinder should fill instead.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            int capacity = drum.getTankCapacity(0);
            for (var mode : java.util.List.of(
                    net.minecraft.world.level.GameType.SURVIVAL, net.minecraft.world.level.GameType.CREATIVE)) {
                drum.fill(GTFluids.amount("Nitrogen", capacity), GTFluidHandler.FluidAction.EXECUTE);
                helper.assertTrue(drum.getFluidInTank(0).amount() == capacity, "Drum did not fill with Nitrogen");
                player.setGameMode(mode);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, containerWithFluid(new ItemStack(gasCylinder), gas.fluid(), 1000));
                var result = player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
                helper.assertTrue(
                        result.consumesAction()
                                && containedFluid(player.getMainHandItem()).amount() == 8000
                                && drum.getFluidInTank(0).amount() == capacity - 7000
                                && countItem(player, gasCylinder) == 1,
                        mode + " did not top up exactly one gas cylinder from the full drum");
            }
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void partialPortableContainerFunnelFullTankAndNearlyFullTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var funnelPos = drumPos.north();
        var pipe = verticalPipe(helper, 4, 2);
        var pipePos = pipe.getBlockPos();
        var sink = FluidNetworkTests.drum(helper, pipePos.below());

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(
                funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(drum != null && sink != null, "Drum or pipe receiver missing");

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        var portableTankItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.NORTH, funnelPos, false);

            // 1. Funnel (input-only): Survival partial pot pours into drum; Creative keeps template & adds water.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var funnelSurvRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelSurvRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).isEmpty()
                            && drum.getFluidInTank(0).amount() == 400,
                    "Survival partial pot did not pour into funnel");

            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var funnelCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).isEmpty()
                            && drum.getFluidInTank(0).amount() == 800,
                    "Creative partial pot did not empty hand container into funnel");

            // 2. Full bidirectional drum (rule=false) & PortableTankHandler: partial container falls back to fill.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            int fullCap = drum.getTankCapacity(0);
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap), GTFluidHandler.FluidAction.EXECUTE);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);

            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var fullTankSurvRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    fullTankSurvRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == fullCap - 600,
                    "Survival partial pot did not fall back to top up from full drum");

            // Refill drum and test PortableTankHandler (drum_bronze item) partial fallback in Creative.
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap), GTFluidHandler.FluidAction.EXECUTE);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(portableTankItem), Fluids.WATER, 500));
            var portableTankCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    portableTankCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == fullCap
                            && drum.getFluidInTank(0).amount() == 500
                            && countFilledContainerAmount(player, portableTankItem, fullCap) == 1,
                    "Creative partial PortableTankHandler did not swap hand container to full via full drum");

            // 3. Nearly-full drum (200 mB space left): filled-first pours 200 mB before any fallback.
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap - 200), GTFluidHandler.FluidAction.EXECUTE);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 500));
            var nearlyFullRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    nearlyFullRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == fullCap
                            && containedFluid(player.getMainHandItem()).amount() == 300,
                    "Nearly-full bidirectional drum did not pour partial 200 mB first");

            // 4. A pipe accepts only what reaches its downstream drum; a full receiver cannot be tapped back.
            sink.fill(FluidAmount.of(Fluids.WATER, fullCap - 200), GTFluidHandler.FluidAction.EXECUTE);
            var pipeHit = new net.minecraft.world.phys.BlockHitResult(pipePos.getCenter(), Direction.UP, pipePos, false);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var pipeCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(
                    pipeCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 200
                            && pipe.getFluidInTank(0).isEmpty() && sink.getFluidInTank(0).amount() == fullCap
                            && countFilledContainerAmount(player, measuringPot, 200) == 1,
                    "the measuring pot must pay only the 200 mB delivered through the pipe");
            var blocked = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(blocked.consumesAction() && containedFluid(player.getMainHandItem()).amount() == 200
                            && sink.getFluidInTank(0).amount() == fullCap && pipe.progressValue(null) == 200,
                    "a blocked pour must neither consume the rest nor top the measuring pot up from the network");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void woodenBucketUnifiesCreativeSurvivalAndMoldExclusion(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var tapPos = drumPos.north();
        var moldPos = helper.absolutePos(new BlockPos(4, 2, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block moldBlock = BuiltInRegistries.BLOCK.stream()
                .filter(candidate -> candidate instanceof gregtech.content.block.machine.MoldBlock)
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var mold = (gregtech.content.blockentity.machine.MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(drum != null && mold != null, "Drum or mold fixture missing");
        drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE);

        var band = gregtech.content.tool.WoodenBucketCatalog.BANDS.get(0);
        var emptyWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce",
                gregtech.content.tool.WoodenBucketCatalog.itemId(band, gregtech.content.tool.WoodenBucketCatalog.empty())));
        var waterWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce",
                gregtech.content.tool.WoodenBucketCatalog.itemId(band, gregtech.content.tool.WoodenBucketCatalog.water())));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);

            // Creative empty wooden bucket on tap swaps directly to water wooden bucket (no cloning).
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().setItem(0, new ItemStack(emptyWoodItem));
            var creativeTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    creativeTapRes.consumesAction()
                            && player.getMainHandItem().is(waterWoodItem)
                            && countItem(player, emptyWoodItem) == 0
                            && drum.getFluidInTank(0).amount() == 1000,
                    "Creative wooden bucket tap extract did not swap directly to water wooden bucket");

            // Survival empty wooden bucket swaps to water wooden bucket.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(emptyWoodItem));
            var survivalTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    survivalTapRes.consumesAction()
                            && player.getMainHandItem().is(waterWoodItem)
                            && drum.getFluidInTank(0).isEmpty(),
                    "Survival wooden bucket did not swap to water bucket via tap");

            // Mold bottom face must ignore wooden bucket fluid transfer.
            var moldBottomHit = new net.minecraft.world.phys.BlockHitResult(
                    moldPos.getCenter(), Direction.DOWN, moldPos, false);
            var moldRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, moldBottomHit);
            helper.assertTrue(
                    !moldRes.consumesAction() && player.getMainHandItem().is(waterWoodItem),
                    "Wooden bucket unexpectedly poured into mold bottom face");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void migratedHandlersAndMachinesKeepCreativeStackedAndOneWayPour(GameTestHelper helper) {
        var level = helper.getLevel();
        var burningPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var boilerPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var potPos = helper.absolutePos(new BlockPos(3, 1, 2));
        var mixerPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var secondMixerPos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block burningBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "burning_box_liquid_tungsten"));
        Block boilerBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "large_boiler_bronze"));
        Block potBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        Block mixerBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        level.setBlockAndUpdate(burningPos, burningBlock.defaultBlockState());
        level.setBlockAndUpdate(boilerPos, boilerBlock.defaultBlockState());
        level.setBlockAndUpdate(potPos, potBlock.defaultBlockState());
        level.setBlockAndUpdate(mixerPos, mixerBlock.defaultBlockState());
        level.setBlockAndUpdate(secondMixerPos, mixerBlock.defaultBlockState());

        var burning = (gregtech.content.blockentity.machine.BurningBoxBlockEntity) level.getBlockEntity(burningPos);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var secondMixer = (BasicMachineBlockEntity) level.getBlockEntity(secondMixerPos);
        helper.assertTrue(burning != null && mixer != null && secondMixer != null, "Machine fixtures incomplete");

        var burningCap = fluidCapability(level, burningPos, Direction.UP);
        var potCap = fluidCapability(level, potPos, Direction.UP);
        helper.assertTrue(burningCap != null && potCap != null, "Missing burning box or pot capability");
        burningCap.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);
        potCap.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // 1. Migrated BurningBoxBlockEntity + PortableContainerBlockEntity: creative external bucket
            //    preserves empty stack and delivers one deduplicated water bucket.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET, 2));
            var burningHit = new net.minecraft.world.phys.BlockHitResult(
                    burningPos.getCenter(), Direction.UP, burningPos, false);
            var burningRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, burningHit);
            helper.assertTrue(
                    burningRes.consumesAction()
                            && burningCap.getFluidInTank(0).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Migrated BurningBox did not preserve creative bucket stack and deliver one water bucket");

            var potHit = new net.minecraft.world.phys.BlockHitResult(potPos.getCenter(), Direction.UP, potPos, false);
            var potRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    potRes.consumesAction()
                            && potCap.getFluidInTank(0).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Migrated PortableContainer did not keep creative bucket stack and deduplicate water bucket");

            // Unformed LargeBoiler passes cleanly without eating held bucket.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var boilerHit = new net.minecraft.world.phys.BlockHitResult(
                    boilerPos.getCenter(), Direction.UP, boilerPos, false);
            var boilerRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, boilerHit);
            helper.assertTrue(
                    !boilerRes.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET),
                    "Unformed LargeBoiler unexpectedly consumed bucket");

            // 2. Creative external bucket pour preserves held water bucket; stacked survival pours exchange normally.
            var secondMixerHit = new net.minecraft.world.phys.BlockHitResult(
                    secondMixerPos.getCenter(), Direction.UP, secondMixerPos, false);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var creativePour = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, secondMixerHit);
            helper.assertTrue(
                    creativePour.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 0
                            && secondMixer.getTanksInput()[0].getAmount() == 1000,
                    "Creative mixer pour did not preserve external water bucket while filling 1000 mB");

            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot, 3), Fluids.WATER, 400));
            var mixerHit = new net.minecraft.world.phys.BlockHitResult(mixerPos.getCenter(), Direction.UP, mixerPos, false);
            var mixerRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    mixerRes.consumesAction()
                            && player.getMainHandItem().getCount() == 2
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && mixer.getTanksInput()[0].getAmount() == 400
                            && countEmptyContainers(player, measuringPot) == 1,
                    "BasicMachineBlock stacked survival pour did not consume only one item and keep remaining stack intact");

            var secondPour = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    secondPour.consumesAction()
                            && player.getMainHandItem().getCount() == 1
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && mixer.getTanksInput()[0].getAmount() == 800
                            && countEmptyContainers(player, measuringPot) == 2,
                    "Stacked survival pour into a partially filled mixer did not consume only one item");

            // Empty buckets open the GUI even when enough water is available to fill one.
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.closeContainer();
            var mixerGuiRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    mixerGuiRes.consumesAction()
                            && mixer.getTanksInput()[0].getAmount() == 800
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.containerMenu != player.inventoryMenu,
                    "Empty bucket on BasicMachineBlock drained input or failed to open GUI");
            player.closeContainer();
            var secondMixerGuiRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, secondMixerHit);
            helper.assertTrue(
                    secondMixerGuiRes.consumesAction()
                            && secondMixer.getTanksInput()[0].getAmount() == 1000
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.containerMenu != player.inventoryMenu,
                    "Empty bucket drained a full bucket of mixer input or failed to open GUI");
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeFluidTankRegistrationCatalogAndLegacyRemoval(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();

        // Legacy FluidDisplayItem (fluid_display and fluid_item_*) must be completely removed.
        helper.assertTrue(
                !BuiltInRegistries.ITEM.containsKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_display")),
                "Legacy gt6ce:fluid_display item must be removed");
        boolean anyLegacyFluidItem = BuiltInRegistries.ITEM.keySet().stream()
                .anyMatch(id -> "gt6ce".equals(id.getNamespace()) && id.getPath().startsWith("fluid_item_"));
        helper.assertTrue(!anyLegacyFluidItem, "Legacy gt6ce:fluid_item_* items must be removed");

        var tankItem = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));
        helper.assertTrue(
                tankItem instanceof gregtech.content.block.machine.CreativeFluidTankBlockItem,
                "gt6ce:creative_fluid_tank must be registered as CreativeFluidTankBlockItem");

        // Survival uncraftable: no crafting recipe may output gt6ce:creative_fluid_tank.
        boolean craftable = gregtech.bridge.recipe.RecipeLookupCompat.entries(level.getRecipeManager()).stream()
                .anyMatch(entry -> gregtech.bridge.recipe.RecipeLookupCompat.resultItem(entry.recipe(), lookup)
                        .is(tankItem));
        helper.assertTrue(!craftable, "gt6ce:creative_fluid_tank must have no crafting recipe");

        // Data round-trip, source normalization preserving fluid metadata, and container sampling.
        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);
        var flowingWaterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.FLOWING_WATER, 1000), lookup);
        var nitrogen = GTFluids.amount("Nitrogen", 1000);
        helper.assertTrue(!nitrogen.isEmpty(), "Nitrogen test fluid missing");
        var nitrogenTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(nitrogen, lookup);
        helper.assertTrue(
                waterTank.is(tankItem)
                        && lavaTank.is(tankItem)
                        && flowingWaterTank.is(tankItem)
                        && nitrogenTank.is(tankItem)
                        && gregtech.engine.fluid.CreativeFluidTankData.read(waterTank, lookup).fluid() == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.read(lavaTank, lookup).fluid() == Fluids.LAVA
                        && gregtech.engine.fluid.CreativeFluidTankData.read(flowingWaterTank, lookup).fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.read(nitrogenTank, lookup).fluid()
                                == nitrogen.fluid(),
                "CreativeFluidTankData failed to encode or normalize water/lava/flowing/GT6 fluids");

        var taggedFlowingNbt = new net.minecraft.nbt.CompoundTag();
        taggedFlowingNbt.putString("FluidName", "minecraft:flowing_water");
        taggedFlowingNbt.putInt("Amount", 500);
        var customFluidData = new net.minecraft.nbt.CompoundTag();
        customFluidData.putString("gt_custom", "keep");
        taggedFlowingNbt.put("Tag", customFluidData);
        var taggedFlowing = gregtech.bridge.stack.NbtCompat.readFluid(taggedFlowingNbt, lookup);
        var normalizedTagged = gregtech.engine.fluid.CreativeFluidTankData.normalize(taggedFlowing);
        var plainWater = FluidAmount.of(Fluids.WATER, 1000);
        helper.assertTrue(
                normalizedTagged.fluid() == Fluids.WATER
                        && normalizedTagged.amount() == 1000
                        && !normalizedTagged.sameFluid(plainWater),
                "CreativeFluidTankData.normalize dropped custom fluid NBT/components on flowing->source conversion");

        var filledDrum = containerWithFluid(
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"))),
                nitrogen);
        helper.assertTrue(
                gregtech.engine.fluid.CreativeFluidTankData.sampleFromItem(filledDrum).fluid() == nitrogen.fluid()
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .sampleFromItem(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET))
                                        .fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.sampleFromItem(nitrogenTank).fluid()
                                == nitrogen.fluid()
                        && containedFluid(filledDrum).amount() == 1000,
                "CreativeFluidTankData.sampleFromItem failed to read fluid non-consumingly from drum/bucket/creative tank");

        // No dedicated creative fluids tab; fluid_containers lists empty, water, and lava creative tanks adjacently.
        helper.assertTrue(
                !gregtech.content.creative.CreativeTabCatalog.FAMILIES.contains("fluids"),
                "Dedicated creative fluids tab must be removed");
        var containerTabStacks = java.util.List.copyOf(
                gregtech.bootstrap.registration.OriginCreativeContents.contents("fluid_containers"));
        int emptyIdx = -1;
        int creativeTankCount = 0;
        for (int i = 0; i < containerTabStacks.size(); i++) {
            var s = containerTabStacks.get(i);
            if (!s.is(tankItem)) continue;
            creativeTankCount++;
            if (!gregtech.engine.fluid.CreativeFluidTankData.hasFluid(s)) emptyIdx = i;
        }
        helper.assertTrue(
                creativeTankCount == 3
                        && emptyIdx >= 0
                        && emptyIdx + 2 < containerTabStacks.size()
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .read(containerTabStacks.get(emptyIdx + 1), lookup)
                                        .fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .read(containerTabStacks.get(emptyIdx + 2), lookup)
                                        .fluid()
                                == Fluids.LAVA
                        && gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(
                                containerTabStacks.get(emptyIdx + 1))
                        && gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(
                                containerTabStacks.get(emptyIdx + 2))
                        && !gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(nitrogenTank),
                "fluid_containers tab must include empty, water, and lava creative tanks adjacently and no others");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeFluidTankHandheldFillsAttachmentsAndCrucible(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var drumPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var tapPos = drumPos.north();
        var funnelPos = drumPos.east();
        var gasDrumPos = helper.absolutePos(new BlockPos(3, 1, 2));
        var nozzlePos = gasDrumPos.north();
        var cruciblePos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        Block capNozzleBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "cap_nozzle"));
        Block crucibleBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.SmeltingCrucibleBlock)
                .findFirst()
                .orElseThrow();

        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(gasDrumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(nozzlePos, capNozzleBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var gasDrum = (TankBlockEntity) level.getBlockEntity(gasDrumPos);
        var crucible = (gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        helper.assertTrue(drum != null && gasDrum != null && crucible != null, "Attachment/crucible fixture missing");

        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var nitrogen = GTFluids.amount("Nitrogen", 1000);
        helper.assertTrue(!nitrogen.isEmpty(), "Nitrogen fluid missing");
        var nitrogenTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(nitrogen, lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // Tap must never accept creative tank fills; fluid_funnel fills full tank and preserves handheld tank.
            player.getInventory().setItem(0, waterTank.copy());
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(drum.getFluidInTank(0).isEmpty(), "Creative fluid tank unexpectedly filled tap");

            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.EAST, funnelPos, false);
            var funnelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0)
                            && player.getMainHandItem().is(waterTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.WATER,
                    "Creative fluid tank failed to fill drum through fluid_funnel");

            // cap_nozzle rejects liquid water and fills full tank with gas Nitrogen.
            var capNozzleHit = new net.minecraft.world.phys.BlockHitResult(
                    nozzlePos.getCenter(), Direction.NORTH, nozzlePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, capNozzleHit);
            helper.assertTrue(gasDrum.getFluidInTank(0).isEmpty(), "cap_nozzle accepted liquid water");

            player.getInventory().setItem(0, nitrogenTank.copy());
            var capGasRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, capNozzleHit);
            helper.assertTrue(
                    capGasRes.consumesAction()
                            && gasDrum.getFluidInTank(0).amount() == gasDrum.getTankCapacity(0)
                            && gasDrum.getFluidInTank(0).fluid() == nitrogen.fluid()
                            && player.getMainHandItem().is(nitrogenTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == nitrogen.fluid(),
                    "Creative fluid tank failed to fill gas through cap_nozzle");

            // Creative external water bucket on crucible preserves water bucket without consuming it,
            // and pre-filled creative lava tank fills crucible without consuming itself.
            var crucibleHit = new net.minecraft.world.phys.BlockHitResult(
                    cruciblePos.getCenter(), Direction.UP, cruciblePos, false);
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var bucketCrucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    bucketCrucibleRes.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET),
                    "Creative water bucket on crucible unexpectedly consumed the held bucket");

            player.getInventory().setItem(0, lavaTank.copy());
            var lavaCrucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    lavaCrucibleRes.consumesAction()
                            && player.getMainHandItem().is(lavaTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.LAVA
                            && crucible.getContentView().stream()
                                    .anyMatch(s -> (s.material == gregtech.content.material.Materials.Lava
                                                    || s.material == gregtech.content.material.Materials.Obsidian)
                                            && s.amount > 0),
                    "Creative lava tank failed to pour into crucible cleanly");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 60)
    public static void creativeFluidTankSurvivalFilterRoutingAndAntiDupe(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var drumPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var funnelPos = drumPos.north();
        var tapDrumPos = helper.absolutePos(new BlockPos(1, 1, 4));
        var tapPos = tapDrumPos.north();
        var barePipe = verticalPipe(helper, 2, 2);
        var fluidFilteredPipe = verticalPipe(helper, 3, 2);
        var creativeFilteredPipe = verticalPipe(helper, 3, 4);
        var barePipePos = barePipe.getBlockPos();
        var fluidFilteredPipePos = fluidFilteredPipe.getBlockPos();
        var creativeFilteredPipePos = creativeFilteredPipe.getBlockPos();
        var bareSink = FluidNetworkTests.drum(helper, barePipePos.below());
        var survivalSink = FluidNetworkTests.drum(helper, fluidFilteredPipePos.below());
        var creativeSink = FluidNetworkTests.drum(helper, creativeFilteredPipePos.below());
        var itemPipePos = helper.absolutePos(new BlockPos(4, 1, 4));
        var mixerPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var cruciblePos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block itemPipeBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_pipe_medium_brass"));
        Block mixerBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        Block crucibleBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.SmeltingCrucibleBlock)
                .findFirst()
                .orElseThrow();

        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(tapDrumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(itemPipePos, itemPipeBlock.defaultBlockState());
        level.setBlockAndUpdate(mixerPos, mixerBlock.defaultBlockState());
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var tapDrum = (TankBlockEntity) level.getBlockEntity(tapDrumPos);
        var itemPipe = (gregtech.content.transport.pipe.item.ItemPipeBlockEntity) level.getBlockEntity(itemPipePos);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var crucible = (gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        helper.assertTrue(
                drum != null && tapDrum != null && bareSink != null && survivalSink != null
                        && creativeSink != null && itemPipe != null && mixer != null && crucible != null,
                "Creative fluid tank fixture incomplete");

        var fluidFilterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_filter"));
        var itemFilterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_filter"));
        var retrieverItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_retriever_cover"));
        helper.assertTrue(
                fluidFilteredPipe.attachCover(Direction.UP, new ItemStack(fluidFilterItem))
                        && creativeFilteredPipe.attachCover(Direction.UP, new ItemStack(fluidFilterItem))
                        && itemPipe.attachCover(Direction.UP, new ItemStack(itemFilterItem))
                        && itemPipe.attachCover(Direction.DOWN, new ItemStack(retrieverItem)),
                "Failed to attach test filter covers");

        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);
        var creosote = GTFluids.amount("Oil_Creosote", 1000);
        var creosoteTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(creosote, lookup);

        // Anti-dupe: finite crafting fluid ingredients must reject creative fluid tanks.
        helper.assertTrue(
                !new gregtech.content.recipe.FiniteBottleFillingRecipe.ContainerIngredient("Water").test(waterTank)
                        && !new gregtech.content.recipe.QuarterFluidCraftingIngredient("Water").test(waterTank)
                        && !gregtech.content.recipe.CreosoteAxleRecipe.creosote().test(creosoteTank),
                "Finite crafting fluid ingredients unexpectedly accepted gt6ce:creative_fluid_tank");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(true);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

            // 1. Handheld pre-filled creative tank fills funnel, pipe, mixer, crucible without consuming itself,
            //    even when TANKS_REQUIRE_FLUID_TOOLS is enabled; tap stays drain-only.
            player.getInventory().setItem(0, waterTank.copy());
            for (BlockPos target : java.util.List.of(tapPos, funnelPos, barePipePos, mixerPos)) {
                var hit = new net.minecraft.world.phys.BlockHitResult(target.getCenter(), Direction.UP, target, false);
                player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            }
            helper.assertTrue(
                    tapDrum.getFluidInTank(0).isEmpty()
                            && drum.getFluidInTank(0).fluid() == Fluids.WATER
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0)
                            && bareSink.getFluidInTank(0).equals(FluidAmount.of(Fluids.WATER, barePipe.spec().bandwidthPerTank()))
                            && barePipe.getFluidInTank(0).isEmpty()
                            && mixer.getTanksInput()[0].getFluid().fluid() == Fluids.WATER
                            && player.getMainHandItem().is(waterTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.WATER,
                    "Pre-filled creative tank failed to fill targets without consuming itself");

            // Drum direct click also works with TANKS_REQUIRE_FLUID_TOOLS=true.
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    drum.getFluidInTank(0).fluid() == Fluids.WATER
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0),
                    "Pre-filled creative tank failed to fill drum directly with TANKS_REQUIRE_FLUID_TOOLS=true");

            player.getInventory().setItem(0, lavaTank.copy());
            var crucibleHit = new net.minecraft.world.phys.BlockHitResult(
                    cruciblePos.getCenter(), Direction.UP, cruciblePos, false);
            var crucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    crucibleRes.consumesAction()
                            && crucible.getContentView().stream()
                                    .anyMatch(s -> (s.material == gregtech.content.material.Materials.Lava
                                                    || s.material == gregtech.content.material.Materials.Obsidian)
                                            && s.amount > 0)
                            && player.getMainHandItem().is(lavaTank.getItem()),
                    "Pre-filled creative lava tank failed to fill crucible cleanly");

            // 2. Sampling a creative tank on a filter must not also deliver fluid to a connected receiver.
            player.getInventory().setItem(0, waterTank.copy());
            var sampled = gregtech.content.cover.UtilityCoverInteraction.sample(waterTank);
            helper.assertTrue(
                    sampled.fluid() == Fluids.WATER && sampled.amount() == 1000,
                    "UtilityCoverInteraction.sample did not normalize pre-filled creative tank to 1000 mB");
            var coverHit = new net.minecraft.world.phys.BlockHitResult(
                    fluidFilteredPipePos.getCenter(), Direction.UP, fluidFilteredPipePos, false);
            var coverRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, coverHit);
            var storedFilter = gregtech.content.cover.CoverUtilityBehaviors.fluidFilter(
                    fluidFilteredPipe.getCover(Direction.UP), lookup);
            helper.assertTrue(
                    coverRes.consumesAction()
                            && storedFilter.fluid() == Fluids.WATER
                            && storedFilter.amount() == 1000
                            && survivalSink.getFluidInTank(0).isEmpty(),
                    "Survival click on fluid_filter cover failed to sample or leaked into the drum");

            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var creativeCoverHit = new net.minecraft.world.phys.BlockHitResult(
                    creativeFilteredPipePos.getCenter(), Direction.UP, creativeFilteredPipePos, false);
            var creativeCoverRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeCoverHit);
            var creativeStoredFilter = gregtech.content.cover.CoverUtilityBehaviors.fluidFilter(
                    creativeFilteredPipe.getCover(Direction.UP), lookup);
            helper.assertTrue(
                    creativeCoverRes.consumesAction()
                            && creativeStoredFilter.fluid() == Fluids.WATER
                            && creativeStoredFilter.amount() == 1000
                            && creativeSink.getFluidInTank(0).isEmpty(),
                    "Creative click on fluid_filter cover failed to sample or leaked into the drum");

            // 3. Item filter & retriever covers must reject pre-filled creative tanks.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            for (Direction face : java.util.List.of(Direction.UP, Direction.DOWN)) {
                var itemFilterHit = new net.minecraft.world.phys.BlockHitResult(
                        itemPipePos.getCenter(), face, itemPipePos, false);
                var itemFilterRes = player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, itemFilterHit);
                helper.assertTrue(
                        !itemFilterRes.consumesAction()
                                && gregtech.content.cover.CoverUtilityBehaviors.itemFilter(
                                                itemPipe.getCover(face), lookup)
                                        .isEmpty(),
                        "Item filter/retriever accepted pre-filled creative tank on " + face);
            }
            helper.assertTrue(
                    !gregtech.content.cover.CoverUtilityBehaviors.setItemFilter(
                            new ItemStack(itemFilterItem), waterTank, lookup),
                    "CoverUtilityBehaviors.setItemFilter unexpectedly accepted pre-filled creative tank");
        } finally {
            player.closeContainer();
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 60)
    public static void creativeFluidTankPlacedBehaviorPermissionsAndAutoOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pipe = verticalPipe(helper, 2, 2);
        var sink = FluidNetworkTests.drum(helper, pipe.getBlockPos().below());
        var tankPos = pipe.getBlockPos().above();
        var floorPos = helper.absolutePos(new BlockPos(4, 1, 2));

        Block creativeTankBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));

        level.setBlockAndUpdate(tankPos, creativeTankBlock.defaultBlockState());
        level.setBlockAndUpdate(floorPos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());

        var tank = (gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity) level.getBlockEntity(tankPos);
        helper.assertTrue(tank != null && sink != null, "Placed creative tank fixture incomplete");

        // External fill is always rejected.
        helper.assertTrue(
                tank.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE) == 0
                        && tank.lockedFluid().isEmpty(),
                "Placed creative tank accepted external fill");

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setPos(tankPos.getX() + 0.5, tankPos.getY(), tankPos.getZ() + 0.5);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // Right-clicking an empty placed creative tank with a water bucket must NOT set its fluid; it opens GUI.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var tankHit = new net.minecraft.world.phys.BlockHitResult(tankPos.getCenter(), Direction.NORTH, tankPos, false);
            var openRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    openRes.consumesAction()
                            && tank.lockedFluid().isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu,
                    "Empty creative tank must open GUI rather than accept container right-click setting");

            // Survival player attempting to mutate fluid via C2S packet must be rejected (anti-dupe).
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            new gregtech.network.PacketSetCreativeTankFluid(
                            player.containerMenu.containerId, FluidAmount.of(Fluids.LAVA, 1000))
                    .apply(player);
            helper.assertTrue(
                    tank.lockedFluid().isEmpty(),
                    "Survival player was able to configure placed creative tank via packet");

            // Creative player configuring hazardous hot/acid/power-conducting fluids via packet succeeds without meltdown.
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var acidFluid = BuiltInRegistries.FLUID.stream()
                    .filter(gregtech.engine.fluid.FluidHazards::isAcid)
                    .findFirst()
                    .orElse(Fluids.EMPTY);
            var steam = GTFluids.amount("Steam", 1000);
            helper.assertTrue(acidFluid != Fluids.EMPTY && !steam.isEmpty(), "Acid/steam fluids missing");
            for (var hazardous : java.util.List.of(
                    FluidAmount.of(Fluids.LAVA, 1000), FluidAmount.of(acidFluid, 1000), steam)) {
                new gregtech.network.PacketSetCreativeTankFluid(player.containerMenu.containerId, hazardous)
                        .apply(player);
                gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity.serverTick(
                        level, tankPos, level.getBlockState(tankPos), tank);
                helper.assertTrue(
                        !tank.isRemoved()
                                && level.getBlockState(tankPos).is(creativeTankBlock)
                                && tank.lockedFluid().fluid() == hazardous.fluid(),
                        "Creative tank failed hazard immunity for " + hazardous.fluid());
            }

            // Lock to Water and verify infinite capability drain + auto-output into connected pipe.
            new gregtech.network.PacketSetCreativeTankFluid(
                            player.containerMenu.containerId, FluidAmount.of(Fluids.WATER, 1000))
                    .apply(player);
            player.closeContainer();

            GTFluidHandler cap = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, tankPos, Direction.NORTH);
            GTFluidHandler unsidedCap = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, tankPos, null);
            helper.assertTrue(cap != null && unsidedCap != null, "Creative tank missing GTFluidHandler block capability");
            var sidedInspection = gregtech.engine.fluid.FluidStorageInspection.read(tank, cap);
            var unsidedInspection = gregtech.engine.fluid.FluidStorageInspection.read(tank, unsidedCap);
            helper.assertTrue(
                    cap.getFluidAmountLong(0) == Long.MAX_VALUE
                            && cap.getTankCapacityLong(0) == Long.MAX_VALUE
                            && unsidedCap.getFluidAmountLong(0) == Long.MAX_VALUE
                            && unsidedCap.getTankCapacityLong(0) == Long.MAX_VALUE
                            && sidedInspection.amount() == Long.MAX_VALUE
                            && sidedInspection.capacity() == Long.MAX_VALUE
                            && unsidedInspection.equals(sidedInspection),
                    "Sided and unsided creative tank capabilities must both expose Long.MAX_VALUE amount and capacity");

            // Block entity save/load must preserve custom fluid NBT/components (including 1.20.1 null-lookup load).
            var customFluidTag = new net.minecraft.nbt.CompoundTag();
            customFluidTag.putString("FluidName", "minecraft:water");
            customFluidTag.putInt("Amount", 1000);
            var extraData = new net.minecraft.nbt.CompoundTag();
            extraData.putString("gt_trace", "reload_ok");
            customFluidTag.put("Tag", extraData);
            var customWater = gregtech.bridge.stack.NbtCompat.readFluid(customFluidTag, lookup);
            tank.setLockedFluid(customWater);
            var savedCustom = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(tank, lookup);
            tank.setLockedFluid(FluidAmount.EMPTY);
            gregtech.bridge.stack.NbtCompat.loadBlockEntity(tank, savedCustom, lookup);
            helper.assertTrue(
                    tank.lockedFluid().sameFluid(customWater)
                            && !tank.lockedFluid().sameFluid(FluidAmount.of(Fluids.WATER, 1000)),
                    "Creative tank lost custom fluid NBT/components across block entity save/load");
            tank.setLockedFluid(FluidAmount.of(Fluids.WATER, 1000));
            // Locked tank accepts and voids matching fluid, while still rejecting mismatched fluids.
            helper.assertTrue(
                    cap.isFluidValid(0, FluidAmount.of(Fluids.WATER, 1000))
                            && cap.fill(FluidAmount.of(Fluids.WATER, 2500), GTFluidHandler.FluidAction.EXECUTE) == 2500
                            && !cap.isFluidValid(0, FluidAmount.of(Fluids.LAVA, 1000))
                            && cap.fill(FluidAmount.of(Fluids.LAVA, 1000), GTFluidHandler.FluidAction.EXECUTE) == 0
                            && tank.lockedFluid().fluid() == Fluids.WATER,
                    "Locked creative tank failed matching-fluid voiding or mismatched-fluid rejection");
            var firstDrain = cap.drain(4000, GTFluidHandler.FluidAction.EXECUTE);
            var secondDrain = cap.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(
                    firstDrain.fluid() == Fluids.WATER
                            && firstDrain.amount() == 4000
                            && secondDrain.fluid() == Fluids.WATER
                            && secondDrain.amount() == Integer.MAX_VALUE
                            && tank.lockedFluid().fluid() == Fluids.WATER,
                    "Creative tank did not supply infinite fluid on repeated drains");

            tank.toggleAutoOutput();
            gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity.serverTick(
                    level, tankPos, level.getBlockState(tankPos), tank);
            helper.assertTrue(sink.getFluidInTank(0).isEmpty(), "auto-output only declares supply until tick end");

            // Container extraction rules on locked creative tank:
            // 1) Creative external bucket keeps empty bucket and deduplicates filled water bucket.
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Locked creative tank violated creative external bucket non-consumption/dedup rule");

            // 2) Creative GT6CE wooden bucket still exchanges like survival.
            var emptyWoodBucket = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "wooden_bucket_oak_empty"));
            var waterWoodBucket = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "wooden_bucket_oak_water"));
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(emptyWoodBucket));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(waterWoodBucket) && countItem(player, emptyWoodBucket) == 0,
                    "Locked creative tank failed survival-equivalent exchange for GT6CE wooden bucket in Creative");

            // 3) Survival external bucket consumes empty bucket and yields water bucket.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 0,
                    "Locked creative tank failed normal bucket exchange in Survival");

            // 4) Clicking non-fluid block with pre-filled creative tank places it with locked fluid preserved.
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var prefilled = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                    FluidAmount.of(Fluids.LAVA, 1000), lookup);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, prefilled.copy());
            var floorHit = new net.minecraft.world.phys.BlockHitResult(floorPos.getCenter(), Direction.UP, floorPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, floorHit);
            var placedPos = floorPos.above();
            var placedBe = level.getBlockEntity(placedPos);
            helper.assertTrue(
                    placedBe instanceof gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity placedTank
                            && placedTank.lockedFluid().fluid() == Fluids.LAVA,
                    "Placing pre-filled creative tank on stone failed to preserve its locked fluid");
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(sink.getFluidInTank(0).equals(FluidAmount.of(Fluids.WATER, pipe.spec().bandwidthPerTank()))
                            && pipe.getFluidInTank(0).isEmpty() && tank.getFluidAmountLong(0) == Long.MAX_VALUE,
                    "one auto-output tick must deliver one pipe allowance without consuming the creative supply");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeTankAndOrdinaryTankDirectPlacementBoundaries(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var creativePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var drumPos = helper.absolutePos(new BlockPos(4, 1, 2));
        Block creativeBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));
        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block pipeBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_large_steel"));
        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));

        level.setBlockAndUpdate(creativePos, creativeBlock.defaultBlockState());
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        var creativeTank = (gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity)
                level.getBlockEntity(creativePos);
        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(creativeTank != null && drum != null, "Placement fixture incomplete");
        drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE);

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(true);
        try {
            player.initInventoryMenu();
            player.setPos(creativePos.getX() + 0.5, creativePos.getY(), creativePos.getZ() + 2.5);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().selected = 0;

            // 1. Fluid pipe right-clicking empty creative tank places and auto-connects without opening GUI.
            player.getInventory().setItem(0, new ItemStack(pipeBlock.asItem()));
            var creativeEastHit = new net.minecraft.world.phys.BlockHitResult(
                    creativePos.getCenter(), Direction.EAST, creativePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeEastHit);
            var placedPipeState = level.getBlockState(creativePos.east());
            helper.assertTrue(
                    placedPipeState.is(pipeBlock)
                            && placedPipeState.getValue(
                                    gregtech.content.transport.pipe.fluid.FluidPipeBlock.propFor(Direction.WEST))
                            && !(player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu),
                    "Fluid pipe right-clicking empty creative tank must place and auto-connect without opening GUI");
            level.setBlockAndUpdate(creativePos.east(), Blocks.AIR.defaultBlockState());

            // 2. Empty bronze drum right-clicking locked creative tank places directly without filling or opening GUI.
            creativeTank.setLockedFluid(FluidAmount.of(Fluids.WATER, 1000));
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            var creativeUpHit = new net.minecraft.world.phys.BlockHitResult(
                    creativePos.getCenter(), Direction.UP, creativePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.getBlockState(creativePos.above()).is(drumBlock)
                            && !(player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu),
                    "Empty bronze drum right-clicking locked creative tank must place directly");
            level.setBlockAndUpdate(creativePos.above(), Blocks.AIR.defaultBlockState());

            // 3. Another creative tank (empty or pre-filled) places directly against a locked creative tank.
            player.getInventory().setItem(
                    0, gregtech.engine.fluid.CreativeFluidTankData.createStack(FluidAmount.of(Fluids.LAVA, 1000), lookup));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.getBlockState(creativePos.above()).is(creativeBlock)
                            && level.getBlockEntity(creativePos.above())
                                    instanceof gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity placedCreative
                            && placedCreative.lockedFluid().fluid() == Fluids.LAVA,
                    "Pre-filled creative tank right-clicking another creative tank must place directly");
            level.setBlockAndUpdate(creativePos.above(), Blocks.AIR.defaultBlockState());

            // 4. PortableFluidContainerItem (measuring pot) still fills from locked creative tank instead of placing.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().setItem(0, new ItemStack(measuringPot));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(creativePos.above())
                            && containedFluid(player.getMainHandItem()).fluid() == Fluids.WATER
                            && containedFluid(player.getMainHandItem()).amount() > 0,
                    "Measuring pot right-clicking locked creative tank must fill rather than place");

            // 5. Under default TANKS_REQUIRE_FLUID_TOOLS=true: empty bronze drum & empty creative tank place on drum;
            //    filled bronze drum & vanilla water bucket stay blocked from accidental placement/spilling.
            var drumUpHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(drumBlock),
                    "Empty bronze drum right-clicking ordinary drum must place directly with TANKS_REQUIRE_FLUID_TOOLS=true");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, new ItemStack(creativeBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(creativeBlock),
                    "Empty creative tank right-clicking ordinary drum must place directly with TANKS_REQUIRE_FLUID_TOOLS=true");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, containerWithFluid(new ItemStack(drumBlock.asItem()), Fluids.WATER, 1000));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(drumPos.above()) && drum.getFluidInTank(0).amount() == 2000,
                    "Filled bronze drum right-clicking ordinary drum with TANKS_REQUIRE_FLUID_TOOLS=true must not place");

            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(drumPos.above())
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && drum.getFluidInTank(0).amount() == 2000,
                    "Vanilla water bucket must stay blocked without spilling when TANKS_REQUIRE_FLUID_TOOLS=true");

            // 6. Under TANKS_REQUIRE_FLUID_TOOLS=false: empty bronze drum still places on filled drum, while vanilla
            //    empty bucket still drains directly.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(drumBlock) && drum.getFluidInTank(0).amount() == 2000,
                    "Empty bronze drum must still place directly on filled drum when TANKS_REQUIRE_FLUID_TOOLS=false");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && drum.getFluidInTank(0).amount() == 1000,
                    "Vanilla bucket must still drain drum directly when TANKS_REQUIRE_FLUID_TOOLS=false");
        } finally {
            player.closeContainer();
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    private static ItemStack containerWithFluid(
            ItemStack stack, net.minecraft.world.level.material.Fluid fluid, int amount) {
        return containerWithFluid(stack, FluidAmount.of(fluid, amount));
    }

    private static ItemStack containerWithFluid(ItemStack stack, FluidAmount fluid) {
        var handler = gregtech.bridge.stack.StackCompat.fluidHandlerOrThrow(stack.copyWithCount(1));
        int filled = handler.fill(fluid, GTFluidHandler.FluidAction.EXECUTE);
        if (filled != fluid.amountInt()) {
            throw new IllegalStateException("Container " + stack + " only accepted " + filled + " of " + fluid.amount());
        }
        return handler.getContainer().copyWithCount(stack.getCount());
    }

    private static FluidAmount containedFluid(ItemStack stack) {
        return gregtech.bridge.stack.StackCompat.fluidContained(stack);
    }

    private static int countFilledContainerAmount(
            net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item, int amount) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item) && containedFluid(stack).amount() == amount) count += stack.getCount();
        }
        return count;
    }

    private static int countEmptyContainers(
            net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item) && containedFluid(stack).isEmpty()) count += stack.getCount();
        }
        return count;
    }

    private static int countItem(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static int countWaterBottles(net.minecraft.world.entity.player.Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!gregtech.engine.fluid.PotionBottleHandler.contents(stack).isEmpty()) count += stack.getCount();
        }
        return count;
    }

    private static net.minecraft.world.entity.player.Player mockCreativePlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper, net.minecraft.world.level.GameType.CREATIVE);
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void woodenVesselsEnforceExplicitSimpleAndMagicFluidFlags(GameTestHelper helper) {
        var level = helper.getLevel();
        var barrelPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var potPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var barrelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel_treated"));
        var potBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "bathing_pot_wood"));
        level.setBlockAndUpdate(barrelPos, barrelBlock.defaultBlockState());
        level.setBlockAndUpdate(potPos, potBlock.defaultBlockState());
        var barrel = (TankBlockEntity) level.getBlockEntity(barrelPos);
        var pot = (gregtech.content.blockentity.tool.ProcessingToolBlockEntity) level.getBlockEntity(potPos);
        var potFluid = fluidCapability(level, potPos, Direction.UP);
        helper.assertTrue(barrel != null && pot != null && potFluid != null, "Wooden vessel fixtures failed to initialize");

        var mercury = GTFluids.amount("Mercury", 144);
        var water = FluidAmount.of(Fluids.WATER, 250);
        var cfoam = GTFluids.amount("CFoam", 250);
        var nitroFuel = GTFluids.amount("NitroFuel", 250);
        var neutralMatter = GTFluids.amount("MatterNeutral", 250);
        var rainbowSap = GTFluids.amount("Sap_Rainbow", 250);
        helper.assertTrue(
                !mercury.isEmpty() && !cfoam.isEmpty() && !nitroFuel.isEmpty()
                        && !neutralMatter.isEmpty() && !rainbowSap.isEmpty(),
                "Test fluids must be registered");

        // Wooden barrel enforces SIMPLE and MAGIC: accepts Water/Mercury, rejects non-SIMPLE and MAGIC fluids.
        helper.assertTrue(barrel.isFluidValid(0, water), "Wooden barrel must accept water");
        helper.assertTrue(barrel.isFluidValid(0, mercury), "Wooden barrel must accept simple mercury");
        helper.assertFalse(barrel.isFluidValid(0, cfoam), "Wooden barrel must reject non-SIMPLE CFoam");
        helper.assertFalse(barrel.isFluidValid(0, nitroFuel), "Wooden barrel must reject non-SIMPLE NitroFuel");
        helper.assertFalse(barrel.isFluidValid(0, neutralMatter), "Wooden barrel must reject non-SIMPLE MatterNeutral");
        helper.assertFalse(barrel.isFluidValid(0, rainbowSap), "Ordinary wooden barrel must reject MAGIC Rainbow Sap");
        helper.assertTrue(
                barrel.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && barrel.fill(cfoam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && barrel.fill(mercury, GTFluidHandler.FluidAction.EXECUTE) == 144,
                "Wooden barrel fill must enforce simpleOnly and MAGIC");

        // Magic-proof wooden barrel accepts SIMPLE+MAGIC Rainbow Sap while still rejecting non-SIMPLE CFoam.
        var magicBarrelPos = helper.absolutePos(new BlockPos(2, 1, 1));
        var magicBarrelBlock =
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel_ironwood"));
        level.setBlockAndUpdate(magicBarrelPos, magicBarrelBlock.defaultBlockState());
        var magicBarrel = (TankBlockEntity) level.getBlockEntity(magicBarrelPos);
        helper.assertTrue(magicBarrel != null, "Ironwood barrel fixture failed");
        helper.assertTrue(
                magicBarrel.isFluidValid(0, rainbowSap)
                        && magicBarrel.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Ironwood barrel must accept SIMPLE+MAGIC Rainbow Sap");
        helper.assertFalse(magicBarrel.isFluidValid(0, cfoam), "Ironwood barrel must still reject non-SIMPLE CFoam");

        // Handheld PortableTankHandler enforces the same tank restrictions as its placed form.
        var cheapWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel"));
        var bronzeDrumItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        var adamantiumDrumItem =
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_adamantium"));
        var steam = GTFluids.amount("Steam", 250);
        helper.assertTrue(!steam.isEmpty(), "Steam must be registered");
        var cheapWoodHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(cheapWoodItem));
        var bronzeDrumHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(bronzeDrumItem));
        var adamantiumHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(adamantiumDrumItem));
        helper.assertTrue(
                cheapWoodHandler.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(cfoam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Handheld wooden barrel must reject MAGIC and non-SIMPLE fluids");
        helper.assertTrue(
                bronzeDrumHandler.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && adamantiumHandler.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "Handheld barrels/drums must reject POWER_CONDUCTING fluids such as Steam");
        helper.assertTrue(
                adamantiumHandler.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Handheld adamantium drum must accept MAGIC Rainbow Sap");

        // Placed barrels/drums also reject POWER_CONDUCTING Steam.
        var bronzePos = helper.absolutePos(new BlockPos(3, 1, 3));
        var bronzeBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(bronzePos, bronzeBlock.defaultBlockState());
        var bronzeDrum = (TankBlockEntity) level.getBlockEntity(bronzePos);
        helper.assertTrue(
                bronzeDrum != null
                        && !bronzeDrum.isFluidValid(0, steam)
                        && bronzeDrum.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "Placed drum must reject POWER_CONDUCTING Steam");

        // Right-clicking an ordinary wooden barrel (or its funnel) with Rainbow Sap display or filled adamantium drum must not fill it.
        var cheapBarrelPos = helper.absolutePos(new BlockPos(1, 1, 3));
        var cheapBarrelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel"));
        level.setBlockAndUpdate(cheapBarrelPos, cheapBarrelBlock.defaultBlockState());
        var cheapBarrel = (TankBlockEntity) level.getBlockEntity(cheapBarrelPos);
        helper.assertTrue(cheapBarrel != null, "Cheap wooden barrel fixture failed");
        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().selected = 0;

            var rainbowTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(rainbowSap, level.registryAccess());
            player.getInventory().setItem(0, rainbowTank);
            var cheapHit = new net.minecraft.world.phys.BlockHitResult(
                    cheapBarrelPos.getCenter(), Direction.UP, cheapBarrelPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, cheapHit);
            helper.assertTrue(
                    cheapBarrel.getFluidInTank(0).isEmpty(),
                    "Pre-filled creative tank must not fill ordinary wooden barrel with MAGIC Rainbow Sap");

            var filledAdamantium = containerWithFluid(new ItemStack(adamantiumDrumItem), rainbowSap.fluid(), 1000);
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            player.getInventory().setItem(0, filledAdamantium.copy());
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, cheapHit);
            helper.assertTrue(
                    cheapBarrel.getFluidInTank(0).isEmpty(),
                    "Filled adamantium drum must not pour MAGIC Rainbow Sap into ordinary wooden barrel");

            // Right-clicking wooden bathing pot with fluid containers (rejected fluid or empty) must never stuff the container into input slots.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            var potHit = new net.minecraft.world.phys.BlockHitResult(
                    potPos.getCenter(), Direction.UP, potPos, false);
            player.getInventory().setItem(0, filledAdamantium.copy());
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).isEmpty()
                            && player.getMainHandItem().is(adamantiumDrumItem)
                            && containedFluid(player.getMainHandItem()).amount() == 1000,
                    "Wooden bathing pot must not absorb filled adamantium drum when fluid is rejected");

            player.getInventory().setItem(0, new ItemStack(adamantiumDrumItem));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).isEmpty()
                            && player.getMainHandItem().is(adamantiumDrumItem),
                    "Wooden bathing pot must not absorb empty drum into item slots");

            player.getInventory().setItem(0, rainbowTank.copy());
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).isEmpty(),
                    "Wooden bathing pot must not absorb creative fluid tank into item slots");

            // Manual item insertion aligns with automation (isRecipeInput): non-recipe items are rejected, recipe inputs are accepted.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BEDROCK));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BEDROCK),
                    "Wooden bathing pot must reject non-recipe items on manual right-click");

            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.SUGAR_CANE));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).is(net.minecraft.world.item.Items.SUGAR_CANE)
                            && player.getMainHandItem().isEmpty(),
                    "Wooden bathing pot must still accept valid Bath recipe inputs on manual right-click");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }

        // Wooden bathing pot accepts simple non-magic liquids (Water/Mercury) and rejects non-SIMPLE or MAGIC fluids.
        helper.assertTrue(potFluid.fill(cfoam, GTFluidHandler.FluidAction.SIMULATE) == 0, "Wooden pot must reject CFoam");
        helper.assertTrue(potFluid.fill(nitroFuel, GTFluidHandler.FluidAction.SIMULATE) == 0, "Wooden pot must reject NitroFuel");
        helper.assertTrue(potFluid.fill(rainbowSap, GTFluidHandler.FluidAction.SIMULATE) == 0, "Wooden pot must reject MAGIC Rainbow Sap");
        helper.assertTrue(potFluid.fill(mercury, GTFluidHandler.FluidAction.EXECUTE) == 144, "Wooden pot must accept simple Mercury");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void refusedFluidInteractionsDoNotPlacePortableTanks(GameTestHelper helper) {
        var level = helper.getLevel();
        var barrelPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var funnelPos = barrelPos.west();
        var tapPos = barrelPos.east();
        var barrelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel"));
        var funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        var tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        var adamantiumDrumItem =
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_adamantium"));
        var rainbowSap = GTFluids.amount("Sap_Rainbow", 1000);
        helper.assertTrue(!rainbowSap.isEmpty(), "Rainbow Sap must be registered");

        level.setBlockAndUpdate(barrelPos, barrelBlock.defaultBlockState());
        level.setBlockAndUpdate(
                funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(
                tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));
        var barrel = (TankBlockEntity) level.getBlockEntity(barrelPos);
        helper.assertTrue(barrel != null, "Barrel fixture failed to initialize");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;

            var filledDrum = containerWithFluid(new ItemStack(adamantiumDrumItem), rainbowSap.fluid(), 1000);

            // 1. Refused pour into funnel must consume the click and never place the handheld drum.
            player.getInventory().setItem(0, filledDrum.copy());
            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.UP, funnelPos, false);
            var funnelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelRes.consumesAction()
                            && barrel.getFluidInTank(0).isEmpty()
                            && level.isEmptyBlock(funnelPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem)
                            && containedFluid(player.getMainHandItem()).amount() == 1000,
                    "Refused fluid funnel click must consume without placing the portable tank");

            // 2. Refused click on tap with filled drum must also consume and never place the handheld drum.
            var tapHit = new net.minecraft.world.phys.BlockHitResult(
                    tapPos.getCenter(), Direction.UP, tapPos, false);
            var tapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    tapRes.consumesAction()
                            && level.isEmptyBlock(tapPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem),
                    "Refused tap click must consume without placing the portable tank");

            // 3. Refused direct click on TankBlock (when TANKS_REQUIRE_FLUID_TOOLS=false) must not place the drum.
            var barrelHit = new net.minecraft.world.phys.BlockHitResult(
                    barrelPos.getCenter(), Direction.UP, barrelPos, false);
            var barrelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, barrelHit);
            helper.assertTrue(
                    barrelRes.consumesAction()
                            && barrel.getFluidInTank(0).isEmpty()
                            && level.isEmptyBlock(barrelPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem),
                    "Refused direct tank click must consume without placing the portable tank");

            // 4. Non-fluid-container block item (e.g. a fluid funnel) still attaches to TankBlock without sneaking.
            player.getInventory().setItem(0, new ItemStack(funnelBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, barrelHit);
            helper.assertTrue(
                    level.getBlockState(barrelPos.above()).is(funnelBlock),
                    "Attaching a fluid funnel to a tank without sneaking must still work");

            // 5. Sneaking with a portable tank still places it normally against a tap.
            player.setShiftKeyDown(true);
            player.getInventory().setItem(0, new ItemStack(adamantiumDrumItem));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    level.getBlockState(tapPos.above()).getBlock() instanceof gregtech.content.block.machine.TankBlock,
                    "Sneaking with a portable tank against a tap must still place the tank");
        } finally {
            player.setShiftKeyDown(false);
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void addonSimpleFluidQueryMatchesBuiltInFlags(GameTestHelper helper) {
        var mercury = GTFluids.stillFluid("Mercury");
        var cfoam = GTFluids.stillFluid("CFoam");
        helper.assertTrue(mercury != null && mercury != Fluids.EMPTY && cfoam != null && cfoam != Fluids.EMPTY,
                "Mercury and CFoam fluids must be registered");
        helper.assertFalse(
                gregtech.api.addon.platform.AddonFluids.simple((net.minecraft.world.level.material.Fluid) null)
                        || gregtech.api.addon.platform.AddonFluids.simple(Fluids.EMPTY)
                        || gregtech.api.addon.platform.AddonFluids.simple((gregtech.api.addon.platform.AddonFluidStack) null)
                        || gregtech.api.addon.platform.AddonFluids.simple(gregtech.api.addon.platform.AddonFluidStack.EMPTY),
                "Null and empty fluids must not be simple");
        helper.assertTrue(
                gregtech.api.addon.platform.AddonFluids.simple(Fluids.WATER)
                        && gregtech.api.addon.platform.AddonFluids.simple(Fluids.LAVA)
                        && gregtech.api.addon.platform.AddonFluids.simple(mercury)
                        && gregtech.api.addon.platform.AddonFluids.simple(
                                gregtech.api.addon.platform.AddonFluidStack.of(mercury, 1000)),
                "Vanilla water/lava and GT SIMPLE fluids must report simple=true");
        helper.assertFalse(
                gregtech.api.addon.platform.AddonFluids.simple(cfoam)
                        || gregtech.api.addon.platform.AddonFluids.simple(
                                gregtech.api.addon.platform.AddonFluidStack.of(cfoam, 1000)),
                "Built-in non-SIMPLE fluid must report simple=false");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void processingToolAllowsRecipeFluidContainersViaAutomationAndKeepsSingleSlot(GameTestHelper helper) {
        var level = helper.getLevel();
        var potPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var potBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "bathing_pot_wood"));
        level.setBlockAndUpdate(potPos, potBlock.defaultBlockState());
        var pot = (gregtech.content.blockentity.tool.ProcessingToolBlockEntity) level.getBlockEntity(potPos);
        helper.assertTrue(pot != null, "Wooden bathing pot fixture failed");
        var itemHandler = itemCapability(level, potPos, Direction.UP);
        helper.assertTrue(itemHandler != null, "Bathing pot must expose item capability");

        var bucketRecipe = new gregtech.engine.recipe.Recipe(
                new ItemStack[] {new ItemStack(net.minecraft.world.item.Items.BUCKET)},
                new ItemStack[] {new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET)},
                null,
                new gregtech.engine.fluid.FluidAmount[] {gregtech.engine.fluid.FluidAmount.of(Fluids.WATER, 1000)},
                null,
                20,
                16,
                0);
        var player = GameTestPlayers.menuPlayer(helper);
        try {
            helper.assertTrue(pot.recipes().addRecipe(bucketRecipe) == bucketRecipe, "Fixture bucket recipe rejected");
            // Automation (hopper) accepts recipe-declared items even if they carry a fluid capability.
            helper.assertTrue(
                    itemHandler.isItemValid(0, new ItemStack(net.minecraft.world.item.Items.BUCKET)),
                    "Automation must accept recipe-declared bucket input");
            var leftover = itemHandler.insertItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET), false);
            helper.assertTrue(
                    leftover.isEmpty() && pot.inventory().getStackInSlot(0).is(net.minecraft.world.item.Items.BUCKET),
                    "Hopper insertion must place recipe-declared bucket into input slot");

            // Manual right-click with a fluid container still stops after fluid interaction without stuffing slot 1.
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            var sideHit = new net.minecraft.world.phys.BlockHitResult(
                    potPos.getCenter(), Direction.NORTH, potPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, sideHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(1).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET),
                    "Manual right-click with fluid container must not stuff it into item slots");

            // Manual insertion keeps one input slot per ingredient even when that slot holds a full 64 stack.
            pot.inventory().setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.SUGAR_CANE, 64));
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.SUGAR_CANE, 1));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, sideHit);
            helper.assertTrue(
                    pot.inventory().getStackInSlot(0).getCount() == 64
                            && pot.inventory().getStackInSlot(1).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.SUGAR_CANE)
                            && player.getMainHandItem().getCount() == 1,
                    "Manual input must keep one slot per ingredient instead of spilling into slot 2");
        } finally {
            pot.recipes().removeAll(java.util.List.of(bucketRecipe));
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void sealedPortableBarrelMatchesPlacedIsFluidValidContract(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var barrelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel_treated"));
        level.setBlockAndUpdate(pos, barrelBlock.defaultBlockState());
        var barrel = (TankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(barrel != null, "Treated barrel fixture failed");

        var water = FluidAmount.of(Fluids.WATER, 1000);
        var cfoam = GTFluids.amount("CFoam", 250);
        helper.assertTrue(!cfoam.isEmpty(), "CFoam must be registered");
        helper.assertTrue(barrel.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000, "Barrel must accept water");
        barrel.toggleSoftHammerState();
        helper.assertTrue(barrel.getSoftHammerState(), "Barrel must seal");

        // Placed sealed barrel: isFluidValid still reports compatible fluids, while fill/drain are blocked.
        helper.assertTrue(
                barrel.isFluidValid(0, water)
                        && !barrel.isFluidValid(0, cfoam)
                        && barrel.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && barrel.drain(250, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "Placed sealed barrel must keep isFluidValid true for water while blocking fill/drain");

        // Harvested sealed barrel item: PortableTankHandler must report the exact same contract.
        var harvested = new ItemStack(barrelBlock.asItem());
        gregtech.bridge.stack.BlockEntityData.write(
                harvested, barrel.saveItemData(level.registryAccess()), gregtech.content.registry.GTBlockEntities.TANK.get());
        var handheld = new gregtech.engine.fluid.PortableTankHandler(harvested);
        helper.assertTrue(
                handheld.isFluidValid(0, water)
                        && !handheld.isFluidValid(0, cfoam)
                        && handheld.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && handheld.drain(250, GTFluidHandler.FluidAction.EXECUTE).isEmpty()
                        && handheld.getFluidInTank(0).amount() == 1000,
                "Handheld sealed barrel must report isFluidValid true for water while blocking fill/drain");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void enderGarbageDirectClicksOpenMenuWhileAttachmentsHandleFluidsWithoutPlacing(
            GameTestHelper helper) {
        var level = helper.getLevel();
        var binPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var funnelPos = binPos.west();
        var tapPos = binPos.east();
        var dumpPos = helper.absolutePos(new BlockPos(2, 1, 4));
        var binBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "ender_garbage_bin"));
        var dumpBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "ender_garbage_dump"));
        var funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        var tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        var measuringPot = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        var bronzeDrumItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));

        level.setBlockAndUpdate(binPos, binBlock.defaultBlockState());
        level.setBlockAndUpdate(
                funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(
                tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(dumpPos, dumpBlock.defaultBlockState());

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;

            var binHit = new net.minecraft.world.phys.BlockHitResult(
                    binPos.getCenter(), Direction.UP, binPos, false);

            // 1. Empty measuring pot clicking bin body opens menu without placing.
            player.getInventory().setItem(0, new ItemStack(measuringPot));
            var emptyRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, binHit);
            helper.assertTrue(
                    emptyRes.consumesAction()
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.HopperContainerMenu
                            && level.isEmptyBlock(binPos.above()),
                    "Empty measuring pot clicking Ender Garbage Bin must open its menu");
            player.closeContainer();

            // 2. Filled measuring pot clicking bin body opens menu without voiding fluid or placing.
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 500));
            var filledCupRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, binHit);
            helper.assertTrue(
                    filledCupRes.consumesAction()
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.HopperContainerMenu
                            && containedFluid(player.getMainHandItem()).amount() == 500
                            && level.isEmptyBlock(binPos.above()),
                    "Filled measuring pot clicking Ender Garbage Bin must open menu without voiding fluid");
            player.closeContainer();

            // 3. Filled drum clicking bin body opens menu without voiding fluid or placing drum.
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(bronzeDrumItem), Fluids.WATER, 1000));
            var filledDrumRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, binHit);
            helper.assertTrue(
                    filledDrumRes.consumesAction()
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.HopperContainerMenu
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && level.isEmptyBlock(binPos.above()),
                    "Filled drum clicking Ender Garbage Bin must open menu without voiding or placing");
            player.closeContainer();

            // 4. Clicking attached funnel with filled measuring pot still pours into the bin without placing.
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 500));
            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.UP, funnelPos, false);
            var funnelPourRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelPourRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).isEmpty()
                            && level.isEmptyBlock(funnelPos.above()),
                    "Attached fluid funnel on Ender Garbage Bin must still pour held fluid");

            // 5. Refused clicks on attached funnel (empty drum) and tap (filled drum) consume without placing.
            player.getInventory().setItem(0, new ItemStack(bronzeDrumItem));
            var funnelRefuseRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelRefuseRes.consumesAction() && level.isEmptyBlock(funnelPos.above()),
                    "Refused funnel click on Ender Garbage Bin must consume without placing drum");

            player.getInventory().setItem(0, containerWithFluid(new ItemStack(bronzeDrumItem), Fluids.WATER, 1000));
            var tapHit = new net.minecraft.world.phys.BlockHitResult(
                    tapPos.getCenter(), Direction.UP, tapPos, false);
            var tapRefuseRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    tapRefuseRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && level.isEmptyBlock(tapPos.above()),
                    "Refused tap click on Ender Garbage Bin must consume without placing drum");

            // 6. Direct click on Ender Garbage Dump with empty measuring pot opens dump menu without draining.
            player.getInventory().setItem(0, new ItemStack(measuringPot));
            var dumpHit = new net.minecraft.world.phys.BlockHitResult(
                    dumpPos.getCenter(), Direction.UP, dumpPos, false);
            var dumpRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, dumpHit);
            helper.assertTrue(
                    dumpRes.consumesAction()
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.GarbageDumpContainerMenu
                            && containedFluid(player.getMainHandItem()).isEmpty(),
                    "Empty measuring pot clicking Ender Garbage Dump must open dump menu without draining");
            player.closeContainer();
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static GTItemHandler itemCapability(
            net.minecraft.server.level.ServerLevel level, BlockPos pos, Direction side) {
        return BlockCapabilities.itemHandler(level, pos, side);
    }

    private static GTFluidHandler fluidCapability(net.minecraft.server.level.ServerLevel level, BlockPos pos, Direction side) {
        return BlockCapabilities.fluidHandler(level, pos, side);
    }
}

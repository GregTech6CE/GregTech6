package gregtech.gametest;

import static gregtech.gametest.FluidToolAccessTestSupport.containedFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.containerWithFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.fluidCapability;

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
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.recipe.RecipeMap;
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

/** Tap/nozzle/drain access, machine fluid views, vessel fluid flags, and garbage dump recovery. */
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

        // Placed barrels follow GT6 TileEntityBase08Barrel: accept fills and resolve hazards on server tick.
        helper.assertTrue(barrel.isFluidValid(0, water) && barrel.isFluidValid(0, mercury),
                "Placed wooden barrel must accept water and mercury");
        helper.assertTrue(barrel.fill(cfoam, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Placed wooden barrel must accept non-SIMPLE CFoam before tick corrosion");
        barrel.tick();
        helper.assertTrue(
                !barrel.isRemoved() && barrel.getFluidInTank(0).isEmpty(),
                "Placed wooden barrel must fizz and empty non-SIMPLE CFoam without breaking");
        helper.assertTrue(barrel.fill(mercury, GTFluidHandler.FluidAction.EXECUTE) == 144,
                "Placed wooden barrel must still hold SIMPLE Mercury");
        barrel.tick();
        helper.assertTrue(
                !barrel.isRemoved() && barrel.getFluidInTank(0).amount() == 144,
                "Placed wooden barrel must retain SIMPLE Mercury");

        // Magic-proof wooden barrel retains SIMPLE+MAGIC Rainbow Sap, while non-SIMPLE CFoam still fizzes.
        var magicBarrelPos = helper.absolutePos(new BlockPos(2, 1, 1));
        var magicBarrelBlock =
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel_ironwood"));
        level.setBlockAndUpdate(magicBarrelPos, magicBarrelBlock.defaultBlockState());
        var magicBarrel = (TankBlockEntity) level.getBlockEntity(magicBarrelPos);
        helper.assertTrue(magicBarrel != null, "Ironwood barrel fixture failed");
        helper.assertTrue(
                magicBarrel.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Ironwood barrel must accept SIMPLE+MAGIC Rainbow Sap");
        magicBarrel.tick();
        helper.assertTrue(
                !magicBarrel.isRemoved() && magicBarrel.getFluidInTank(0).amount() == 250,
                "Magic-proof ironwood barrel must retain Rainbow Sap across ticks");

        // Handheld PortableTankHandler keeps GT6 IFluidContainerItem pre-rejection.
        var cheapWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel"));
        var bronzeDrumItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        var tungstenSteelDrumItem =
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_tungsten_steel"));
        var adamantiumDrumItem =
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_adamantium"));
        var steam = GTFluids.amount("Steam", 250);
        var nitricAcid = GTFluids.amount("GenLiquid_NitricAcid", 250);
        helper.assertTrue(!steam.isEmpty() && !nitricAcid.isEmpty(), "Steam and NitricAcid must be registered");
        var cheapWoodHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(cheapWoodItem));
        var bronzeDrumHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(bronzeDrumItem));
        var tungstenSteelHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(tungstenSteelDrumItem));
        var adamantiumHandler = new gregtech.engine.fluid.PortableTankHandler(new ItemStack(adamantiumDrumItem));
        helper.assertTrue(
                cheapWoodHandler.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(cfoam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(nitroFuel, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(neutralMatter, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && cheapWoodHandler.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Handheld wooden barrel must reject MAGIC and non-SIMPLE fluids");
        helper.assertTrue(
                bronzeDrumHandler.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && adamantiumHandler.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "Handheld barrels/drums must reject POWER_CONDUCTING fluids such as Steam");
        helper.assertTrue(
                tungstenSteelHandler.fill(nitricAcid, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && tungstenSteelHandler.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Handheld tungstensteel drum must reject ACID and accept MAGIC");
        helper.assertTrue(
                adamantiumHandler.fill(rainbowSap, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Handheld adamantium drum must accept MAGIC Rainbow Sap");

        // Placed drum accepts POWER_CONDUCTING Steam and fizzes it away on tick without destroying the drum.
        var bronzePos = helper.absolutePos(new BlockPos(3, 1, 3));
        var bronzeBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(bronzePos, bronzeBlock.defaultBlockState());
        var bronzeDrum = (TankBlockEntity) level.getBlockEntity(bronzePos);
        helper.assertTrue(
                bronzeDrum != null && bronzeDrum.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 250,
                "Placed drum must accept Steam before tick fizz");
        bronzeDrum.tick();
        helper.assertTrue(
                !bronzeDrum.isRemoved() && bronzeDrum.getFluidInTank(0).isEmpty(),
                "Placed drum must fizz POWER_CONDUCTING Steam without breaking");

        // Pouring MAGIC Rainbow Sap into an ordinary placed wooden barrel succeeds and destroys it on tick.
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
                    cheapBarrel.getFluidInTank(0).sameFluid(rainbowSap),
                    "Pre-filled creative tank must pour MAGIC Rainbow Sap into ordinary wooden barrel");
            cheapBarrel.tick();
            helper.assertTrue(
                    cheapBarrel.isRemoved() && level.getBlockState(cheapBarrelPos).isAir(),
                    "Ordinary wooden barrel must dissolve on tick when holding MAGIC Rainbow Sap");

            var filledAdamantium = containerWithFluid(new ItemStack(adamantiumDrumItem), rainbowSap.fluid(), 1000);
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            level.setBlockAndUpdate(cheapBarrelPos, cheapBarrelBlock.defaultBlockState());
            var secondBarrel = (TankBlockEntity) level.getBlockEntity(cheapBarrelPos);
            helper.assertTrue(secondBarrel != null, "Second wooden barrel fixture failed");
            player.getInventory().setItem(0, filledAdamantium.copy());
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, cheapHit);
            helper.assertTrue(
                    secondBarrel.getFluidInTank(0).amount() == 1000,
                    "Filled adamantium drum must pour MAGIC Rainbow Sap into ordinary wooden barrel");
            secondBarrel.tick();
            helper.assertTrue(
                    secondBarrel.isRemoved() && level.getBlockState(cheapBarrelPos).isAir(),
                    "Wooden barrel poured from drum must dissolve on tick");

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

        // Placed sealed barrel: does not pre-reject fluid kinds, while seal blocks fill/drain.
        helper.assertTrue(
                barrel.isFluidValid(0, water)
                        && barrel.isFluidValid(0, cfoam)
                        && barrel.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 0
                        && barrel.drain(250, GTFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "Placed sealed barrel must keep isFluidValid permissive while blocking fill/drain");

        // Harvested sealed barrel item: PortableTankHandler still pre-rejects incompatible fluids.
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
                "Handheld sealed barrel must reject incompatible fluids via isFluidValid while blocking fill/drain");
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
}

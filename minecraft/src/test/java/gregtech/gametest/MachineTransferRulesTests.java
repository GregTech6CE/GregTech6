package gregtech.gametest;

import static gregtech.engine.fluid.FluidCompat.EXECUTE;
import static gregtech.engine.fluid.FluidCompat.SIMULATE;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.HeatHandler;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.blockentity.SapBagBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.BehaviorMachineBlockEntity;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.blockentity.machine.HeatExchangerBlockEntity;
import gregtech.content.blockentity.machine.LargeHeatExchangerControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeRecipeMachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.registry.GTTanks;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.CompressedGasReceiver;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.stack.NbtCompat;
import gregtech.platform.Mc;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineTransferRulesTests {
    private MachineTransferRulesTests() {}

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void compressedFuelTransferUsesTheLegacyTankRoomBeforeExtraction(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "fuel_api_test"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        var diesel = GTFluids.stack("Diesel", 1000);
        helper.assertTrue(diesel != null && generator.getTankCapacity(0) == 4000,
                "the declared generator has a 4000 mB fuel tank and accepts the registered diesel fuel");
        var legacyTank = new FluidTank(4000);
        legacyTank.setFluid(gregtech.engine.fluid.FluidCompat.copyWithAmount(diesel, 3000));
        var tag = new CompoundTag();
        tag.putLong("gt.energy", 64);
        tag.put("gt.fuel", NbtCompat.writeTank(legacyTank, new CompoundTag(), level.registryAccess()));
        NbtCompat.loadBlockEntity(generator, tag, level.registryAccess());
        helper.assertTrue(generator.fuelAmount() == 3000, "the loader tank saved by the old generator restores 3000 mB");
        int legacyRoom = legacyTank.fill(diesel, SIMULATE);
        helper.assertTrue(legacyRoom == 1000 && legacyTank.fill(diesel, EXECUTE) == 1000
                        && legacyTank.fill(diesel, EXECUTE) == 0,
                "the old tank admitted a nested fill between its 1000 mB preview and delivery");

        var sourcePos = pos.east();
        var barrelState = Blocks.BARREL.defaultBlockState();
        level.setBlockAndUpdate(sourcePos, barrelState);
        class CompressedSource extends BarrelBlockEntity implements CompressedGasReceiver {
            private int remaining = 1000;
            private int nested;
            private int extracted;

            CompressedSource() { super(sourcePos, barrelState); }

            @Override public int receiveCompressedGas(Direction side, FluidStack stack) { return 0; }

            @Override public FluidStack extractCompressedGas(Direction side, int amount, boolean execute) {
                if (side != Direction.WEST) return FluidStack.EMPTY;
                int delivered = Math.min(remaining, amount);
                if (execute) {
                    nested = generator.fill(diesel, EXECUTE);
                    extracted += delivered;
                    remaining -= delivered;
                }
                return gregtech.engine.fluid.FluidCompat.copyWithAmount(diesel, delivered);
            }
        }
        var source = new CompressedSource();
        level.removeBlockEntity(sourcePos);
        level.setBlockEntity(source);

        generator.tick();

        helper.assertTrue(source.nested == 0 && source.extracted == 1000 && source.remaining == 0,
                "the exact source face supplies 1000 mB while the same room rejects a nested insertion");
        helper.assertTrue(generator.fuelAmount() == 4000 && generator.storedEnergy() == 64,
                "the source debit appears in the original fuel tank and no fuel was burned during the measurement");
        var saved = NbtCompat.saveWithoutMetadata(generator, level.registryAccess());
        var oldReader = new FluidTank(4000);
        NbtCompat.readTank(oldReader, saved.getCompound("gt.fuel"), level.registryAccess());
        helper.assertTrue(oldReader.getFluidAmount() == 4000 && oldReader.getFluid().getFluid() == diesel.getFluid(),
                "the old loader tank can still read the saved amount and fluid identity");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void downsizedFuelGeneratorKeepsLegacyContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "fuel_api_test"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
        var diesel = GTFluids.stack("Diesel", 8_000);
        int capacity = generator.getTankCapacity(0);
        var oldWriter = new FluidTank(8_000);
        helper.assertTrue(capacity == 4_000 && oldWriter.fill(diesel, EXECUTE) == 8_000,
                "The legacy generator has twice the current fuel capacity");
        var savedTank = NbtCompat.writeTank(oldWriter, new CompoundTag(), lookup);
        var oldReader = new FluidTank(capacity);
        NbtCompat.readTank(oldReader, savedTank.copy(), lookup);
//? if <1.21.1 {
        helper.assertTrue(oldReader.getFluidAmount() == 8_000, "The old flat Forge reader preserves the full contents");
//?}
        var data = new CompoundTag();
        data.putLong("gt.energy", 32);
        data.putBoolean("gt.stopped", true);
        data.put("gt.fuel", savedTank);
        NbtCompat.loadBlockEntity(generator, data, lookup);
        var savedAgain = NbtCompat.saveWithoutMetadata(generator, lookup).getCompound("gt.fuel");
        var resaved = NbtCompat.readFluid(savedAgain.contains("Fluid") ? savedAgain.getCompound("Fluid") : savedAgain, lookup);
        helper.assertTrue(generator.fuelAmount() == 8_000 && resaved.getAmount() == 8_000
                        && resaved.getFluid() == diesel.getFluid(),
                "Legacy fuel must survive read and save, found " + generator.fuelAmount() + "/" + resaved.getAmount());
        helper.assertTrue(generator.fill(diesel, SIMULATE) == 0 && generator.fill(diesel, EXECUTE) == 0,
                "Restoring excess fuel does not make more room");

        var nested = new CompoundTag();
        nested.put("Fluid", NbtCompat.saveFluid(new FluidStack(diesel.getFluid(), 1), lookup));
        nested.putLong("Amount", 8_000);
        data.put("gt.fuel", nested);
        NbtCompat.loadBlockEntity(generator, data, lookup);
        helper.assertTrue(generator.fuelAmount() == 8_000, "The amount in the legacy envelope is authoritative");
        var tap = generator.fluidToolHandler(Direction.NORTH, false);
        helper.assertTrue(tap.drain(5_000, EXECUTE).getAmount() == 5_000 && generator.getTankCapacity(0) == 4_000,
                "Legacy fuel remains usable and the tank returns to its declared limit");
        int filled = generator.receiveTransfer(diesel, room -> {
            var replacement = data.copy();
            replacement.putLong("gt.energy", 64);
            NbtCompat.loadBlockEntity(generator, replacement, lookup);
            helper.assertTrue(room == 1_000 && generator.fuelAmount() == 3_000 && generator.storedEnergy() == 32,
                    "A load during reserved input leaves the whole machine alone");
            return new FluidStack(diesel.getFluid(), room);
        });
        helper.assertTrue(filled == 1_000 && generator.fuelAmount() == 4_000 && generator.fill(diesel, EXECUTE) == 0,
                "Normal input resumes at the configured 4000 mB limit");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void tankCapacityUsesSourceFluidForQueriesAndTransfers(GameTestHelper helper) {
        var tank = new FluidTankGT(1_000);
        tank.setAdjustableCapacity(key -> "minecraft:water".equals(key) ? 8_000 : 0, 1);
        var flowingWater = new FluidStack(Fluids.FLOWING_WATER, 10_000);
        helper.assertTrue(tank.capacity() == 1_000 && tank.capacity(flowingWater) == 8_000
                        && tank.fill(flowingWater, SIMULATE) == 8_000 && tank.isEmpty(),
                "querying and simulating flowing water should use the source fluid's capacity");
        helper.assertTrue(tank.fill(flowingWater, EXECUTE) == 8_000 && tank.getFluid().getFluid() == Fluids.WATER,
                "filling should store the source fluid up to its configured capacity");
        tank.setEmpty();

        int delivered = tank.receiveTransfer(flowingWater, room -> {
            helper.assertTrue(room == 8_000 && tank.fill(flowingWater, SIMULATE) == 0,
                    "the same capacity should be reserved before calling the supplier");
            return new FluidStack(Fluids.WATER, 7_000);
        });
        helper.assertTrue(delivered == 7_000 && tank.getAmount() == 7_000,
                "the reserved delivery should store only the amount supplied");

        var donor = new FluidTankGT(2_000);
        donor.fill(new FluidStack(Fluids.WATER, 2_000), EXECUTE);
        helper.assertTrue(tank.add(400) == 400 && donor.transferTo(tank, 2_000) == 600
                        && tank.getAmount() == 8_000 && donor.getAmount() == 1_400,
                "addition and direct tank transfer should share the capacity and preserve the donor's remainder");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void clearingTankOverrideKeepsPromisedRoom(GameTestHelper helper) {
        var tank = new FluidTankGT(1_000);
        var water = new FluidStack(Fluids.WATER, 2_000);
        tank.setAdjustableCapacity(key -> "minecraft:water".equals(key) ? 2_000 : 0, 1);
        int delivered = tank.receiveTransfer(water, room -> {
            helper.assertTrue(room == 2_000 && !tank.setAdjustableCapacity(null, 1),
                    "Clearing the override must respect the space already reserved for the supplier");
            return new FluidStack(Fluids.WATER, 500);
        });
        helper.assertTrue(delivered == 500 && tank.setAdjustableCapacity(null, 1),
                "Once the transfer settles the capacity can return to its base limit");
        helper.assertTrue(tank.capacity(water) == 1_000 && tank.fill(water, EXECUTE) == 500
                        && tank.getAmount() == 1_000,
                "The base limit applies to capacity queries and the next actual deposit");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void machineFluidCoversGateBothDirections(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var input = placeDrum(helper, pos.above());
        var outputSide = machine.autoIORelativeToAbsolute(machine.faceConfig().fluidAutoOutput());
        var output = placeDrum(helper, pos.relative(outputSide));

        var water = new FluidStack(Fluids.WATER, 25);
        helper.assertTrue(input.fill(water, EXECUTE) == 25, "input drum holds water");
        // Seed a matching recipe input tank so this fixture only depends on face access.
        machine.getTanksInput()[0].setFluid(water, 1);
        machine.getTanksOutput()[0].setFluid(water, 25);
        var lookup = level.registryAccess();
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, new FluidStack(Fluids.LAVA, 1), lookup)
                && machine.attachCover(Direction.UP, filter.copy()) && machine.attachCover(outputSide, filter.copy()),
                "both machine faces have a lava-only filter");

        int inputFace = machine.faceConfig().fluidAutoInput();
        int outputFace = machine.faceConfig().fluidAutoOutput();
        var transfer = new MachineAutoIO(machine);
//? if >=1.21.1 {
        /*var inputPort = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var outputPort = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, outputSide);
*///?} else {
        var inputPort = machine.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP)
                .orElseThrow(AssertionError::new);
        var outputPort = machine.getCapability(ForgeCapabilities.FLUID_HANDLER, outputSide)
                .orElseThrow(AssertionError::new);
//?}
        helper.assertTrue(inputPort.fill(water, SIMULATE) == 0 && outputPort.drain(25, SIMULATE).isEmpty(),
                "the passive ports deny water in their respective directions");
        transfer.inputFluids(level, pos, inputFace);
        transfer.outputFluids(level, pos, outputFace);
        helper.assertTrue(input.getFluidInTank(0).getAmount() == 25 && output.getFluidInTank(0).isEmpty()
                        && machine.getTanksInput()[0].getAmount() == 1 && machine.getTanksOutput()[0].getAmount() == 25,
                "active transfer changes neither source nor destination when the cover denies the fluid");

        machine.removeCover(Direction.UP);
        machine.removeCover(outputSide);
        transfer.inputFluids(level, pos, inputFace);
        transfer.outputFluids(level, pos, outputFace);
        helper.assertTrue(input.getFluidInTank(0).isEmpty() && output.getFluidInTank(0).getAmount() == 25
                        && machine.getTanksInput()[0].getAmount() == 26 && machine.getTanksOutput()[0].isEmpty(),
                "active transfer resumes through the same open faces");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void fluidTransferReservesTheExactVolumeThroughCallbacks(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var inventory = machine.autoIOInventory();
        var input = machine.getTanksInput()[0];
        var water = new FluidStack(Fluids.WATER, 120);
        input.setFluid(water, input.capacity(water) - 120);
        var donor = new FluidTank(120) {
            @Override public FluidStack drain(int amount, FluidAction action) {
                var drained = super.drain(amount, action);
                if (action.execute()) {
                    helper.assertTrue(inventory.fill(water, EXECUTE) == 0,
                            "A source callback must not fill admitted input space");
                    helper.assertTrue(!input.setFluid(new FluidStack(Fluids.LAVA, 100)),
                            "A source callback must not change the admitted fluid identity");
                }
                return drained;
            }
        };
        donor.setFluid(water.copy());
        MachineAutoIO.pullFluids(() -> donor, inventory, stack -> true);
        helper.assertTrue(donor.getFluidAmount() == 0 && input.getAmount() == input.capacity(water),
                "Emptying a native tank must deliver its entire live stack to the reserved input");

        var output = machine.getTanksOutput()[0];
        output.setFluid(water, 120);
        var receiver = new FluidTankGT(120);
        receiver.setOnChanged(() -> {
            helper.assertTrue(machine.drain(120, EXECUTE).isEmpty(), "A receiver callback cannot draw reserved output");
            helper.assertTrue(!output.setEmpty() && !output.setFluid(new FluidStack(Fluids.LAVA, 100)),
                    "A receiver callback cannot clear or replace the fluid awaiting settlement");
        });
        helper.assertTrue(MachineAutoIO.pushFluid(output, receiver, water) == 120
                        && output.isEmpty() && receiver.getAmount() == 120,
                "The ordinary machine must settle the same volume into the receiver once");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void partialFluidDeliveryLeavesUnreservedVolumeAvailable(GameTestHelper helper) {
        var water = new FluidStack(Fluids.WATER, 60);
        var source = new FluidTankGT(100);
        source.setFluid(new FluidStack(Fluids.WATER, 100));
        var receiver = new FluidTank(25) {
            @Override protected void onContentsChanged() {
                helper.assertTrue(!source.setEmpty(), "Pending output must reject a whole-tank clear");
                helper.assertTrue(source.drain(60, EXECUTE).getAmount() == 40,
                        "The callback may still take the unreserved 40 mB");
            }
        };
        helper.assertTrue(MachineAutoIO.pushFluid(source, receiver, water) == 25
                        && receiver.getFluidAmount() == 25 && source.getAmount() == 35 && source.contains(water),
                "A 25 mB delivery and a 40 mB nested drain must leave 35 mB of the same fluid");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void positionedFluidIntakeHonorsTheBoundPartCover(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "remote_fluid_intake"));
        level.setBlockAndUpdate(pos, block.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(pos);
        var partPos = pos.east();
        level.setBlockAndUpdate(partPos, LargeMachineParts.block(18009).defaultBlockState());
        var part = (PanelCoverHost) level.getBlockEntity(partPos);
        var input = placeDrum(helper, partPos.above());
        var water = new FluidStack(Fluids.WATER, 25);
        var tank = machine.getTanksInput()[0];
        tank.setFluid(water, 1);

        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Intake fixture did not form"))
                .thenExecute(() -> {
                    var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
                    CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
                    helper.assertTrue(part.attachCover(Direction.UP, shutter) && part.panels().shuttered(Direction.UP),
                            "The bound intake cover did not close");
                    helper.assertTrue(input.fill(water, EXECUTE) == 25, "The donor drum must hold water");
                    BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
                    helper.assertTrue(input.getFluidInTank(0).getAmount() == 25 && tank.getAmount() == 1,
                            "The positioned intake bypassed the cover on the bound part");

                    part.removeCover(Direction.UP);
                    BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
                    helper.assertTrue(input.getFluidInTank(0).isEmpty() && tank.getAmount() == 26,
                            "The positioned intake did not resume after opening the bound part");
                }).thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void adjacentFluidIntakeStopsAfterTheSourceIsReplaced(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        int inputFace = machine.faceConfig().fluidAutoInput();
        helper.assertTrue(machine.autoIORelativeToAbsolute(inputFace) == Direction.UP,
                "the mixer fixture draws from the actual top face");
        checkIntakeAfterSourceReplacement(helper, machine, pos.above(),
                () -> new MachineAutoIO(machine).inputFluids(level, pos, inputFace));
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void positionedFluidIntakeStopsAfterTheSourceIsReplaced(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "remote_fluid_intake"));
        level.setBlockAndUpdate(pos, block.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(pos);
        var partPos = pos.east();
        level.setBlockAndUpdate(partPos, LargeMachineParts.block(18009).defaultBlockState());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "the positioned intake fixture must form"))
                .thenExecute(() -> checkIntakeAfterSourceReplacement(helper, machine, partPos.above(),
                        () -> BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine)))
                .thenSucceed();
    }

    private static void checkIntakeAfterSourceReplacement(GameTestHelper helper, BasicMachineBlockEntity machine,
            BlockPos sourcePos, Runnable transfer) {
        var world = helper.getLevel();
        var bagState = BuiltInRegistries.BLOCK.get(Mc.gregtechId("sap_bag")).defaultBlockState();
        world.setBlockAndUpdate(sourcePos, bagState);
        var water = new FluidStack(Fluids.WATER, 1);
        var first = new FluidTankGT(100);
        first.setFluid(water, 30);
        var second = new FluidTankGT(100);
        second.setFluid(water, 70);
        var donor = new SapBagBlockEntity(sourcePos, bagState) {
            @Override public int getTanks() { return 2; }
            @Override public FluidStack getFluidInTank(int slot) { return (slot == 0 ? first : second).getFluid(); }
            @Override public FluidStack drain(FluidStack fluid, FluidAction action) {
                var result = first.drain(fluid, action);
                if (result.isEmpty()) return second.drain(fluid, action);
                if (action.execute()) {
                    world.removeBlock(sourcePos, false);
                    world.setBlockAndUpdate(sourcePos, bagState);
                }
                return result;
            }
        };
        world.removeBlockEntity(sourcePos);
        world.setBlockEntity(donor);
        var intake = machine.getTanksInput()[0];
        intake.setFluid(water, 1);

        transfer.run();

        helper.assertTrue(donor.isRemoved() && world.getBlockEntity(sourcePos) instanceof SapBagBlockEntity replacement
                        && replacement != donor && replacement.getFluidInTank(0).isEmpty(),
                "the first extraction replaces the donor with an empty bag at its original location");
        helper.assertTrue(first.isEmpty() && second.getAmount() == 70 && intake.getAmount() == 31,
                "the first 30 mB settle, while the removed donor's second tank is never called");
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void unsidedMachineItemViewExposesPotionSlotsAndRestrictsExtraction(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("fermenter_stainless_steel"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var storage = machine.autoIOInventory();
        int potionSlot = storage.inputCount();
//? if >=1.21.1 {
        /*var port = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
*///?} else {
        var port = machine.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElseThrow(AssertionError::new);
//?}
        helper.assertTrue(port != null && port.getSlots() == storage.items().getSlots() + 1
                        && port.insertItem(potionSlot, new ItemStack(Items.POTION), false).isEmpty()
                        && storage.potionInput().getStackInSlot(0).is(Items.POTION),
                "the unsided capability exposes the dedicated potion slot");
        storage.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        storage.items().setStackInSlot(potionSlot, new ItemStack(Items.COAL));
        helper.assertTrue(port.extractItem(0, 1, false).isEmpty() && port.extractItem(potionSlot, 1, false).isEmpty()
                        && port.extractItem(potionSlot + 1, 1, false).is(Items.COAL),
                "the unsided capability extracts only machine outputs");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void sidedBehaviorCombinesGlobalAndFaceRules(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_receiver"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(pos);
        var behavior = (StructureApiTestAddon.ReceiverBehavior) machine.behavior();
        behavior.filterGlobally = true;
        var items = machine.itemHandler(Direction.UP);
        var fluids = machine.fluidHandler(Direction.UP);
        var coal = new ItemStack(Items.COAL);
        var iron = new ItemStack(Items.IRON_INGOT);
        var lava = new FluidStack(Fluids.LAVA, 10);
        var water = new FluidStack(Fluids.WATER, 10);
        helper.assertTrue(!items.isItemValid(0, coal) && items.insertItem(0, coal, false).is(Items.COAL)
                        && !fluids.isFluidValid(0, lava) && fluids.fill(lava, EXECUTE) == 0,
                "a permissive face never bypasses a machine-wide rejection");

        behavior.blockFaces = true;
        var unsidedItems = machine.itemHandler(null);
        var unsidedFluids = machine.fluidHandler(null);
        helper.assertTrue(items.insertItem(0, iron, false).is(Items.IRON_INGOT) && fluids.fill(water, EXECUTE) == 0
                        && !unsidedItems.isItemValid(0, iron) && unsidedItems.insertItem(0, iron, false).is(Items.IRON_INGOT)
                        && !unsidedFluids.isFluidValid(0, water) && unsidedFluids.fill(water, EXECUTE) == 0,
                "both explicit faces and the null face honor the addon's additional rules");
        behavior.blockFaces = false;
        helper.assertTrue(items.insertItem(0, iron, false).isEmpty() && fluids.fill(water, EXECUTE) == 10
                        && unsidedItems.insertItem(0, iron, false).isEmpty() && unsidedFluids.fill(water, EXECUTE) == 10,
                "both views accept an input only when both rules allow it");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void heatExchangeHonorsCapacityAndPreservesWholeFuelBatches(GameTestHelper helper) {
        var level = helper.getLevel();
        var smallPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var largePos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(smallPos,
                BuiltInRegistries.BLOCK.get(Mc.gregtechId("heat_exchanger_invar")).defaultBlockState());
        level.setBlockAndUpdate(largePos,
                BuiltInRegistries.BLOCK.get(Mc.gregtechId("heat_exchanger_main")).defaultBlockState());
        var small = (HeatExchangerBlockEntity) level.getBlockEntity(smallPos);
        var large = (HeatHandler) level.getBlockEntity(largePos);

        helper.assertTrue(small.fill(new FluidStack(Fluids.LAVA, 1), EXECUTE) == 1, "the exchanger accepts a lava batch");
        small.tick();
        helper.assertTrue(small.heatStored() > small.settings().bufferTarget()
                        && small.heatStored() <= small.heatCapacity() && small.getFluidInTank(0).isEmpty(),
                "a whole fuel batch may exceed the refill target without exceeding capacity");
        for (HeatHandler handler : new HeatHandler[] {small, large}) {
            long stored = handler.heatStored();
            long room = handler.heatCapacity() - stored;
            helper.assertTrue(handler.insertHeat(Long.MAX_VALUE, true) == room && handler.heatStored() == stored
                            && handler.insertHeat(Long.MAX_VALUE, false) == room,
                    "simulated and committed inserts agree at the real buffer limit");
            helper.assertTrue(handler.heatStored() == handler.heatCapacity()
                            && handler.insertHeat(1, false) == 0 && handler.extractHeat(1, false) == 1
                            && handler.insertHeat(1, false) == 1,
                    "extra heat is refused until the buffer has room");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void recipeMachineReloadWaitsForEitherTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze")).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var input = machine.getTanksInput()[0];
        var output = machine.getTanksOutput()[0];
        var water = new FluidStack(Fluids.WATER, 100);
        input.setFluid(water);
        output.setFluid(water);
        var replacement = NbtCompat.saveWithoutMetadata(machine, level.registryAccess());
        replacement.getCompound("gt.tanks_input0").putLong("Amount", 400);
        replacement.getCompound("gt.tanks_output0").putLong("Amount", 500);
        replacement.putLong("gt.energy", 32);

        int delivered = output.transferOut(water, offer -> {
            assertLoadRefused(helper, machine, replacement);
            return 25;
        });
        int received = input.receiveTransfer(water, amount -> {
            assertLoadRefused(helper, machine, replacement);
            return new FluidStack(Fluids.WATER, 15);
        });
        helper.assertTrue(delivered == 25 && received == 15 && output.getAmount() == 75 && input.getAmount() == 115,
                "Both reservations must settle exactly once on the original state");
        NbtCompat.loadBlockEntityWithComponents(machine, replacement, level.registryAccess());
        helper.assertTrue(input.getAmount() == 400 && output.getAmount() == 500,
                "The same full save must load once both reservations have settled");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void exchangerReloadCannotSplitHeatFromItsTanks(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        for (boolean large : new boolean[] {false, true}) {
            var pos = helper.absolutePos(new BlockPos(large ? 4 : 1, 1, 2));
            String id = large ? "heat_exchanger_main" : "heat_exchanger_invar";
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.gregtechId(id)).defaultBlockState());
            var machine = (GTBlockEntity) level.getBlockEntity(pos);
            var initial = NbtCompat.saveWithoutMetadata(machine, lookup);
            var seed = new FluidTankGT();
            seed.setFluid(new FluidStack(Fluids.WATER, 100));
            seed.writeToNBT(initial.getCompound("gt.cold"), lookup);
            NbtCompat.loadBlockEntityWithComponents(machine, initial, lookup);
            var replacement = initial.copy();
            replacement.putLong("gt.energy", 900);
            seed.setFluid(new FluidStack(Fluids.LAVA, 300));
            seed.writeToNBT(replacement.getCompound("gt.hot"), lookup);
            seed.writeToNBT(replacement.getCompound("gt.cold"), lookup);
            var receiver = placeDrum(helper, pos.north());
            receiver.getFluidTank().setCapacity(25);
            int[] attempts = {0};
            receiver.getFluidTank().setOnChanged(() -> {
                attempts[0]++;
                assertLoadRefused(helper, machine, replacement);
            });
            try {
                if (machine instanceof HeatExchangerBlockEntity small) {
                    small.tick();
                } else {
                    var controller = (LargeHeatExchangerControllerBlockEntity) machine;
                    var port = (gregtech.engine.fluid.FluidPort) controller.portFluidTank(
                            gregtech.engine.multiblock.MultiblockLayout.Role.FLUID_OUTPUT, 1);
                    var outlet = (FluidTankGT) port.delegate();
                    MachineAutoIO.pushFluid(outlet, receiver, outlet.getFluid());
                }
            } finally {
                receiver.getFluidTank().setOnChanged(receiver::setChanged);
            }
            var after = NbtCompat.saveWithoutMetadata(machine, lookup);
            helper.assertTrue(attempts[0] == 1 && receiver.getFluidTank().getAmount() == 25 && after.getCompound("gt.cold").getLong("Amount") == 75
                            && after.getCompound("gt.hot").getLong("Amount") == 0 && after.getLong("gt.energy") == 0,
                    "Partial delivery must leave both exchanger tanks and the heat buffer on the same save");
            NbtCompat.loadBlockEntityWithComponents(machine, replacement, lookup);
            helper.assertTrue(((HeatHandler) machine).heatStored() == 900,
                    "The same load must restore exchanger heat after settlement");
        }
        helper.succeed();
    }

    private static void assertLoadRefused(GameTestHelper helper, GTBlockEntity machine, CompoundTag replacement) {
        var lookup = helper.getLevel().registryAccess();
        var before = NbtCompat.saveWithoutMetadata(machine, lookup);
        NbtCompat.loadBlockEntityWithComponents(machine, replacement, lookup);
        helper.assertTrue(before.equals(NbtCompat.saveWithoutMetadata(machine, lookup)),
                "A nested full load must preserve every field of the transferring machine");
        NbtCompat.loadBlockEntity(machine, replacement, lookup);
        helper.assertTrue(before.equals(NbtCompat.saveWithoutMetadata(machine, lookup)),
                "A nested custom-data load must obey the same rule");
    }

    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void heatExchangeDebitsTheOutletBeforeCallingItsReceiver(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos,
                BuiltInRegistries.BLOCK.get(Mc.gregtechId("heat_exchanger_invar")).defaultBlockState());
        var exchanger = (HeatExchangerBlockEntity) level.getBlockEntity(pos);
        var receiverPos = pos.above();
        var receiverState = Blocks.BARREL.defaultBlockState();
        level.setBlockAndUpdate(receiverPos, receiverState);
        var receiver = new HeatReceiver(receiverPos, receiverState, exchanger);
        level.removeBlockEntity(receiverPos);
        level.setBlockEntity(receiver);

        exchanger.insertHeat(1, false);
        exchanger.tick();
        helper.assertTrue(receiver.received == 1 && receiver.extracted == 0 && exchanger.heatStored() == 0,
                "the receiver can accept the offer but cannot also pull the same unit from the source");
        helper.assertTrue(exchanger.insertHeat(1, false) == 1 && exchanger.heatStored() == 1,
                "the next insert adds exactly one unit to the spent buffer");

        level.setBlockAndUpdate(receiverPos, Blocks.AIR.defaultBlockState());
        exchanger.tick();
        helper.assertTrue(exchanger.heatStored() == 0, "an unconnected outlet still dissipates the offered heat");
        helper.succeed();
    }

    private static final class HeatReceiver extends BarrelBlockEntity implements EnergyBlock {
        private final HeatHandler source;
        private long received;
        private long extracted;

        private HeatReceiver(BlockPos pos, BlockState state, HeatHandler source) {
            super(pos, state);
            this.source = source;
        }

        @Override public boolean isEnergyType(EnergyType energy, Direction side, boolean emitting) {
            return energy == EnergyType.HU && side == Direction.DOWN && !emitting;
        }

        @Override public Collection<EnergyType> getEnergyTypes(Direction side) { return List.of(EnergyType.HU); }
        @Override public long getEnergyDemanded(EnergyType energy, Direction side, long size) { return 1; }
        @Override public long getEnergyOffered(EnergyType energy, Direction side, long size) { return 0; }
        @Override public long getEnergySizeInputRecommended(EnergyType energy, Direction side) { return 1; }
        @Override public long getEnergySizeOutputRecommended(EnergyType energy, Direction side) { return 0; }

        @Override
        public long doInject(EnergyType energy, Direction side, long size, long amount, boolean execute) {
            if (execute) {
                received += size * amount;
                extracted += source.extractHeat(1, false);
            }
            return amount;
        }
    }

//? if <1.21.1 {
    @GameTest(template = "test_empty", batch = "machine_transfer_rules")
    public static void adjacentAndBehindFuelOutputBothReachFeOnlyReceivers(GameTestHelper helper) {
        var level = helper.getLevel();
        for (boolean behind : new boolean[] {false, true}) {
            String id = behind ? "flux_behind" : "flux_back";
            var pos = helper.absolutePos(new BlockPos(behind ? 3 : 1, 1, 1));
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", id));
            level.setBlockAndUpdate(pos, block.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            var generator = (FuelGeneratorBlockEntity) level.getBlockEntity(pos);
            var tag = new CompoundTag();
            tag.putLong("gt.energy", 32);
            generator.load(tag);

            var target = pos.south(behind ? 2 : 1);
            var state = Blocks.BARREL.defaultBlockState();
            level.setBlockAndUpdate(target, state);
            var storage = new EnergyStorage(128);
            var energy = LazyOptional.of(() -> storage);
            level.removeBlockEntity(target);
            level.setBlockEntity(new BarrelBlockEntity(target, state) {
                @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    return cap == ForgeCapabilities.ENERGY && side == Direction.NORTH
                            ? energy.cast() : super.getCapability(cap, side);
                }

                @Override public void invalidateCaps() {
                    super.invalidateCaps();
                    energy.invalidate();
                }
            });
            generator.tick();
            helper.assertTrue(storage.getEnergyStored() == 32 && generator.storedEnergy() == 0,
                    id + " sends its packet to the FE-only handler on the correct face");
        }
        helper.succeed();
    }
//?}

    private static TankBlockEntity placeDrum(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        return (TankBlockEntity) level.getBlockEntity(pos);
    }
}

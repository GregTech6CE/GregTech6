package gregtech.gametest;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.EnergyNodeBlock;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.blockentity.energy.LaserConverterBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.registry.GTEnergyNodes;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTFluids;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.NativeItemInventories;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.platform.Mc;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class EnergyNodeCapabilityLifecycleTests {
    private EnergyNodeCapabilityLifecycleTests() {}

    private static EnergyNodeBlock block(String id) {
        return (EnergyNodeBlock) BuiltInRegistries.BLOCK.get(Mc.gregtechId(id));
    }

    private static EnergyNodeBlockEntity place(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = block(id).defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (EnergyNodeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    @Nullable
    private static IEnergyStorage rfPort(MachineBlockEntity node, @Nullable Direction side) {
//? if >=1.21.1 {
        /*return node.resolveEnergyCapability(side);
*///?} else {
        return node.getCapability(ForgeCapabilities.ENERGY, side).orElse(null);
//?}
    }

    @GameTest(template = "test_empty")
    public static void removedBatteryBoxRejectsRetainedPorts(GameTestHelper helper) {
        var node = place(helper, "battery_box_lv");
        var level = helper.getLevel();
        var unsided = NativeItemInventories.at(level, node.getBlockPos(), null);
        var side = NativeItemInventories.at(level, node.getBlockPos(), Direction.SOUTH);
        var slots = node.batteryInventory();
        var cell = new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1));
        helper.assertTrue(unsided != null && side != null && side.insertItem(0, cell, true).isEmpty(),
                "the live battery box accepts the cell");
        level.setBlockAndUpdate(node.getBlockPos(), Blocks.AIR.defaultBlockState());
        helper.assertTrue(!side.isItemValid(0, cell) && !unsided.isItemValid(0, cell)
                        && side.insertItem(0, cell, false).getCount() == 1
                        && unsided.insertItem(1, cell, false).getCount() == 1,
                "removed inventory ports return the offered battery");
        slots.setStackInSlot(0, cell);
        helper.assertTrue(slots.getStackInSlot(0).isEmpty() && slots.extractItem(0, 1, false).isEmpty(),
                "the old menu inventory cannot regain items");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void fluxMotorPortUsesLiveControlsAndRemoval(GameTestHelper helper) {
        var node = place(helper, "flux_motor_lv");
        var side = rfPort(node, Direction.SOUTH);
        var unsided = rfPort(node, null);
        helper.assertTrue(rfPort(node, Direction.NORTH) == null && side != null && unsided != null,
                "the front is reserved for motor output");
        node.machineControl(null).setEnabled(false);
        helper.assertTrue(!side.canReceive() && side.receiveEnergy(8, false) == 0 && !unsided.canReceive(),
                "the stopped motor rejects RF");
        node.machineControl(null).setEnabled(true);
        helper.assertTrue(side.receiveEnergy(8, false) == 8 && node.stored() == 8, "the motor receives RF again");
        helper.getLevel().setBlockAndUpdate(node.getBlockPos(), Blocks.AIR.defaultBlockState());
        helper.assertTrue(!unsided.canReceive() && unsided.receiveEnergy(8, true) == 0 && side.receiveEnergy(8, false) == 0
                        && unsided.getEnergyStored() == 0 && side.getMaxEnergyStored() == 0 && node.stored() == 8,
                "removed RF ports reject transfers and hide the old buffer");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void fluxDevicesWithTwoOutputsReserveBothEnds(GameTestHelper helper) {
        for (String id : new String[] {"flux_cooler_lv", "flux_magnet_lv"}) {
            var node = place(helper, id);
            var lateral = rfPort(node, Direction.EAST);
            var unsided = rfPort(node, null);
            helper.assertTrue(
                    rfPort(node, Direction.NORTH) == null && rfPort(node, Direction.SOUTH) == null,
                    id + " reserves the front and rear for output");
            helper.assertTrue(lateral != null && unsided != null && lateral.canReceive() && unsided.canReceive(),
                    id + " exposes a live RF input at the side and through the unsided port");
            helper.assertTrue(lateral.receiveEnergy(8, true) == 8 && node.stored() == 0,
                    id + " simulates an RF transfer without changing the buffer");
            helper.assertTrue(lateral.receiveEnergy(8, false) == 8 && node.stored() == 8,
                    id + " accepts RF from the side");
            node.machineControl(null).setEnabled(false);
            helper.assertTrue(!lateral.canReceive() && !unsided.canReceive() && lateral.receiveEnergy(8, false) == 0,
                    id + " rejects RF while stopped");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void bufferedRfPortsFollowFacingAndSpec(GameTestHelper helper) {
        var state = block("flux_motor_lv").defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var node = GTEnergyNodes.ENERGY_NODE.get().create(pos, state);
        var spec = node.spec();
        node.retuneDevice(EnergyNodeSpec.builder("test_rf_buffer", spec.material()).kind(EnergyNodeSpec.Kind.STORAGE)
                .texture(spec.textureFolder()).input(GregTechTags.Energy.RF, 8).output(spec.outType(), 4)
                .capacity(64).name("RF buffer").build());
        helper.assertTrue(rfPort(node, null) == null, "a detached node must not expose writable ports");
        level.setBlockAndUpdate(pos, state);
        level.setBlockEntity(node);
        var south = rfPort(node, Direction.SOUTH);
        var unsided = rfPort(node, null);
        helper.assertTrue(south != null && unsided != null && south.receiveEnergy(12, false) == 12,
                "the generic RF port fills the buffer directly");
        level.setBlockAndUpdate(pos, state.setValue(DirectionalBlock.FACING, Direction.SOUTH));
        helper.assertTrue(rfPort(node, Direction.SOUTH) == null && !south.canReceive() && south.receiveEnergy(8, false) == 0
                        && south.getMaxEnergyStored() == 0 && unsided.canReceive() && unsided.getEnergyStored() == 12,
                "only the retained view of the new front loses access");
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(south.canReceive(), "the retained view becomes available after rotating back");
        node.onChunkUnloaded();
        helper.assertTrue(!south.canReceive() && !unsided.canReceive() && unsided.receiveEnergy(8, false) == 0,
                "unloading closes both cached views");
        node.onLoad();
        helper.assertTrue(south.canReceive() && unsided.getEnergyStored() == 12,
                "reattachment resumes the same buffer without restoring stale permissions");
        var replacement = place(helper, "rotation_transformer_wood");
        helper.assertTrue(rfPort(replacement, null) == null && !unsided.canReceive() && unsided.receiveEnergy(8, false) == 0
                        && unsided.getEnergyStored() == 0 && unsided.getMaxEnergyStored() == 0,
                "the old unsided RF port cannot access a non-RF device");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void bufferedNodeCannotSellTheSamePacketByPushAndPull(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = block("flux_motor_lv").defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        var node = GTEnergyNodes.ENERGY_NODE.get().create(pos, state);
        var spec = node.spec();
        node.retuneDevice(EnergyNodeSpec.builder("test_push_pull", spec.material()).kind(EnergyNodeSpec.Kind.STORAGE)
                .texture(spec.textureFolder()).input(EnergyType.RF, 8).output(EnergyType.EU, 4)
                .capacity(64).name("Shared buffer").build());
        level.setBlockAndUpdate(pos, state);
        level.setBlockEntity(node);
        var receiver = new AddonEnergyPort(pos.north(), 4) {
            long pushed, pulled;

            @Override
            public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
                helper.assertTrue(node.stored() == 4, "a pending receipt still appears in the meter");
                pulled += node.doEnergyExtraction(type, Direction.NORTH, size, amount, true);
                pushed += amount;
                return amount;
            }
        };
        level.setBlockAndUpdate(pos.north(), Blocks.BARREL.defaultBlockState());
        level.setBlockEntity(receiver);
        var input = rfPort(node, Direction.SOUTH);
        helper.assertTrue(input != null && input.receiveEnergy(4, false) == 4
                        && node.doEnergyExtraction(EnergyType.EU, Direction.NORTH, 4, 1, false) == 1,
                "the buffered converter can supply a pull before it starts pushing");
        node.tick();
        helper.assertTrue(receiver.pushed == 1 && receiver.pulled == 0 && node.stored() == 0,
                "a receiver cannot pull the same packet while accepting a push");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void laserSharesOneInputBudgetAcrossGtAndFe(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("flux_laser_lv")).defaultBlockState()
                .setValue(LaserConverterBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var laser = (LaserConverterBlockEntity) level.getBlockEntity(pos);
        var rear = rfPort(laser, Direction.SOUTH);
        var rf = GregTechTags.Energy.RF;
        int rate = (int) laser.spec().input();
        helper.assertTrue(rear != null && rear.receiveEnergy(rate, true) == rate && laser.getEnergyStored(rf, null) == 0,
                "simulated FE must not consume the laser input budget");
        helper.assertTrue(rfPort(laser, Direction.NORTH) == null && !rear.canExtract()
                        && laser.doEnergyInjection(rf, Direction.NORTH, rate, 1, true) == 0
                        && laser.doEnergyInjection(rf, Direction.SOUTH, -rate, 1, true) == 0
                        && laser.getEnergyDemanded(rf, Direction.SOUTH, -rate) == 0,
                "the laser only accepts positive packets on input faces");
        laser.machineControl(null).setEnabled(false);
        helper.assertTrue(!rear.canReceive() && rear.receiveEnergy(rate, false) == 0
                        && laser.doEnergyInjection(rf, Direction.SOUTH, rate, 1, true) == 0,
                "stopping the laser closes both input paths");
        laser.machineControl(null).setEnabled(true);
        helper.assertTrue(rear.receiveEnergy(rate, false) == rate
                        && laser.doEnergyInjection(rf, Direction.SOUTH, rate, 2, true) == 1
                        && rear.receiveEnergy(1, false) == 0
                        && laser.conversionMeter().input(level.getGameTime() + 1) == 2L * rate,
                "FE and GT must share the same two-packet capacity");
        var saved = NbtCompat.saveWithoutMetadata(laser, level.registryAccess());
        helper.assertTrue(saved.getLong("gt.laser.energy") == 2L * rate && !saved.contains("gt.machine"),
                "the laser keeps a single flat buffer field");
        laser.tick();
        helper.assertTrue(rear.getEnergyStored() == 0 && laser.machineControl(null).running()
                        && !laser.machineControl(null).active(),
                "an unconnected laser wastes its supply but does not report an emitted packet");
        NbtCompat.loadBlockEntity(laser, saved, level.registryAccess());
        level.setBlockAndUpdate(pos, state.setValue(LaserConverterBlock.FACING, Direction.SOUTH));
        helper.assertTrue(!rear.canReceive() && rear.receiveEnergy(1, false) == 0
                        && laser.getEnergyStored(rf, null) == 2L * rate,
                "the retained port cannot bypass a rotation or overwrite restored energy");
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.gregtechId("co2_laser_lv")).defaultBlockState());
        var electric = (LaserConverterBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(rfPort(electric, null) == null && rfPort(electric, electric.front().getOpposite()) == null,
                "a non-flux laser must not advertise an FE input");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void turbineInletReflectsMissingTankAndRemoval(GameTestHelper helper) {
        var node = place(helper, "steam_turbine_bronze");
        var level = helper.getLevel();
        var inlet = BlockCapabilities.fluidHandler(level, node.getBlockPos(), Direction.SOUTH);
        var steam = FluidAmount.of(GTFluids.still("Steam").get(), 9);
        helper.assertTrue(inlet != null && inlet.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 9,
                "steam enters the rear inlet");
        NbtCompat.loadBlockEntity(node, new CompoundTag(), level.registryAccess());
        helper.assertTrue(inlet.getFluidInTank(0).isEmpty() && node.turbineSteamAmount() == 0
                        && inlet.getTankCapacity(0) == node.spec().inputRate() * 4,
                "a snapshot without a tank clears the retained inlet and preserves its rated capacity");
        level.setBlockAndUpdate(node.getBlockPos(), Blocks.AIR.defaultBlockState());
        helper.assertTrue(inlet.getTanks() == 0 && inlet.getTankCapacity(0) == 0 && !inlet.isFluidValid(0, steam)
                        && inlet.fill(steam, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "a removed turbine exposes no tank through the old inlet");
        helper.succeed();
    }
}

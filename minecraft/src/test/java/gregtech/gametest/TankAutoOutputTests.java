package gregtech.gametest;

import static gregtech.engine.fluid.FluidCompat.EXECUTE;
import static gregtech.engine.fluid.FluidCompat.SIMULATE;

import gregtech.content.block.machine.TankBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTanks;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers.Port;
import gregtech.engine.fluid.PendingFluidTransfers;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.stack.NbtCompat;
import gregtech.platform.Mc;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class TankAutoOutputTests {
    private TankAutoOutputTests() {}

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void machineFluidCoversGateBothDirections(GameTestHelper helper) {
        var level = helper.getLevel();
        var relative = new BlockPos(1, 1, 1);
        var pos = helper.absolutePos(relative);
        var mixer = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        level.setBlockAndUpdate(pos, mixer.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        int inputFace = machine.faceConfig().fluidAutoInput();
        int outputFace = machine.faceConfig().fluidAutoOutput();
        var inputSide = machine.autoIORelativeToAbsolute(inputFace);
        var outputSide = machine.autoIORelativeToAbsolute(outputFace);
        var input = placeDrum(helper, relative.relative(inputSide));
        var output = placeDrum(helper, relative.relative(outputSide));
        var water = new FluidStack(Fluids.WATER, 25);
        input.fill(water, EXECUTE);
        machine.getTanksInput()[0].setFluid(water, 1);
        machine.getTanksOutput()[0].setFluid(water, 25);
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, new FluidStack(Fluids.LAVA, 1), level.registryAccess())
                        && machine.attachCover(inputSide, filter.copy()) && machine.attachCover(outputSide, filter.copy()),
                "Both mixer faces have a lava-only filter");
        var transfer = new MachineAutoIO(machine);
        transfer.inputFluids(level, pos, inputFace);
        transfer.outputFluids(level, pos, outputFace);
        helper.assertTrue(amount(input) == 25 && amount(output) == 0 && machine.getTanksInput()[0].getAmount() == 1
                        && machine.getTanksOutput()[0].getAmount() == 25, "Automatic I/O respects both filters");
        machine.removeCover(inputSide);
        machine.removeCover(outputSide);
        transfer.inputFluids(level, pos, inputFace);
        transfer.outputFluids(level, pos, outputFace);
        helper.assertTrue(amount(input) == 0 && amount(output) == 25 && machine.getTanksInput()[0].getAmount() == 26
                        && machine.getTanksOutput()[0].isEmpty(), "Removing the filters resumes both transfers");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void directOutputRecordsAnUnknownReceiptWithoutReplay(GameTestHelper helper) {
        var level = helper.getLevel();
        var drum = placeDrum(helper, new BlockPos(2, 2, 2));
        var pos = drum.getBlockPos();
        var targetPos = pos.east();
        var state = drum.getBlockState();
        level.setBlockAndUpdate(targetPos, state);
        var failure = new IllegalStateException("Missing receipt after accepting 40 mB");
        var receiver = new TankBlockEntity(targetPos, state) {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                if (action.simulate()) return super.fill(fluid, action);
                super.fill(FluidCompat.copyWithAmount(fluid, 40), action);
                throw failure;
            }
        };
        level.removeBlockEntity(targetPos);
        level.setBlockEntity(receiver);
        helper.assertTrue(drum.fill(new FluidStack(Fluids.WATER, 250), EXECUTE) == 250, "The source starts with 250 mB");
        var source = drum.getFluidTank();
        var target = FluidEndpoint.capture(level, targetPos, Direction.WEST);
        try {
            MachineAutoIO.pushFluid(drum, Direction.EAST, target, source, target.resolve(), new FluidStack(Fluids.WATER, 100));
            helper.fail("The missing receipt must propagate");
        } catch (IllegalStateException actual) {
            helper.assertTrue(actual == failure, "The caller sees the original exception");
        }
        var lookup = level.registryAccess();
        var saved = PendingFluidTransfers.get(level).write(new CompoundTag(), lookup);
        helper.assertTrue(amount(receiver) == 40 && source.getAmount() == 150,
                "The receiver stored 40 mB, but the full 100 mB offer has no receipt");
        level.getDataStorage().set("gt6ce_pending_fluid_transfers", PendingFluidTransfers.load(saved, lookup));
        var later = new FluidTank(250);
        IntSupplier transfer = () -> FluidTransfers.move(level, new Port(pos, Direction.EAST), () -> source,
                new Port(targetPos, Direction.WEST), () -> later, fluid -> true, fluid -> 250, 250, true);
        helper.assertTrue(transfer.getAsInt() == 150 && transfer.getAsInt() == 0 && later.getFluidAmount() == 150,
                "Reloading delivers only the fluid outside the uncertain offer");
        var afterRetry = PendingFluidTransfers.get(level).write(new CompoundTag(), lookup);
        boolean retained = afterRetry.getList("Pending", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .anyMatch(entry -> entry.getCompound("Source").getLong("Pos") == pos.asLong() && entry.getBoolean("Uncertain")
                        && NbtCompat.readFluid(entry.getCompound("Fluid"), lookup).getAmount() == 100);
        helper.assertTrue(retained, "The original 100 mB remain recorded after the new transfer");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void twoAutoOutputDrumsTransferGasWithoutReturningIt(GameTestHelper helper) {
        assertPairTransfer(helper, "Steam", new BlockPos(1, 1, 2), Direction.UP, 125);
        // Neutral-density air follows the downward tie-break, including when the receiver is empty.
        assertPairTransfer(helper, "Air", new BlockPos(3, 2, 2), Direction.DOWN, 0);
        helper.succeed();
    }

    private static void assertPairTransfer(
            GameTestHelper helper, String gas, BlockPos relative, Direction direction, int receiverAmount) {
        var source = placeDrum(helper, relative);
        var receiver = placeDrum(helper, relative.relative(direction));
        fill(helper, source, gas, 500);
        if (receiverAmount > 0) fill(helper, receiver, gas, receiverAmount);
        source.toggleAutoOutput();
        receiver.toggleAutoOutput();

        var level = helper.getLevel();
        var probe = GTFluids.stack(gas, 50);
        for (var side : new Direction[] {Direction.UP, Direction.DOWN}) {
            var port = capability(level, source, side);
            helper.assertTrue(port != null && port.fill(probe, SIMULATE) == 50
                            && port.drain(50, SIMULATE).getAmount() == 50,
                    "the filled gas drum exposes fill and drain on " + side);
        }

        tick(source);
        tick(receiver);
        tick(source);
        helper.assertTrue(amount(source) == 0 && amount(receiver) == 500 + receiverAmount,
                gas + " transfers to the auto-output receiver without returning");
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void oneAutoOutputGasDrumStillSuppliesBothNeighbours(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        var upper = placeDrum(helper, new BlockPos(2, 3, 2));
        var lower = placeDrum(helper, new BlockPos(2, 1, 2));
        int capacity = upper.getTankCapacity(0);
        fill(helper, source, "Steam", 500);
        fill(helper, upper, "Steam", capacity - 100);
        fill(helper, lower, "Steam", capacity - 200);
        source.toggleAutoOutput();
        lower.toggleAutoOutput();

        tick(source);
        helper.assertTrue(amount(upper) == capacity && amount(lower) == capacity - 200 && amount(source) == 400,
                "an auto-output neighbour below does not pull lighter gas into a return path");
        lower.toggleAutoOutput();

        tick(source);
        helper.assertTrue(amount(upper) == capacity && amount(lower) == capacity && amount(source) == 200,
                "both inactive neighbours accept gas up to capacity");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void automaticGasTransferRespectsReceivingCoverAndSeal(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 1, 2));
        var receiver = placeDrum(helper, new BlockPos(2, 2, 2));
        fill(helper, source, "Steam", 500);
        fill(helper, receiver, "Steam", 125);
        source.toggleAutoOutput();
        receiver.toggleAutoOutput();

        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(receiver.attachCover(Direction.DOWN, shutter) && receiver.panels().shuttered(Direction.DOWN),
                "shutter closes the receiving face");
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "closed shutter stops the push");
        receiver.removeCover(Direction.DOWN);

        receiver.toggleSoftHammerState();
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "sealed receiver stops the push");
        receiver.toggleSoftHammerState();

        source.toggleSoftHammerState();
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "sealed source does not push");
        source.toggleSoftHammerState();

        tick(source);
        helper.assertTrue(amount(source) == 0 && amount(receiver) == 625, "opening both drums allows the push");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void liquidAutoOutputKeepsItsDirectionAndCapabilityMask(GameTestHelper helper) {
        var level = helper.getLevel();
        var upper = placeDrum(helper, new BlockPos(2, 3, 2));
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        var lower = placeDrum(helper, new BlockPos(2, 1, 2));
        fill(helper, source, "Water", 500);
//? if >=1.21.1 {
        /*var cache = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, source.getBlockPos(),
                Direction.DOWN);
        helper.assertTrue(cache.getCapability() != null, "the cache sees the open bottom");
*///?}
        source.toggleAutoOutput();
        helper.assertTrue(capability(level, source, Direction.UP) != null
                        && capability(level, source, Direction.DOWN) == null,
                "liquid auto-output closes the bottom capability only");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() == null, "the cache sees the closed bottom");
*///?}
        tick(source);
        helper.assertTrue(amount(upper) == 0 && amount(source) == 0 && amount(lower) == 500,
                "liquid still falls to the lower drum");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() != null, "the cache sees the bottom reopen when empty");
*///?}
        helper.succeed();
    }

    private static TankBlockEntity placeDrum(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(relative);
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        return (TankBlockEntity) level.getBlockEntity(pos);
    }

    private static void fill(GameTestHelper helper, TankBlockEntity drum, String name, int amount) {
        FluidStack fluid = GTFluids.stack(name, amount);
        helper.assertTrue(fluid != null && drum.fill(fluid, EXECUTE) == amount, "drum accepts " + name);
    }

    private static int amount(TankBlockEntity drum) {
        return drum.getFluidInTank(0).getAmount();
    }

    private static void tick(TankBlockEntity drum) {
        var level = drum.getLevel();
        var state = drum.getBlockState();
        var block = (TankBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.TANK.get()).tick(level, drum.getBlockPos(), state, drum);
    }

    private static IFluidHandler capability(ServerLevel level, TankBlockEntity drum, Direction side) {
//? if >=1.21.1 {
        /*return level.getCapability(Capabilities.FluidHandler.BLOCK, drum.getBlockPos(), side);
*///?} else {
        return drum.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
//?}
    }
}

package gregtech.content.blockentity.machine;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.DOWN;
import static net.minecraft.core.Direction.UP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.multiblock.PortChannel;
import gregtech.content.cover.ComponentCoverAccessTestAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.multiblock.OriginalLargeBoilerParameters;
import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.HeatExchangerData;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineAutoIOTestAccess;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.TransferSource;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.multiblock.StructureOutput;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.StructureOutputsTestAccess;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLevelData;
import gregtech.engine.multiblock.tracking.StructureWatchIndex;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.testcompat.TestGameCompat;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StructureOutputSettlementTest {
    private TestController controller;
    private TrackedMultiblock machine;
    private ServerLevel level;
    private BlockPos target;
    private FakePartContext context;
    private MachineTanks tanks;
    private RecordingFluidSink sink;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @BeforeEach
    void configure() {
        level = mock(ServerLevel.class, withSettings().extraInterfaces(StructureLevelData.class));
        when(((StructureLevelData) level).gt$structureData()).thenReturn(new StructureWatchIndex.WorldData());
        target = BlockPos.ZERO.above();
        controller = new TestController(BlockPos.ZERO);
        controller.setLevel(level);
        machine = new FakeTrackedMultiblock(() -> controller);
        context = new FakePartContext(() -> controller);
        tanks = MachineTanks.pair(context, 1000, 1000, stack -> stack.fluid() == Fluids.WATER);
        sink = new RecordingFluidSink();
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.hasChunkAt(target)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(controller);
    }

    private int pushStructure(StructureOutput outlet, int limit, StructureOutputsTestAccess.Access access) {
        return MachineAutoIOTestAccess.pushStructure(
                tanks,
                limit,
                () -> StructureOutputsTestAccess.fluid(machine, outlet, 1, tanks.outputs()[0], limit, access));
    }

    private static StructureOutputsTestAccess.Access fluidAccess(BlockPos pos, Direction side, GTFluidHandler handler) {
        return new StructureOutputsTestAccess.Access() {
            @Override
            public @Nullable GTFluidHandler fluidHandler(Level world, BlockPos at, Direction face) {
                return pos.equals(at) && side == face ? handler : null;
            }
        };
    }

    private static StructureOutputsTestAccess.Access itemAccess(BlockPos pos, Direction side, GTItemHandler handler) {
        return new StructureOutputsTestAccess.Access() {
            @Override
            public @Nullable GTItemHandler itemHandler(Level world, BlockPos at, Direction face) {
                return pos.equals(at) && side == face ? handler : null;
            }
        };
    }

    private static final class TestController extends BlockEntity implements PanelCoverHost {
        private final PanelCoverRuntime panels = new PanelCoverRuntime(this);
        int changedCalls;

        TestController(BlockPos pos) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
        }

        @Override
        public void setChanged() {
            changedCalls++;
        }

        @Override
        public ItemStack getCover(Direction side) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean attachCover(Direction side, ItemStack stack) {
            return false;
        }

        @Override
        public ItemStack removeCover(Direction side) {
            return ItemStack.EMPTY;
        }

        @Override
        public PanelCoverRuntime panels() {
            return panels;
        }
    }

    private static final class FakeTrackedMultiblock implements TrackedMultiblock {
        private final Supplier<BlockEntity> entity;

        FakeTrackedMultiblock(Supplier<BlockEntity> entity) {
            this.entity = entity;
        }

        @Override
        public BlockEntity trackedEntity() {
            return entity.get();
        }

        @Override
        public StructureDefinition structureDefinition() {
            return null;
        }
    }

    private static final class FakePartContext implements PartContext {
        private final Supplier<BlockEntity> owner;
        boolean canRead = true;
        boolean canMutate = true;
        boolean revalidate = true;
        int revalidateCalls;
        Runnable onRevalidate = () -> {};
        RuntimeException revalidateFailure;

        FakePartContext(Supplier<BlockEntity> owner) {
            this.owner = owner;
        }

        @Override
        public BlockEntity owner() {
            return owner.get();
        }

        @Override
        public boolean canRead() {
            return canRead;
        }

        @Override
        public boolean canMutate() {
            return canMutate;
        }

        @Override
        public boolean revalidate() {
            revalidateCalls++;
            onRevalidate.run();
            if (revalidateFailure != null) throw revalidateFailure;
            return revalidate;
        }

        @Override
        public boolean removed() {
            return owner.get().isRemoved();
        }

        @Override
        public void batch(Runnable operation) {
            if (canMutate) operation.run();
        }

        @Override
        public void changed(Change change) {}

        @Override
        public void invalidatePorts() {}
    }

    private static class RecordingFluidSink implements GTFluidHandler {
        int simulatedFills;
        int executedFills;
        ToIntBiFunction<FluidAmount, FluidAction> onFill = (resource, action) -> 0;

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return 1000;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return true;
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (action == SIMULATE) simulatedFills++;
            else executedFills++;
            return onFill.applyAsInt(resource, action);
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return FluidAmount.EMPTY;
        }
    }

    private static final class RebindingFluidSink extends RecordingFluidSink implements TransferSource.Fluids {
        Object owner = new Object();

        @Override
        public Object transferOwner() {
            return owner;
        }
    }

    private static final class RebindingItemReceiver implements TransferSource.Items {
        Object owner = new Object();
        final List<Integer> executedSlots = new ArrayList<>();

        @Override
        public Object transferOwner() {
            return owner;
        }

        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (simulate) return ItemStack.EMPTY;
            executedSlots.add(slot);
            if (slot == 0) {
                owner = new Object();
                return stack.copyWithCount(3);
            }
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return true;
        }
    }

    private static final class TestEnergyReceiver extends BlockEntity implements EnergyBlock {
        private final Direction expectedSide;
        private final LongSupplier onInject;

        TestEnergyReceiver(BlockPos pos, Direction expectedSide, LongSupplier onInject) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
            this.expectedSide = expectedSide;
            this.onInject = onInject;
        }

        @Override
        public boolean isEnergyType(EnergyType energy, @Nullable Direction side, boolean emitting) {
            return !emitting && energy == EU;
        }

        @Override
        public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            return List.of(EU);
        }

        @Override
        public long getEnergyDemanded(EnergyType energy, @Nullable Direction side, long size) {
            return energy == EU ? 2L : 0L;
        }

        @Override
        public long getEnergyOffered(EnergyType energy, @Nullable Direction side, long size) {
            return 0L;
        }

        @Override
        public long getEnergySizeInputRecommended(EnergyType energy, @Nullable Direction side) {
            return 32L;
        }

        @Override
        public long getEnergySizeOutputRecommended(EnergyType energy, @Nullable Direction side) {
            return 0L;
        }

        @Override
        public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
            return type == EU && side == expectedSide && size == 32L && execute ? onInject.getAsLong() : 0L;
        }
    }

    @Test
    void thermalShellsRetainTheirPortableSettingsButNotLiveContents() {
        var boiler = new OriginalLargeBoilerControllerBlockEntity(
                BlockEntityType.BEACON,
                BlockPos.ZERO,
                Blocks.BEACON.defaultBlockState(),
                OriginalLargeBoilerParameters.all().get(0));
        var exchanger = new LargeHeatExchangerControllerBlockEntity(
                BlockEntityType.BEACON, BlockPos.ZERO, Blocks.BEACON.defaultBlockState());
        var boilerData = boiler.saveItemConfig();
        assertEquals(Set.of("gt.efficiency"), boilerData.getAllKeys());
        assertEquals(10_000, boilerData.getInt("gt.efficiency"));

        var expected = new CompoundTag();
        HeatExchangerData.save(expected, HeatExchangerRules.DEFAULTS);
        var actual = new CompoundTag();
        exchanger.saveItemConfig(actual);
        assertEquals(expected, actual);
        assertFalse(actual.contains("gt.hot"));
        assertFalse(actual.contains("gt.cold"));
        assertFalse(actual.contains("gt.energy"));
    }

    @Test
    void layoutValidationCanCountUnformedTanksButNeverUseThem() {
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var generator = MachineTanks.singleInput(context, 500, 2, 2000, stack -> true);
        generator.inputs()[0].setFluid(water);
        var port = generator.port(-1, true, true, () -> false);
        var steam = tanks.port(1, false, true, () -> false);
        tanks.outputs()[0].setFluid(water);
        controller.setLevel(null);
        context.canRead = false;
        context.canMutate = false;
        assertEquals(3, port.getTanks());
        assertEquals(1, steam.getTanks());
        assertEquals(500, port.getTankCapacity(0));
        assertEquals(2000, port.getTankCapacity(2));
        assertEquals(0, port.fill(water, EXECUTE));

        // NeoForge can compile a controller layout after setLevel but before its first onLoad.
        controller.setLevel(level);
        assertEquals(3, port.declaredTanks());
        assertEquals(1, steam.declaredTanks());
        assertEquals(0, steam.getTanks());
        assertTrue(steam.getFluidInTank(0).isEmpty());
        assertTrue(steam.drain(500, SIMULATE).isEmpty());
        assertEquals(0, port.fill(water, EXECUTE));

        context.canRead = true;
        context.canMutate = true;
        assertEquals(1, steam.getTanks());
        assertTrue(steam.drain(500, EXECUTE).isEmpty());
        assertEquals(water, tanks.outputs()[0].getFluid());
        assertEquals(500, generator.port().getTankCapacity(0));
        assertEquals(1000, generator.port().getFluidAmountLong(0));
        assertEquals(0, generator.port().fill(water, EXECUTE));
    }

    @Test
    void retainedFluidPortsDistinguishProbesFromCommits() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var generator = MachineTanks.singleInput(context, 1000, 0, 1000, water::sameFluid);
        generator.inputs()[0].setFluid(water);
        tanks.outputs()[0].setFluid(water);
        var pipe = tanks.port();
        var inlet = tanks.inputPort();
        assertEquals(1, inlet.getTanks());
        assertEquals(0, inlet.fill(FluidAmount.of(Fluids.LAVA, 500), SIMULATE));
        assertTrue(inlet.drain(500, SIMULATE).isEmpty());
        var tap = tanks.tool(false);
        context.canMutate = false;
        assertEquals(500, generator.tool(true).fill(water, SIMULATE));
        assertEquals(500, generator.tool(false).drain(500, SIMULATE).amountInt());
        assertEquals(500, pipe.fill(water, SIMULATE));
        assertEquals(500, inlet.fill(water, SIMULATE));
        assertEquals(500, tap.drain(water, SIMULATE).amountInt());
        assertEquals(0, context.revalidateCalls);

        context.canMutate = true;
        context.revalidate = false;
        assertEquals(0, generator.tool(true).fill(water, EXECUTE));
        assertTrue(generator.tool(false).drain(water, EXECUTE).isEmpty());
        assertEquals(0, pipe.fill(water, EXECUTE));
        assertEquals(0, inlet.fill(water, EXECUTE));
        assertTrue(tap.drain(500, EXECUTE).isEmpty());

        context.canRead = false;
        context.canMutate = false;
        assertEquals(0, generator.tool(true).fill(water, SIMULATE));
        assertTrue(generator.tool(false).drain(500, SIMULATE).isEmpty());
        assertEquals(0, pipe.getTanks());
        assertEquals(0, inlet.getTanks());
        assertEquals(0, tap.getTankCapacityLong(0));
        assertTrue(tap.getFluidInTank(0).isEmpty());
        assertTrue(pipe.drain(500, SIMULATE).isEmpty());
    }

    @Test
    void simulationThatDetachesTheSourcePreventsCommit() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        sink.onFill = (resource, action) -> {
            if (action == SIMULATE) {
                context.revalidate = false;
                return 500;
            }
            return 0;
        };
        tanks.pushUpTo(target, 500, () -> sink, () -> true);
        assertEquals(1, sink.simulatedFills);
        assertEquals(0, sink.executedFills);
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @Test
    void processPlungerWaitsForTheReceiptThenEmptiesOneWholeTankOutputFirst() {
        var storage = MachineTanks.pair(context, 1000, Long.MAX_VALUE, fluid -> true);
        long amount = 3_000_000_000L;
        storage.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, amount));
        storage.inputs()[0].setFluid(FluidAmount.of(Fluids.LAVA, 500));
        sink.onFill = (resource, action) -> {
            if (action == EXECUTE) {
                assertEquals(0, storage.purgeProcessTank());
                return 125;
            }
            return 0;
        };
        storage.pushOutput(sink);
        assertEquals(amount - 125, storage.outputs()[0].getAmount());
        context.revalidate = false;
        assertEquals(0, storage.purgeProcessTank());
        context.revalidate = true;
        assertEquals(amount - 125, storage.purgeProcessTank());
        assertTrue(storage.outputs()[0].isEmpty());
        assertEquals(500, storage.inputs()[0].getAmount());
        assertEquals(500, storage.purgeProcessTank());
        assertEquals(0, storage.purgeProcessTank());
    }

    @Test
    void aStaleDirectExhaustCannotOfferItsContents() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        context.revalidate = false;
        tanks.pushOutput(sink);
        assertEquals(0, sink.simulatedFills);
        assertEquals(0, sink.executedFills);
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @Test
    void aThrowingInvalidationListenerCannotUndoTheReceiversReceipt() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        var failure = new IllegalStateException("invalidation");
        sink.onFill = (resource, action) -> {
            if (action == EXECUTE) {
                context.revalidateFailure = failure;
                return 325;
            }
            return 0;
        };
        assertSame(failure, assertThrows(IllegalStateException.class, () -> tanks.pushOutput(sink)));
        assertEquals(675, tanks.outputs()[0].getAmount());
    }

    @Test
    void aCommitThatDetachesTheSourceStillSettlesTheReceipt() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        var events = new ArrayList<String>();
        context.onRevalidate = () -> events.add("revalidate");
        sink.onFill = (resource, action) -> {
            if (action == EXECUTE) {
                events.add("fill");
                context.revalidate = false;
                return 325;
            }
            return 0;
        };
        tanks.pushOutput(sink);
        assertEquals(List.of("revalidate", "revalidate", "fill", "revalidate"), events);
        assertEquals(675, tanks.outputs()[0].getAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 501})
    void aReceiverCannotSettleMoreThanOffered(int invalid) {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        var simResults = new ArrayDeque<>(List.of(invalid, 500));
        sink.onFill = (resource, action) -> action == SIMULATE ? simResults.remove() : invalid;
        assertThrows(IllegalStateException.class, () -> tanks.pushUpTo(target, 500, () -> sink, () -> true));
        assertThrows(IllegalStateException.class, () -> tanks.pushUpTo(target, 500, () -> sink, () -> true));
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 375, 1000})
    void structureFluidReceiptExcludesAllRetainedOutputViews(int accepted) {
        var pipe = tanks.port();
        var inlet = tanks.inputPort();
        assertEquals(1, inlet.getTanks());
        assertEquals(0, inlet.fill(FluidAmount.of(Fluids.LAVA, 500), SIMULATE));
        assertTrue(inlet.drain(500, SIMULATE).isEmpty());
        var tap = tanks.tool(false);
        var single = tanks.outputPort();
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var access = fluidAccess(target, DOWN, sink);
        var received = new AtomicInteger();
        sink.onFill = (resource, action) -> {
            assertEquals(water, resource);
            assertTrue(pipe.drain(1000, EXECUTE).isEmpty());
            assertTrue(tap.drain(water, EXECUTE).isEmpty());
            assertTrue(single.drain(1000, SIMULATE).isEmpty());
            assertEquals(0, pushStructure(outlet, 1000, access));
            if (action == SIMULATE) return 1000;
            received.addAndGet(accepted);
            return accepted;
        };
        assertEquals(accepted, pushStructure(outlet, 1000, access));
        assertEquals(accepted, received.get());
        assertEquals(1000, received.get() + tanks.outputs()[0].getAmount());
        assertEquals(1000 - accepted, tap.drain(1000, EXECUTE).amountInt());
    }

    @Test
    void coveredAmountDrainFindsTheFirstPermittedOutputAndPreservesItsMetadata() {
        var storage = new MachineTanks(1, 2, 1000, 1000, fluid -> true, () -> {});
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        var water = TestGameCompat.taggedWater("output");
        storage.inputs()[0].setFluid(TestGameCompat.taggedWater("input"));
        storage.outputs()[0].setFluid(lava);
        storage.outputs()[1].setFluid(water);
        var pipe = ComponentCoverAccessTestAccess.fluids(
                controller, UP, storage.port(), fluid -> fluid.fluid() == Fluids.WATER);
        assertEquals(water.withAmount(125), pipe.drain(125, SIMULATE));
        assertEquals(water.withAmount(125), pipe.drain(125, EXECUTE));
        assertEquals(500, storage.inputs()[0].getAmount());
        assertEquals(lava, storage.outputs()[0].getFluid());
        assertEquals(water.withAmount(375), storage.outputs()[1].getFluid());
    }

    @Test
    void aFilterClosingDuringSimulationBlocksTheRealFluidTransfer() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        Queue<Boolean> permits = new ArrayDeque<>(List.of(true, false));
        sink.onFill = (resource, action) -> action == SIMULATE && water.equals(resource) ? 1000 : 0;
        var access = new StructureOutputsTestAccess.Access() {
            @Override
            public @Nullable GTFluidHandler fluidHandler(Level world, BlockPos pos, Direction side) {
                return target.equals(pos) && DOWN == side ? sink : null;
            }

            @Override
            public boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount fluid) {
                return ComponentCoverAccessTestAccess.allowsFluid(
                        host, side, fluid, false, stack -> Boolean.TRUE.equals(permits.poll()));
            }
        };
        assertEquals(0, pushStructure(outlet, 1000, access));
        assertEquals(1, sink.simulatedFills);
        assertEquals(0, sink.executedFills);
        assertEquals(water, tanks.outputs()[0].getFluid());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aClosedItemOutletOnlyOwesDeliveriesBeforeTheFilterChanged(boolean closeDuringSimulation) {
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, target, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = new GTItemStackHandler(2) {
            boolean closed;

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate == closeDuringSimulation) closed = true;
                if (simulate) return ItemStack.EMPTY;
                super.insertItem(slot, stack.copyWithCount(2), false);
                return stack.copyWithCount(stack.getCount() - 2);
            }
        };
        var access = new StructureOutputsTestAccess.Access() {
            @Override
            public @Nullable GTItemHandler itemHandler(Level world, BlockPos pos, Direction side) {
                return target.equals(pos) && DOWN == side ? receiver : null;
            }

            @Override
            public boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack) {
                return ComponentCoverAccessTestAccess.allowsItem(host, side, stack, false, item -> !receiver.closed);
            }

            @Override
            public GTItemHandler wrapItems(PanelCoverHost host, Direction side, GTItemHandler source) {
                return ComponentCoverAccessTestAccess.items(host, side, source, item -> !receiver.closed);
            }
        };
        int sent = StructureOutputsTestAccess.items(machine, outlet, stock, 0, access);
        assertTrue(receiver.closed);
        assertEquals(closeDuringSimulation ? 0 : 2, sent);
        assertEquals(sent, receiver.getStackInSlot(0).getCount());
        assertTrue(receiver.getStackInSlot(1).isEmpty());
        assertEquals(5 - sent, stock.getStackInSlot(0).getCount());
    }

    @Test
    void changingTheReceivingControllerAfterAPartialInsertStopsTheRemainingSlots() {
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, target, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = new RebindingItemReceiver();
        assertEquals(
                2, StructureOutputsTestAccess.items(machine, outlet, stock, 0, itemAccess(target, DOWN, receiver)));
        assertEquals(List.of(0), receiver.executedSlots);
        assertEquals(3, stock.getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aReboundFluidReceiverCannotInheritTheOriginalQuote(boolean structure) {
        var receiver = new RebindingFluidSink();
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        receiver.onFill = (resource, action) -> {
            if (action == SIMULATE && water.equals(resource)) {
                receiver.owner = new Object();
                return 500;
            }
            return 0;
        };
        if (structure) {
            var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
            assertEquals(0, pushStructure(outlet, 500, fluidAccess(target, DOWN, receiver)));
        } else {
            tanks.pushUpTo(target, 500, () -> receiver, () -> true);
        }
        assertEquals(1, receiver.simulatedFills);
        assertEquals(0, receiver.executedFills);
        assertEquals(water, tanks.outputs()[0].getFluid());
    }

    @Test
    void replacingTheOutletDuringAPartialInsertStopsTheRemainingSlots() {
        var face = BlockPos.ZERO.east();
        var destination = face.above();
        when(level.hasChunkAt(face)).thenReturn(true);
        when(level.hasChunkAt(destination)).thenReturn(true);
        when(level.getBlockEntity(face)).thenReturn(new TestController(face));
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, destination, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = new GTItemStackHandler(2) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate || slot != 0) return super.insertItem(slot, stack, simulate);
                when(level.getBlockEntity(face)).thenReturn(new TestController(face));
                super.insertItem(slot, stack.copyWithCount(2), false);
                return stack.copyWithCount(stack.getCount() - 2);
            }
        };
        assertEquals(
                2,
                StructureOutputsTestAccess.items(machine, outlet, stock, 0, itemAccess(destination, DOWN, receiver)));
        assertEquals(2, receiver.getStackInSlot(0).getCount());
        assertTrue(receiver.getStackInSlot(1).isEmpty());
        assertEquals(3, stock.getStackInSlot(0).getCount());
    }

    @Test
    void aWallMustStopEmittingWhenTheFirstReceiverSilentlyReplacesTheController() {
        var face = BlockPos.ZERO.east();
        var wall = new MultiblockPortBlockEntity(BlockEntityType.BEACON, face, Blocks.BEACON.defaultBlockState()) {
            @Override
            public boolean isBoundTo(BlockPos owner) {
                return BlockPos.ZERO.equals(owner);
            }

            @Override
            public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
                return type == EU && (side == DOWN || side == UP) && !theoretical;
            }
        };
        when(level.hasChunkAt(face)).thenReturn(true);
        when(level.getBlockEntity(face)).thenReturn(wall);
        for (var side : List.of(DOWN, UP)) {
            var destination = face.relative(side);
            var receiver = new TestEnergyReceiver(destination, side.getOpposite(), () -> {
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
                return 1L;
            });
            when(level.hasChunkAt(destination)).thenReturn(true);
            when(level.getBlockEntity(destination)).thenReturn(receiver);
        }
        assertEquals(1, StructureOutputsTestAccess.emitEnergy(machine, List.of(face), EU, 32, 2));
    }

    @Test
    void aRemovedControllerSettlesTheFluidReceiptWithoutMarkingTheReplacementDirty() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        sink.onFill = (resource, action) -> {
            if (!water.equals(resource)) return 0;
            if (action == SIMULATE) return 1000;
            controller.setRemoved();
            return 375;
        };
        assertEquals(375, pushStructure(outlet, 1000, fluidAccess(target, DOWN, sink)));
        assertEquals(625, tanks.outputs()[0].getAmount());
        assertEquals(0, controller.changedCalls);
    }

    @Test
    void aFailingFluidReceiverDoesNotStrandTheLock() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var pipe = tanks.port();
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        sink.onFill = (resource, action) -> {
            if (action == SIMULATE) return 600;
            throw new IllegalStateException("receiver");
        };
        assertThrows(IllegalStateException.class, () -> pushStructure(outlet, 1000, fluidAccess(target, DOWN, sink)));
        assertEquals(1000, pipe.drain(1000, EXECUTE).amountInt());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 3, 5})
    void removingADrillDuringDeliveryOnlyDropsTheUnacceptedStock(int accepted) {
        var dropped = new AtomicInteger();
        var receiverRef = new GTItemHandler[1];
        var stockRef = new BedrockDrillControllerBlockEntity.Output[1];
        var stock = new BedrockDrillControllerBlockEntity.Output(
                machine,
                output -> StructureOutputsTestAccess.items(
                        machine,
                        OriginalMultiblockOutputRules.DRILL_ITEMS,
                        output,
                        0,
                        itemAccess(target, DOWN, receiverRef[0])),
                output -> {
                    for (var stack : BlockContents.take(output)) {
                        if (!stack.isEmpty()) dropped.addAndGet(stack.getCount());
                    }
                });
        stockRef[0] = stock;
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var port = stock.port(context);
        var held = port.view(null);
        var receiver = new GTItemStackHandler(1) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                assertSame(held, port.view(null));
                assertTrue(held.extractItem(0, 5, false).isEmpty());
                if (simulate) return ItemStack.EMPTY;
                super.insertItem(slot, stack.copyWithCount(accepted), false);
                stockRef[0].drop();
                controller.setRemoved();
                assertEquals(0, dropped.get());
                return stack.copyWithCount(stack.getCount() - accepted);
            }
        };
        receiverRef[0] = receiver;
        stock.push();
        assertTrue(stock.getStackInSlot(0).isEmpty());
        assertEquals(5 - accepted, dropped.get());
        stock.drop();
        int received = receiver.getStackInSlot(0).getCount();
        assertEquals(accepted, received);
        assertEquals(5, received + dropped.get() + stock.getStackInSlot(0).getCount());
        assertEquals(5 - accepted, dropped.get());
    }
}

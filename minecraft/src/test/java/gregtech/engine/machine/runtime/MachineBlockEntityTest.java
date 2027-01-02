package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.api.sensor.ProgressSensorSource;
import gregtech.content.block.machine.FuelGeneratorBlockTestAccess;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.sensor.ProgressSources;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Native callbacks on an actual flat host, with a mocked world. */
class MachineBlockEntityTest {
    private static class Host extends MachineBlockEntity {
        Runnable onRead = () -> {};
        Runnable onInvalidate = () -> {};

        Host() {
            this(StateFormat.FLAT);
        }

        Host(StateFormat format) {
            super(BlockEntityType.BEACON, BlockPos.ZERO, Blocks.BEACON.defaultBlockState(), format);
            var handler = new FluidTankGT(1000);
            exposeFluids(side -> handler);
        }

        @Override
        protected void invalidateMachinePorts() {
            onInvalidate.run();
            super.invalidateMachinePorts();
        }

        @Override
        protected void readMachine(CompoundTag tag, HolderLookup.Provider lookup) {
            onRead.run();
        }

        PartContext partContext() {
            return context;
        }

        void reload() {
            loadData(new CompoundTag(), null);
        }

        void reloadWithAttachments() {
            loadDataAndAttachments(new CompoundTag(), null);
        }

        <T> void bind(ProtocolSlot<T> slot, SidedPort<T> route) {
            expose(slot, route);
        }

        void installItems(GTItemHandler view) {
            exposeAlreadyGuardedItems(side -> view);
        }

        GTItemHandler items() {
            return getItemCapability(null);
        }
    }

    private static final class PortOwnerHost extends Host implements MultiblockPortOwner {
        boolean formed = true;

        @Override
        public boolean isStructureOk() {
            return formed;
        }

        @Override
        public @Nullable GTFluidHandler portFluids(MultiblockLayout.Role role) {
            return null;
        }
    }

    private static final class ClientController extends Host implements TrackedMultiblock {
        ClientController() {
            super(StateFormat.FLAT_LOCAL);
        }

        void receive(CompoundTag tag) {
            readUpdateTag(tag, null);
        }
    }

    private static final class RecordingFluidTool implements GTFluidHandler {
        private final FluidAmount drained;
        int executeDrains;

        RecordingFluidTool(FluidAmount drained) {
            this.drained = drained;
        }

        @Override
        public int getTanks() {
            return 3;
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
            return 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            if (action == FluidAction.EXECUTE && maxDrain == 100) {
                executeDrains++;
                return drained;
            }
            return FluidAmount.EMPTY;
        }
    }

    private static final class StubMachineControl implements MachineControl {
        private final long progress;
        private boolean enabled = true;

        StubMachineControl(long progress) {
            this.progress = progress;
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public boolean supportsProgress() {
            return true;
        }

        @Override
        public boolean enabled() {
            return enabled;
        }

        @Override
        public boolean setEnabled(boolean value) {
            enabled = value;
            return true;
        }

        @Override
        public boolean running() {
            return false;
        }

        @Override
        public boolean active() {
            return false;
        }

        @Override
        public long progress() {
            return progress;
        }

        @Override
        public long progressMax() {
            return 100L;
        }
    }

    private static final class TestControlProvider extends BlockEntity implements MachineControl.Provider {
        private final MachineControl control;

        TestControlProvider(MachineControl control) {
            super(BlockEntityType.BEACON, BlockPos.ZERO, Blocks.BEACON.defaultBlockState());
            this.control = control;
        }

        @Override
        public @Nullable MachineControl machineControl(Direction side) {
            return side == Direction.NORTH ? control : null;
        }
    }

    private static final class TestEnergyReceiver extends BlockEntity implements EnergyBlock {
        private final LongSupplier onInject;

        TestEnergyReceiver(BlockPos pos, LongSupplier onInject) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
            this.onInject = onInject;
        }

        @Override
        public boolean isEnergyType(EnergyType energy, @Nullable Direction side, boolean emitting) {
            return !emitting && energy == EnergyType.EU;
        }

        @Override
        public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            return List.of(EnergyType.EU);
        }

        @Override
        public long getEnergyDemanded(EnergyType energy, @Nullable Direction side, long size) {
            return energy == EnergyType.EU ? 2L : 0L;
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
            return type == EnergyType.EU && side == Direction.DOWN && size == 32 && amount == 2 && execute
                    ? onInject.getAsLong()
                    : 0L;
        }
    }

    private static final class DummyBlockEntity extends BlockEntity {
        DummyBlockEntity(BlockPos pos) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
        }
    }

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static void attach(Host machine) {
        machine.seal();
        var level = RecordingRuntime.serverLevel();
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.setLevel(level);
        machine.onLoad();
    }

    @Test
    void aFormedWallResolvesTheControllerToolSlotAgainOnEachCall() {
        var host = new PortOwnerHost();
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        var water = FluidAmount.of(Fluids.WATER, 100);
        var tool = new RecordingFluidTool(water);
        host.bind(ProtocolSlot.FLUID_TOOL, side -> side == Direction.NORTH ? (face, filling) -> tool : null);
        attach(host);
        var wall =
                new MultiblockPortBlockEntity(
                        BlockEntityType.BEACON, BlockPos.ZERO.east(), Blocks.BEACON.defaultBlockState()) {
                    @Override
                    protected BlockPos controllerPos() {
                        return BlockPos.ZERO;
                    }

                    @Override
                    protected @Nullable GTFluidHandler fallbackFluidToolHandler(Direction side) {
                        return null;
                    }
                };
        wall.seal();
        var level = host.getLevel();
        when(level.hasChunkAt(wall.getBlockPos())).thenReturn(true);
        when(level.getBlockEntity(wall.getBlockPos())).thenReturn(wall);
        wall.setLevel(level);
        var tap = wall.fluidToolHandler(Direction.NORTH, false);
        assertEquals(3, tap.getTanks());
        assertEquals(0, wall.fluidToolHandler(Direction.SOUTH, false).getTanks());
        host.formed = false;
        assertEquals(0, tap.getTanks());
        host.formed = true;
        assertEquals(water, tap.drain(100, execute));
        when(level.getBlockEntity(wall.getBlockPos())).thenReturn(host);
        assertTrue(tap.drain(100, execute).isEmpty());
        assertEquals(1, tool.executeDrains);
        assertEquals(0, tap.getTanks());
    }

    @Test
    void directControlsAndProgressSlotsRespectTheRequestedFace() {
        var host = new HostWithControl();
        var control = host.control;
        ProgressSensorSource progress = new ProgressSensorSource() {
            @Override
            public long progressValue(BlockFace side) {
                return side == BlockFace.NORTH ? 5L : 0L;
            }

            @Override
            public long progressMaximum(BlockFace side) {
                return 100L;
            }
        };
        host.bind(ProtocolSlot.PROGRESS, side -> side == Direction.NORTH ? progress : null);
        CompressionSensorSource pressure = new CompressionSensorSource() {
            @Override
            public long gibblValue(BlockFace side) {
                return 0L;
            }

            @Override
            public long gibblMaximum(BlockFace side) {
                return 0L;
            }
        };
        host.bind(ProtocolSlot.COMPRESSION, side -> side == Direction.SOUTH ? pressure : null);
        assertThrows(IllegalStateException.class, () -> host.bind(ProtocolSlot.PROGRESS, side -> null));
        attach(host);
        assertThrows(IllegalStateException.class, () -> host.bind(ProtocolSlot.WEIGHT, side -> null));
        assertSame(control, MachineControl.find(host, Direction.SOUTH));
        assertNull(MachineControl.find(host, Direction.NORTH));
        assertEquals(5, ProgressSources.find(host, Direction.NORTH).value());
        assertEquals(12, ProgressSources.find(host, Direction.SOUTH).value());
        assertNull(ProgressSources.find(host, null));
        assertSame(pressure, ProtocolSlot.COMPRESSION.find(host, Direction.SOUTH));
        assertNull(ProtocolSlot.COMPRESSION.find(host, Direction.NORTH));
        assertNull(ProtocolSlot.COMPRESSION.find(host, null));
        host.onChunkUnloaded();
        assertNull(ProgressSources.find(host, Direction.NORTH));
        host.onLoad();
        assertSame(progress, ProtocolSlot.PROGRESS.find(host, Direction.NORTH));
        host.replaced();
        assertNull(ProtocolSlot.PROGRESS.find(host, Direction.NORTH));
    }

    private static final class HostWithControl extends Host implements MachineControl.Provider {
        final MachineControl control = new StubMachineControl(12L);

        @Override
        public MachineControl machineControl(Direction side) {
            return side == Direction.SOUTH ? control : null;
        }
    }

    @Test
    void localControllersApplyTheFormationMirrorWithoutReloadingTheSave() {
        var tag = new CompoundTag();
        tag.putBoolean(ClientFormedSync.KEY, true);
        var client = new ClientController();
        client.onRead = () -> {
            throw new AssertionError("Partial update read as a save");
        };
        client.receive(tag);
        assertTrue(ClientFormedSync.get(client));
        tag.putBoolean(ClientFormedSync.KEY, false);
        client.receive(tag);
        assertFalse(ClientFormedSync.get(client));
        assertNull(new LocalHost().getUpdatePacket());
    }

    private static final class LocalHost extends Host {
        LocalHost() {
            super(StateFormat.FLAT_LOCAL);
        }
    }

    @Test
    void nativeRemovalRejectsLateSaveLoads() {
        var host = new Host();
        attach(host);
        host.setRemoved();
        assertThrows(IllegalStateException.class, host::reload);
    }

    @Test
    void aMissingChunkClosesHeldAndFreshPortsUntilTheLoaderResumesTheMachine() {
        var host = new Host();
        attach(host);
        var level = host.getLevel();
        var pipe = host.resolveGTFluidCapability(Direction.UP);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(false);
        assertFalse(host.revalidateAfterCallback());
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        assertEquals(0, pipe.getTanks());
        assertNull(host.resolveGTFluidCapability(Direction.UP));
        host.onLoad();
        assertEquals(1, pipe.getTanks());
    }

    @Test
    void receiverReplacementRevokesTheEmitterButKeepsTheAcceptedReceipt() {
        var host = new Host();
        attach(host);
        var level = host.getLevel();
        var replacement = new DummyBlockEntity(BlockPos.ZERO);
        var receiver = new TestEnergyReceiver(BlockPos.ZERO.above(), () -> {
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
            return 1L;
        });
        when(level.hasChunkAt(BlockPos.ZERO.above())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.above())).thenReturn(receiver);
        assertEquals(1, EnergyTransfer.emitEnergyToSide(EnergyType.EU, Direction.UP, 32, 2, host));
        assertFalse(host.partContext().canMutate());
    }

    @Test
    void nativeIdleFleetAndCachedReadsDoNotWalkTheChunkMap() {
        for (int i = 0; i < 256; i++) {
            var machine = new Host();
            attach(machine);
            var level = machine.getLevel();
            var pipe = machine.resolveGTFluidCapability(Direction.UP);
            var chunkLookups = new AtomicInteger();
            when(level.hasChunkAt(BlockPos.ZERO)).thenAnswer(call -> {
                chunkLookups.incrementAndGet();
                return true;
            });
            when(level.getBlockEntity(BlockPos.ZERO)).thenAnswer(call -> {
                chunkLookups.incrementAndGet();
                return machine;
            });
            for (int tick = 0; tick < 4; tick++) {
                MachineBlockEntity.serverTick(level, BlockPos.ZERO, machine.getBlockState(), machine);
                assertTrue(machine.permitsTransfer(false));
                assertTrue(machine.partContext().canMutate());
                assertSame(pipe, machine.resolveGTFluidCapability(Direction.UP));
                assertEquals(1, pipe.getTanks());
            }
            assertEquals(0, chunkLookups.get());
        }
    }

    @Test
    void addonControlsNeedOnlyThePublicProviderAndAreNotFoundAfterRemoval() {
        var control = new StubMachineControl(0L);
        var entity = new TestControlProvider(control);
        assertSame(control, MachineControl.find(entity, Direction.NORTH));
        assertNull(MachineControl.find(entity, Direction.SOUTH));
        entity.setRemoved();
        assertNull(MachineControl.find(entity, Direction.NORTH));
    }

    @Test
    void flatHostsPublishGuardedViewsDirectlyAndFreezeRoutesAtSeal() {
        var host = new Host();
        var view = new GTItemStackHandler(1);
        host.installItems(view);
        attach(host);
        assertSame(view, host.items());
        assertThrows(IllegalStateException.class, () -> host.installItems(view));
        host.onChunkUnloaded();
        assertNull(host.items());
    }

    @Test
    void failedFlatReloadKeepsHeldViewsClosedUntilACompleteRead() {
        var machine = new Host();
        attach(machine);
        var context = machine.partContext();
        var pipe = machine.resolveGTFluidCapability(null);
        assertTrue(context.canMutate());
        assertEquals(1, pipe.getTanks());
        var failure = new IllegalArgumentException("decode");
        machine.onRead = () -> {
            assertFalse(machine.permitsTransfer(true));
            assertFalse(context.canRead());
            assertFalse(context.canMutate());
            assertEquals(0, pipe.getTanks());
            assertNull(machine.resolveGTFluidCapability(null));
            assertThrows(IllegalStateException.class, machine::reload);
            assertThrows(IllegalStateException.class, machine::reloadWithAttachments);
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, machine::reload));
        assertSame(failure, assertThrows(IllegalArgumentException.class, machine::reloadWithAttachments));
        assertFalse(context.canMutate());
        assertEquals(0, pipe.getTanks());
        assertNull(machine.resolveGTFluidCapability(null));
        machine.onRead = () -> assertFalse(context.canMutate());
        machine.reload();
        assertTrue(context.canMutate());
        assertEquals(1, pipe.getTanks());
        assertSame(pipe, machine.resolveGTFluidCapability(null));
    }

    @Test
    void aThrowingCapabilityListenerCannotSkipNativeRemoval() {
        var machine = new Host();
        attach(machine);
        var failure = new IllegalArgumentException("listener");
        machine.onInvalidate = () -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, machine::setRemoved));
        assertTrue(machine.isRemoved());
        assertFalse(machine.partContext().canRead());
    }

    @Test
    void recipeBlockFinishesReplacementAndPreservesTheFirstFailure() {
        var machine = mock(BasicMachineBlockEntity.class);
        var control = new StubMachineControl(0L);
        control.setEnabled(false);
        when(machine.machineControl(null)).thenReturn(control);
        var level = mock(Level.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        var block = Blocks.STONE;
        var listener = new IllegalArgumentException("listener");
        var drop = new IllegalStateException("drop");
        var removal = new IllegalStateException("remove");
        doAnswer(call -> {
                    assertTrue(control.enabled(), "Release adjacent sources before closing the ports");
                    throw listener;
                })
                .when(machine)
                .replaced();
        doThrow(drop).when(machine).dropContents();
        var signals = new AtomicInteger();
        doAnswer(call -> {
                    signals.incrementAndGet();
                    return null;
                })
                .when(level)
                .updateNeighbourForOutputSignal(BlockPos.ZERO, block);

        var failure = assertThrows(
                IllegalArgumentException.class,
                () -> FuelGeneratorBlockTestAccess.removeBasicMachine(
                        block.defaultBlockState(), level, BlockPos.ZERO, Blocks.AIR.defaultBlockState(), block, () -> {
                            throw removal;
                        }));
        assertSame(listener, failure);
        assertEquals(2, failure.getSuppressed().length);
        assertSame(drop, failure.getSuppressed()[0]);
        assertSame(removal, failure.getSuppressed()[1]);
        assertEquals(1, signals.get(), "An exception must not skip comparator updates");
    }

    @Test
    void fuelBlockStillRemovesItsEntityWhenReplacementThrows() {
        var generator = mock(FuelGeneratorBlockEntity.class);
        var level = mock(Level.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(generator);
        var listener = new IllegalArgumentException("listener");
        doThrow(listener).when(generator).replaced();
        var removals = new AtomicInteger();
        assertSame(
                listener,
                assertThrows(
                        IllegalArgumentException.class,
                        () -> FuelGeneratorBlockTestAccess.removeFuelGenerator(
                                Blocks.STONE.defaultBlockState(),
                                level,
                                BlockPos.ZERO,
                                Blocks.AIR.defaultBlockState(),
                                removals::incrementAndGet)));
        assertEquals(1, removals.get());
    }
}

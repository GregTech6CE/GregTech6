package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.api.sensor.ProgressSensorSource;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.cover.CoverDrops;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLevelData;
import gregtech.engine.multiblock.tracking.StructureScheduler;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.StructureWatchIndex;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.sensor.ProgressSources;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Native callbacks on an actual flat host, with a mocked world. */
class MachineBlockEntityTest {
    private static class Host extends MachineBlockEntity {
        Runnable onRead = () -> {};

        Host() {
            this(StateFormat.FLAT);
        }

        Host(StateFormat format) {
            super(null, BlockPos.ZERO, mock(BlockState.class), format);
            var handler = mock(GTFluidHandler.class);
            when(handler.getTanks()).thenReturn(1);
            exposeFluids(side -> handler);
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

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

    private static final class Controller extends Host implements TrackedMultiblock {
        Controller() {
            super(StateFormat.FLAT_LOCAL);
            installStructure(this);
        }

        CompoundTag update() {
            var tag = new CompoundTag();
            writeUpdateTag(tag, null);
            return tag;
        }

        void receive(CompoundTag tag) {
            readUpdateTag(tag, null);
        }

        @Override
        public StructureDefinition structureDefinition() {
            return mock(StructureDefinition.Custom.class);
        }

        @Override
        public boolean scanStructure() {
            return true;
        }
    }

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    private static void attach(Host machine) {
        machine.seal();
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        machine.setLevel(level);
        machine.onLoad();
    }

    private static Controller controller() {
        var host = mock(Controller.class, withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
        host.seal();
        var level = mock(ServerLevel.class, withSettings().extraInterfaces(StructureLevelData.class));
        var server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        var source = mock(ServerChunkCache.class);
        var chunk = mock(LevelChunk.class);
        when(level.getChunkSource()).thenReturn(source);
        when(source.getChunkNow(0, 0)).thenReturn(chunk);
        when(chunk.getBlockEntities()).thenReturn(Map.of(BlockPos.ZERO, host));
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(host);
        when(((StructureLevelData) level).gt$structureData()).thenReturn(new StructureWatchIndex.WorldData());
        host.setLevel(level);
        return host;
    }

    @Test
    void aFormedWallResolvesTheControllerToolSlotAgainOnEachCall() {
        var host = mock(Host.class, withSettings()
                .extraInterfaces(MultiblockPortOwner.class)
                .useConstructor()
                .defaultAnswer(CALLS_REAL_METHODS));
        var tool = mock(GTFluidHandler.class);
        when(tool.getTanks()).thenReturn(3);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        var water = FluidAmount.of(Fluids.WATER, 100);
        when(tool.drain(100, execute)).thenReturn(water);
        host.bind(ProtocolSlot.FLUID_TOOL, side -> side == Direction.NORTH ? (face, filling) -> tool : null);
        attach(host);
        var owner = (MultiblockPortOwner) host;
        when(owner.isStructureOk()).thenReturn(true);
        var wall = new MultiblockPortBlockEntity(
                BlockEntityType.BARREL, BlockPos.ZERO.east(), Blocks.BARREL.defaultBlockState()) {
            @Override
            protected BlockPos controllerPos() {
                return BlockPos.ZERO;
            }
        };
        wall.seal();
        var level = host.getLevel();
        when(level.hasChunkAt(wall.getBlockPos())).thenReturn(true);
        when(level.getBlockEntity(wall.getBlockPos())).thenReturn(wall);
        wall.setLevel(level);
        try (var unused = org.mockito.Mockito.mockStatic(BlockCapabilities.class)) {
            var tap = wall.fluidToolHandler(Direction.NORTH, false);
            assertEquals(3, tap.getTanks());
            assertEquals(0, wall.fluidToolHandler(Direction.SOUTH, false).getTanks());
            when(owner.isStructureOk()).thenReturn(false);
            assertEquals(0, tap.getTanks());
            when(owner.isStructureOk()).thenReturn(true);
            assertEquals(water, tap.drain(100, execute));
            when(level.getBlockEntity(wall.getBlockPos())).thenReturn(host);
            assertTrue(tap.drain(100, execute).isEmpty());
            verify(tool).drain(100, execute);
            assertEquals(0, tap.getTanks());
        }
    }

    @Test
    void directControlsAndProgressSlotsRespectTheRequestedFace() {
        var host = new HostWithControl();
        var control = host.control;
        when(control.available()).thenReturn(true);
        when(control.supportsProgress()).thenReturn(true);
        when(control.progress()).thenReturn(12L);
        var progress = mock(ProgressSensorSource.class);
        when(progress.progressValue(gregtech.api.machine.BlockFace.NORTH)).thenReturn(5L);
        host.bind(ProtocolSlot.PROGRESS, side -> side == Direction.NORTH ? progress : null);
        var pressure = mock(CompressionSensorSource.class);
        host.bind(ProtocolSlot.DROPS, side -> CoverDrops.Machine.EMPTY_SHELL);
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
        assertSame(CoverDrops.Machine.EMPTY_SHELL, ProtocolSlot.DROPS.find(host, null));
        assertNull(ProtocolSlot.PROGRESS.find(host, Direction.NORTH));
    }

    private static final class HostWithControl extends Host implements MachineControl.Provider {
        final MachineControl control = mock(MachineControl.class);

        @Override
        public MachineControl machineControl(Direction side) {
            return side == Direction.SOUTH ? control : null;
        }
    }

    @Test
    void localControllersOnlyMirrorFormationAndNeverReloadTheSave() {
        var host = controller();
        host.onLoad();
        StructureScheduler.tick(host.getLevel());
        var tag = host.update();
        assertEquals(1, tag.size());
        assertTrue(tag.getBoolean(ClientFormedSync.KEY));
        var client = new Controller();
        client.onRead = () -> { throw new AssertionError("Partial update read as a save"); };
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
    void passiveControllerRetriesWhenTheChunkBecomesAvailableAfterLoad() {
        var host = controller();
        when(host.getLevel().hasChunkAt(BlockPos.ZERO)).thenReturn(false);
        host.onLoad();
        assertNull(StructureTracking.tracker(host));
        when(host.getLevel().hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        assertFalse(StructureTracking.query(host));
        assertTrue(host.partContext().canMutate());
        StructureScheduler.tick(host.getLevel());
        assertTrue(StructureTracking.query(host));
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
        var receiver = mock(BlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
        var replacement = mock(BlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.above())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.above())).thenReturn(receiver);
        when(((EnergyBlock) receiver).doEnergyInjection(EnergyType.EU, Direction.DOWN, 32, 2, true))
                .thenAnswer(ignored -> {
                    when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
                    return 1L;
                });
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
            clearInvocations(level);
            for (int tick = 0; tick < 4; tick++) {
                MachineBlockEntity.serverTick(level, BlockPos.ZERO, machine.getBlockState(), machine);
                assertTrue(machine.permitsTransfer(false));
                assertTrue(machine.partContext().canMutate());
                assertSame(pipe, machine.resolveGTFluidCapability(Direction.UP));
                assertEquals(1, pipe.getTanks());
            }
            verify(level, never()).hasChunkAt(BlockPos.ZERO);
            verify(level, never()).getBlockEntity(BlockPos.ZERO);
        }
    }

    @Test
    void addonControlsNeedOnlyThePublicProviderAndAreNotFoundAfterRemoval() {
        var entity = mock(BlockEntity.class, withSettings().extraInterfaces(MachineControl.Provider.class));
        var control = mock(MachineControl.class);
        when(((MachineControl.Provider) entity).machineControl(Direction.NORTH)).thenReturn(control);
        assertSame(control, MachineControl.find(entity, Direction.NORTH));
        assertNull(MachineControl.find(entity, Direction.SOUTH));
        when(entity.isRemoved()).thenReturn(true);
        assertNull(MachineControl.find(entity, Direction.NORTH));
    }

    @Test
    void unloadingDuringResumeLeavesTrackingAndPortsSuspendedUntilTheNextLoad() {
        var host = controller();
        host.onLoad();
        var original = StructureTracking.tracker(host);
        var pipe = host.resolveGTFluidCapability(null);
        host.onChunkUnloaded();
        assertTrue(original.unloading());

        doAnswer(call -> {
                    host.onChunkUnloaded();
                    return null;
                })
                .doNothing()
                .when(host)
                .invalidateBlockCapabilities();
        host.onLoad();
        assertFalse(host.partContext().canMutate());
        assertNull(host.resolveGTFluidCapability(null));
        assertEquals(0, pipe.getTanks());
        assertSame(original, StructureTracking.tracker(host));
        assertTrue(original.unloading());

        host.onLoad();
        var resumed = StructureTracking.tracker(host);
        assertNotSame(original, resumed);
        assertFalse(resumed.unloading());
        assertTrue(host.partContext().canMutate());
        assertEquals(1, pipe.getTanks());
        host.onLoad();
        assertSame(resumed, StructureTracking.tracker(host));
    }

    @Test
    void firstPlacementCanAttachLazilyButSuspensionWithoutATrackerCannot() {
        var placed = controller();
        assertFalse(StructureTracking.query(placed));
        StructureScheduler.tick(placed.getLevel());
        assertTrue(StructureTracking.query(placed));

        var host = controller();
        doAnswer(call -> {
                    host.onChunkUnloaded();
                    return null;
                })
                .doNothing()
                .when(host)
                .invalidateBlockCapabilities();
        host.onLoad();
        assertNull(StructureTracking.tracker(host));
        assertFalse(StructureTracking.query(host));
        StructureTracking.invalidate(host);
        StructureScheduler.tick(host.getLevel());
        assertNull(StructureTracking.tracker(host));
        assertNull(host.resolveGTFluidCapability(null));
        assertFalse(host.partContext().canMutate());

        host.onLoad();
        StructureScheduler.tick(host.getLevel());
        assertTrue(StructureTracking.query(host));
        assertTrue(host.partContext().canMutate());
    }

    @Test
    void nestedLoadDuringPublicationResumesTheShellWithTheRuntimeOnlyOnce() {
        var host = controller();
        host.onLoad();
        StructureScheduler.tick(host.getLevel());
        var previous = StructureTracking.tracker(host);
        host.onChunkUnloaded();
        doAnswer(call -> {
                    host.onChunkUnloaded();
                    host.onLoad();
                    assertFalse(StructureTracking.query(host));
                    assertSame(previous, StructureTracking.tracker(host));
                    return null;
                })
                .doNothing()
                .when(host)
                .invalidateBlockCapabilities();
        host.onLoad();
        StructureScheduler.tick(host.getLevel());
        assertTrue(host.partContext().canMutate());
        assertTrue(StructureTracking.query(host));
        var resumed = StructureTracking.tracker(host);
        assertNotSame(previous, resumed);
        host.tick();
        assertSame(resumed, StructureTracking.tracker(host));
    }

    @Test
    void flatHostsPublishGuardedViewsDirectlyAndFreezeRoutesAtSeal() {
        var host = new Host();
        var view = mock(GTItemHandler.class);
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
        var machine = mock(Host.class, withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
        attach(machine);
        var failure = new IllegalArgumentException("listener");
        doThrow(failure).when(machine).invalidateBlockCapabilities();
        assertSame(failure, assertThrows(IllegalArgumentException.class, machine::setRemoved));
        assertTrue(machine.isRemoved());
        assertFalse(machine.partContext().canRead());
    }

    @Test
    void recipeBlockFinishesReplacementAndPreservesTheFirstFailure() {
        var machine = mock(BasicMachineBlockEntity.class);
        var control = mock(MachineControl.class);
        when(machine.machineControl(null)).thenReturn(control);
        var level = MachineRuntimeTest.serverLevel(machine);
        var block = mock(BasicMachineBlock.class, CALLS_REAL_METHODS);
        var state = mock(BlockState.class);
        when(state.hasBlockEntity()).thenReturn(true);
        var listener = new IllegalArgumentException("listener");
        var drop = new IllegalStateException("drop");
        var removal = new IllegalStateException("remove");
        doThrow(listener).when(machine).replaced();
        doThrow(drop).when(machine).dropContents();
        doThrow(removal).when(level).removeBlockEntity(BlockPos.ZERO);

        var failure = assertThrows(
                IllegalArgumentException.class,
                () -> block.onRemove(state, level, BlockPos.ZERO, Blocks.AIR.defaultBlockState(), false));
        assertSame(listener, failure);
        assertEquals(2, failure.getSuppressed().length);
        assertSame(drop, failure.getSuppressed()[0]);
        assertSame(removal, failure.getSuppressed()[1]);
        var order = inOrder(control, machine, level);
        order.verify(control).setEnabled(true);
        order.verify(machine).replaced();
        order.verify(machine).dropContents();
        order.verify(level).updateNeighbourForOutputSignal(BlockPos.ZERO, block);
        order.verify(level).removeBlockEntity(BlockPos.ZERO);
    }

    @Test
    void fuelBlockStillRemovesItsEntityWhenReplacementThrows() {
        var generator = mock(FuelGeneratorBlockEntity.class);
        var level = MachineRuntimeTest.serverLevel(generator);
        var block = mock(FuelGeneratorBlock.class, CALLS_REAL_METHODS);
        var state = mock(BlockState.class);
        when(state.hasBlockEntity()).thenReturn(true);
        var listener = new IllegalArgumentException("listener");
        doThrow(listener).when(generator).replaced();
        assertSame(
                listener,
                assertThrows(
                        IllegalArgumentException.class,
                        () -> block.onRemove(state, level, BlockPos.ZERO, Blocks.AIR.defaultBlockState(), false)));
        verify(generator).replaced();
        verify(level).removeBlockEntity(BlockPos.ZERO);
    }
}

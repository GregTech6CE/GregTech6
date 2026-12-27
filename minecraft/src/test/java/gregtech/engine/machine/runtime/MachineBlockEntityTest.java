package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartContext;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.block.machine.FuelGeneratorBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLevelData;
import gregtech.engine.multiblock.tracking.StructureScheduler;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.StructureWatchIndex;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Native callbacks on an actual flat host, with a mocked world. */
class MachineBlockEntityTest {
    private static class Host extends MachineBlockEntity {
        Runnable onRead = () -> {};

        Host() {
            super(null, BlockPos.ZERO, mock(BlockState.class), StateFormat.FLAT);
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

        void installItems(GTItemHandler view) {
            exposeGuardedItems(side -> view);
        }

        GTItemHandler items() {
            return getItemCapability(null);
        }
    }

    private static final class Controller extends Host implements TrackedMultiblock {
        Controller() {
            installStructure(this);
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
        var view = mock(GTItemHandler.Snapshot.class);
        host.installItems(view);
        attach(host);
        assertSame(view, host.items());
        assertThrows(IllegalStateException.class, () -> host.installItems(view));
        host.onChunkUnloaded();
        assertNull(host.items());
    }

    @Test
    void aFlatReloadClosesHeldContextAndNativeViewsUntilTheReadExits() {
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
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, machine::reload));
        assertTrue(context.canMutate());
        assertEquals(1, pipe.getTanks());
        assertSame(pipe, machine.resolveGTFluidCapability(null));
        machine.onRead = () -> assertFalse(context.canMutate());
        machine.reload();
        assertTrue(context.canMutate());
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

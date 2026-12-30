package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.energy.ReactorCoreBlock;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.nuclear.ReactorNetwork;
import gregtech.content.nuclear.ReactorPorts;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.util.GTItemDrops;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReactorNetworkTest {
    private static final class Core extends ReactorCoreBlockEntity {
        int exports;
        int reactions;

        Core(ServerLevel level, BlockPos pos) {
            super(null, pos, mock(BlockState.class), 1);
            seal();
            when(level.hasChunkAt(pos)).thenReturn(true);
            when(level.getBlockEntity(pos)).thenReturn(this);
            setLevel(level);
            onLoad();
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}

        @Override
        public void pushFluids() {
            exports++;
            super.pushFluids();
        }

        @Override
        public boolean coolHeat() {
            reactions++;
            // A visual coolant change and the reaction itself may both dirty and sync this core.
            setStopped(true);
            setChanged();
            return true;
        }
    }

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @Test
    void aCachedTapCannotDrainASilentlyReplacedCore() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var core = new Core(level, BlockPos.ZERO);
        var water = FluidAmount.of(Fluids.WATER, 500);
        core.output.setFluid(water);
        var tap = core.fluidToolHandler(EAST, false);
        assertEquals(water, tap.drain(500, SIMULATE));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(mock(BlockEntity.class));
        assertTrue(tap.drain(water, EXECUTE).isEmpty());
        assertEquals(0, tap.getTanks());
        assertEquals(water, core.output.getFluid());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aCoolantProbeCannotCommitAfterReplacingEitherEndpoint(boolean replaceSource) {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var core = new Core(level, BlockPos.ZERO);
        var target = BlockPos.ZERO.east();
        when(level.hasChunkAt(target)).thenReturn(true);
        when(core.getBlockState().getValue(ReactorPorts.HOT)).thenReturn(EAST);
        when(core.getBlockState().getValue(ReactorPorts.COLD)).thenReturn(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        core.output.setFluid(water);
        var sink = mock(GTFluidHandler.class);
        when(sink.fill(water, SIMULATE)).thenAnswer(call -> {
            when(level.getBlockEntity(replaceSource ? BlockPos.ZERO : target)).thenReturn(mock(BlockEntity.class));
            return 500;
        });
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.fluidHandler(level, target, WEST)).thenReturn(sink);
            core.pushFluids();
        }
        verify(sink).fill(water, SIMULATE);
        verify(sink, never()).fill(any(), eq(EXECUTE));
        assertEquals(water, core.output.getFluid());
    }

    @Test
    void coolantIsNotAvailableToPipesOrToolsUntilTheReceiverSettles() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var core = new Core(level, BlockPos.ZERO);
        var target = BlockPos.ZERO.east();
        when(level.hasChunkAt(target)).thenReturn(true);
        when(core.getBlockState().getValue(ReactorPorts.HOT)).thenReturn(EAST);
        when(core.getBlockState().getValue(ReactorPorts.COLD)).thenReturn(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        core.output.setFluid(water);
        var pipe = core.resolveGTFluidCapability(EAST);
        var tap = core.fluidToolHandler(EAST, false);
        var sink = mock(GTFluidHandler.class);
        when(sink.fill(any(), any(), any())).thenCallRealMethod();
        when(sink.fill(water, SIMULATE)).thenReturn(500);
        when(sink.fill(water, EXECUTE)).thenAnswer(call -> {
            assertTrue(pipe.drain(500, EXECUTE).isEmpty());
            assertTrue(tap.drain(water, EXECUTE).isEmpty());
            core.pushFluids();
            return 375;
        });
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.fluidHandler(level, target, WEST)).thenReturn(sink);
            core.pushFluids();
        }
        verify(sink).fill(water, EXECUTE);
        assertEquals(125, pipe.drain(water, SIMULATE).amount());
        assertEquals(125, tap.drain(500, EXECUTE).amount());
    }

    @Test
    void removalClosesRetainedPortsBeforeSpawningTheRod() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var core = new Core(level, BlockPos.ZERO);
        core.rods[0] = new ItemStack(Items.IRON_INGOT);
        var held = core.resolveItemCapability(EAST);
        assertEquals(1, held.getSlots());
        var block = mock(ReactorCoreBlock.class);
        var state = core.getBlockState();
        var air = Blocks.AIR.defaultBlockState();
        doCallRealMethod().when(block).onRemove(state, level, BlockPos.ZERO, air, false);
        var dropped = new AtomicInteger();
        try (var drops = mockStatic(GTItemDrops.class)) {
            drops.when(() -> GTItemDrops.dropItemStack(eq(level), eq(0.5), eq(0.5), eq(0.5), any()))
                    .thenAnswer(call -> {
                        assertEquals(0, held.getSlots());
                        assertTrue(held.extractItem(0, 1, false).isEmpty());
                        assertTrue(core.rods[0].isEmpty());
                        dropped.addAndGet(call.<ItemStack>getArgument(4).getCount());
                        return null;
                    });
            block.onRemove(state, level, BlockPos.ZERO, air, false);
        }
        assertEquals(1, dropped.get());
    }

    @Test
    void exportPrecedesTheSeparateCoalescedReactionBatch() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var core = new Core(level, BlockPos.ZERO);
        clearInvocations(level);
        core.tick();
        assertEquals(1, core.exports);
        assertEquals(0, core.reactions);
        verify(level, never()).blockEntityChanged(BlockPos.ZERO);
        ReactorNetwork.end(level);
        ReactorNetwork.end(level);
        assertEquals(1, core.reactions);
        verify(level).blockEntityChanged(BlockPos.ZERO);
        verify(level).sendBlockUpdated(BlockPos.ZERO, core.getBlockState(), core.getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Test
    void suspensionCancelsEvenIfTheSameCoreResumesBeforeExchange() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getGameTime()).thenReturn(19L);
        var core = new Core(level, BlockPos.ZERO);
        core.neutrons[0] = 23;
        core.tick();
        core.onChunkUnloaded();
        core.onLoad();
        ReactorNetwork.end(level);
        assertEquals(23, core.neutrons[0]);
        assertEquals(0, core.reactions);
        core.tick();
        ReactorNetwork.end(level);
        assertEquals(0, core.neutrons[0]);
        assertEquals(1, core.reactions);
    }

    @Test
    void validatingALaterCoreCanCancelAnAlreadyCheckedExchangeParticipant() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getGameTime()).thenReturn(19L);
        var first = new Core(level, BlockPos.ZERO);
        var next = new Core(level, BlockPos.ZERO.east());
        first.neutrons[0] = 23;
        first.tick();
        next.tick();
        when(level.getBlockEntity(next.getBlockPos())).thenAnswer(call -> {
            first.onChunkUnloaded();
            first.onLoad();
            return null;
        });
        ReactorNetwork.end(level);
        assertEquals(23, first.neutrons[0]);
        assertEquals(0, first.reactions);
        assertEquals(0, next.reactions);
    }

    @Test
    void exchangeIsDirtyEvenWhenAnEarlierReactionUnloadsTheNextCore() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getGameTime()).thenReturn(19L);
        var first = new Core(level, BlockPos.ZERO);
        var next = new Core(level, BlockPos.ZERO.east());
        next.neutrons[0] = 23;
        next.tick();
        first.tick();
        doAnswer(call -> {
            next.onChunkUnloaded();
            return null;
        }).when(level).sendBlockUpdated(BlockPos.ZERO, first.getBlockState(), first.getBlockState(), Block.UPDATE_CLIENTS);
        ReactorNetwork.end(level);
        assertEquals(1, first.reactions);
        assertEquals(0, next.reactions);
        assertEquals(0, next.neutrons[0]);
        verify(level).blockEntityChanged(next.getBlockPos());
    }

    @Test
    void suspensionDuringAnEarlierReactionCancelsTheSnapshotEntry() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var first = new Core(level, BlockPos.ZERO);
        var next = new Core(level, BlockPos.ZERO.east());
        next.tick();
        first.tick();
        doAnswer(call -> {
            next.onChunkUnloaded();
            next.onLoad();
            return null;
        }).when(level).blockEntityChanged(BlockPos.ZERO);
        ReactorNetwork.end(level);
        assertEquals(1, first.reactions);
        assertEquals(0, next.reactions);
        verify(level, never()).blockEntityChanged(next.getBlockPos());
    }

    @Test
    void aPreviousReactionCanReplaceTheNextCoreAfterTheSnapshot() {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        var first = new Core(level, BlockPos.ZERO);
        var next = new Core(level, BlockPos.ZERO.east());
        next.tick();
        first.tick();
        doAnswer(call -> {
            when(level.getBlockEntity(next.getBlockPos())).thenReturn(null);
            return null;
        }).when(level).blockEntityChanged(BlockPos.ZERO);
        ReactorNetwork.end(level);
        assertEquals(1, first.reactions);
        assertEquals(0, next.reactions);
        verify(level, never()).blockEntityChanged(next.getBlockPos());
    }
}

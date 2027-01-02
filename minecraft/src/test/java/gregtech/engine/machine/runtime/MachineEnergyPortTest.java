package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.LU;
import static gregtech.api.energy.EnergyType.TU;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.content.blockentity.EnergyRelayBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.multiblock.BoundMachinePort;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MachineEnergyPortTest {
    private final BasicMachineBlockEntity owner = mock(BasicMachineBlockEntity.class);
    private final RecordingRuntime runtime = new RecordingRuntime(owner);
    private final ServerLevel level = MachineRuntimeTest.serverLevel(owner);
    private Direction facing = NORTH;
    private boolean stopped;
    private MachineEnergyPort port;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @BeforeEach
    void attach() {
        port = new MachineEnergyPort(
                runtime.context(),
                () -> facing,
                () -> stopped,
                () -> 32,
                new BasicMachineSpec.Energy(EU, 1, 16, 0, new BasicMachineSpec.InputRange(8, 32, true)),
                1 << FaceConfig.FRONT,
                new BasicMachineSpec.AuxiliaryEnergy(LU, 4, 1, 8, 12, 1 << FaceConfig.BACK, true));
        when(owner.isEnergyAcceptingFrom(any(), nullable(Direction.class), anyBoolean()))
                .thenAnswer(call -> port.accepts(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        runtime.seal();
        runtime.attach();
        runtime.clearNotices();
    }

    @Test
    void previewCanSimulateButNotWriteAndAReplacementNeverReceivesTheOldPortsEnergy() {
        var preview = mock(BasicMachineBlockEntity.class);
        var detached = new RecordingRuntime(preview);
        detached.seal();
        var isolated = new MachineEnergyPort(
                detached.context(),
                () -> NORTH,
                () -> false,
                () -> 32,
                new BasicMachineSpec.Energy(EU, 1, 16, 0, new BasicMachineSpec.InputRange(8, 32, true)),
                1 << FaceConfig.FRONT,
                null);
        when(preview.isEnergyAcceptingFrom(EU, NORTH, false)).thenAnswer(call -> isolated.accepts(EU, NORTH, false));
        assertEquals(2, isolated.inject(EU, NORTH, 16, 2, false));
        assertEquals(0, isolated.inject(EU, NORTH, 16, 2, true));
        when(preview.getLevel()).thenReturn(level);
        // The level points at owner, not preview, even though both use this position.
        when(preview.getBlockPos()).thenReturn(BlockPos.ZERO);
        assertEquals(0, isolated.inject(EU, NORTH, 16, 2, true));
        assertEquals(0, isolated.stored());
        detached.assertSilent();
        runtime.assertSilent();
    }

    @Test
    void readOnlyAttachmentCanQuoteBothBanksButCannotCommit() {
        runtime.suspend();
        var client = mock(Level.class);
        when(owner.getLevel()).thenReturn(client);
        when(client.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(client.getBlockEntity(BlockPos.ZERO)).thenReturn(owner);
        runtime.attach();
        runtime.clearNotices();

        assertEquals(2, port.demanded(EU, NORTH, 16));
        assertEquals(2, port.inject(EU, NORTH, 16, 3, false));
        assertEquals(2, port.injectPrimary(EU, 16, 3, false));
        assertEquals(3, port.inject(LU, SOUTH, 4, 4, false));
        assertEquals(0, port.inject(EU, NORTH, 16, 1, true));
        assertEquals(0, port.injectPrimary(EU, 16, 1, true));
        assertEquals(0, port.inject(LU, SOUTH, 4, 1, true));
        assertEquals(0, port.stored());
        assertEquals(0, port.auxStored());
        runtime.assertSilent();
    }

    @Test
    void structureInjectionRechecksTheAttachedInstanceBeforeCreditingEnergy() {
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        assertEquals(0, port.injectPrimary(EU, 16, 1, true));
        assertEquals(0, port.stored());
        assertFalse(runtime.context().canRead());
        assertTrue(runtime.changes.isEmpty());
    }

    @Test
    void simulationNeverPaysStartupOrNotifiesAndExecutionBatchesBothInputs() {
        assertEquals(List.of(EU, LU), port.types());
        port.setStartup(10);
        assertEquals(2, port.inject(EU, NORTH, -17, Long.MAX_VALUE, false));
        assertEquals(2, port.inject(LU, SOUTH, 4, 2, false));
        assertEquals(0, port.inject(EU, NORTH, Long.MIN_VALUE, 1, true));
        assertEquals(0, port.inject(LU, NORTH, 4, 1, true));
        assertEquals(0, port.stored());
        assertEquals(0, port.auxStored());
        assertEquals(10, port.startup());
        runtime.assertSilent();

        runtime.serverTick(level, server -> {
            assertEquals(2, port.inject(EU, NORTH, -17, Long.MAX_VALUE, true));
            assertEquals(32, port.stored());
            assertEquals(2, port.inject(LU, SOUTH, 4, 2, true));
            assertFalse(port.payStartup());
            assertEquals(2, port.startup());
            assertEquals(1, port.inject(LU, SOUTH, 4, 1, true));
            assertTrue(port.payStartup());
            port.drain(32);
            assertEquals(0, port.stored());
            assertEquals(2, port.auxStored());
            runtime.assertSilent();
        });
        assertEquals(java.util.List.of(Set.of(Change.SAVE)), runtime.changes);
        when(level.getGameTime()).thenReturn(1L);
        assertEquals(32 / 20.0, port.average(level));
    }

    @Test
    void rotationsStopsAndDetachAreReevaluatedWithoutRebuildingThePort() {
        assertTrue(port.needsSourceRefresh());
        assertFalse(port.needsSourceRefresh());
        assertEquals(2, port.demanded(EU, NORTH, 16));
        facing = EAST;
        assertTrue(port.needsSourceRefresh());
        assertEquals(0, port.inject(EU, NORTH, 16, 1, true));
        assertEquals(2, port.demanded(EU, EAST, 16));
        assertEquals(3, port.demanded(LU, WEST, 4));
        stopped = true;
        assertTrue(port.accepts(EU, EAST, true));
        assertFalse(port.accepts(EU, EAST, false));
        assertEquals(0, port.inject(LU, WEST, 4, 1, true));
        stopped = false;
        runtime.suspend();
        assertFalse(port.supply(level, true, true));
        assertEquals(0, port.demanded(EU, EAST, 16));
        assertEquals(0, port.inject(EU, EAST, 16, 1, true));
        runtime.attach();
        assertEquals(1, port.inject(EU, EAST, 16, 1, true));
    }

    @Test
    void idlePollingSkipsUnloadedAndOwnPortsAndCreditsOnlyTheReceipt() {
        var north = BlockPos.ZERO.north();
        var south = BlockPos.ZERO.south();
        var source = mock(BasicMachineBlockEntity.class);
        var bound = mock(BasicMachineBlockEntity.class, withSettings().extraInterfaces(BoundMachinePort.class));
        when(((BoundMachinePort) bound).isBoundTo(BlockPos.ZERO)).thenReturn(true);
        when(level.hasChunkAt(north)).thenReturn(true);
        when(level.getBlockEntity(north)).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 16)).thenReturn(3L);
        when(source.doEnergyExtraction(EU, SOUTH, 16, 2, true)).thenReturn(1L);
        when(level.getGameTime()).thenReturn(11L);
        port.supply(level, false, false);
        verifyNoInteractions(source);

        when(level.getGameTime()).thenReturn(12L);
        port.supply(level, false, false);
        verify(level, never()).getBlockEntity(south);
        assertEquals(16, port.stored());
        when(level.hasChunkAt(south)).thenReturn(true);
        when(level.getBlockEntity(south)).thenReturn(bound);
        port.supply(level, false, true);
        verify((BoundMachinePort) bound).isBoundTo(BlockPos.ZERO);
        verify(bound, never()).isEnergyEmittingTo(LU, NORTH, false);
        assertEquals(16, port.stored());
    }

    @Test
    void pollingDiscardsAnOfferIfTheReceiverIsReplaced() {
        assertOfferDiscarded(() -> when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null));
        assertFalse(runtime.context().canRead());
    }

    @Test
    void pollingDiscardsAnOfferIfTheSourceIsReplaced() {
        var replacement = mock(BasicMachineBlockEntity.class);
        assertOfferDiscarded(
                () -> when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(replacement));
        verifyNoInteractions(replacement);
    }

    @Test
    void pollingDiscardsAnOfferIfTheInputTurnsAway() {
        assertOfferDiscarded(() -> facing = EAST);
    }

    @Test
    void relayCannotSpendAnOfferAgainstAReplacementSource() {
        var type = mock(BlockEntityType.class);
        when(type.isValid(any())).thenReturn(true);
        var north = BlockPos.ZERO.north();
        var remote = north.north();
        var relay = new EnergyRelayBlockEntity(type, north, mock(BlockState.class)) {
            @Override
            protected boolean supportsEnergy() {
                return true;
            }

            @Override
            protected Target target(Direction side) {
                return new Target(remote, SOUTH);
            }
        };
        var source = mock(BasicMachineBlockEntity.class);
        var replacement = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(north)).thenReturn(true);
        when(level.getBlockEntity(north)).thenReturn(relay);
        when(level.hasChunkAt(remote)).thenReturn(true);
        when(level.getBlockEntity(remote)).thenReturn(source);
        relay.seal();
        relay.setLevel(level);
        relay.onLoad();
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 16)).thenAnswer(call -> {
            when(level.getBlockEntity(remote)).thenReturn(replacement);
            return 1L;
        });
        assertTrue(port.supply(level, false, true));
        verify(source).getEnergyOffered(EU, SOUTH, 16);
        verify(source, never()).doEnergyExtraction(EU, SOUTH, 16, 1, true);
        verifyNoInteractions(replacement);
        assertEquals(0, port.stored());
    }

    @Test
    void extractionReservesTheBankAndCreditsTheActualReceiptAcrossSuspension() {
        var source = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 16)).thenReturn(2L);
        when(source.doEnergyExtraction(EU, SOUTH, 16, 2, true)).thenAnswer(call -> {
            assertEquals(0, port.demanded(EU, NORTH, 16));
            assertEquals(0, port.inject(EU, NORTH, 16, 1, true));
            assertEquals(0, port.injectPrimary(EU, 16, 1, true));
            runtime.suspend();
            return 1L;
        });
        assertFalse(port.supply(level, false, true));
        var saved = new CompoundTag();
        port.save(saved);
        assertEquals(16, saved.getLong("gt.energy"));
        when(level.getGameTime()).thenReturn(1L);
        assertEquals(16 / 20.0, port.average(level));
        runtime.attach();
        assertEquals(1, port.inject(EU, NORTH, 16, 2, true));
    }

    @Test
    void failedExtractionReleasesTheAuxiliaryBankWithoutPayingStartup() {
        var source = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.south())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.south())).thenReturn(source);
        when(source.isEnergyEmittingTo(LU, NORTH, false)).thenReturn(true);
        when(source.getEnergyOffered(LU, NORTH, 4)).thenReturn(3L);
        when(source.doEnergyExtraction(LU, NORTH, 4, 3, true)).thenAnswer(call -> {
            assertEquals(0, port.inject(LU, SOUTH, 4, 1, true));
            throw new IllegalStateException("extraction failed");
        });
        port.setStartup(4);
        assertThrows(IllegalStateException.class, () -> port.supply(level, false, true));
        assertEquals(4, port.startup());
        assertEquals(0, port.auxStored());
        assertEquals(1, port.inject(LU, SOUTH, 4, 1, true));
        assertEquals(0, port.startup());
    }

    @Test
    void pollingOnlyExtractsTheUnpaidPacketsAfterTheOfferCallback() {
        var source = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 16)).thenAnswer(call -> {
            assertEquals(1, port.inject(EU, NORTH, 16, 1, true));
            return 2L;
        });
        when(source.doEnergyExtraction(EU, SOUTH, 16, 1, true)).thenReturn(1L);
        assertTrue(port.supply(level, false, true));
        verify(source).doEnergyExtraction(EU, SOUTH, 16, 1, true);
        assertEquals(32, port.stored());
    }

    private void assertOfferDiscarded(Runnable changeRoute) {
        var source = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, SOUTH, 16)).thenAnswer(call -> {
            changeRoute.run();
            return 1L;
        });
        port.supply(level, false, true);
        verify(source).getEnergyOffered(EU, SOUTH, 16);
        verify(source, never()).doEnergyExtraction(EU, SOUTH, 16, 1, true);
        assertEquals(0, port.stored());
    }

    @Test
    void aTimeMachineWithNoExternalPrimaryFacesCanStillPullItsStartupCharge() {
        port = new MachineEnergyPort(
                runtime.context(),
                () -> facing,
                () -> stopped,
                () -> 32,
                new BasicMachineSpec.Energy(TU, 1, 1, 0, new BasicMachineSpec.InputRange(1, 16, false)),
                0,
                new BasicMachineSpec.AuxiliaryEnergy(EU, 4, 1, 8, 12, 1 << FaceConfig.BACK, true));
        port.setStartup(4);
        var source = mock(BasicMachineBlockEntity.class);
        when(level.hasChunkAt(BlockPos.ZERO.south())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.south())).thenReturn(source);
        when(source.isEnergyEmittingTo(EU, NORTH, false)).thenReturn(true);
        when(source.getEnergyOffered(EU, NORTH, 4)).thenReturn(2L);
        when(source.doEnergyExtraction(EU, NORTH, 4, 2, true)).thenReturn(2L);
        assertTrue(port.supply(level, true, true));
        assertEquals(1, port.stored());
        assertEquals(0, port.startup());
        assertEquals(4, port.auxStored());
        verify(source).doEnergyExtraction(EU, NORTH, 4, 2, true);
    }

    @Test
    void simulatedOvervoltageDoesNotTriggerEffectsAndRealDamageMayRemoveTheHost() {
        try (var overload = mockStatic(MachineOverload.class)) {
            overload.when(() -> MachineOverload.apply(owner, 33, EU)).thenAnswer(call -> {
                runtime.retire();
                return null;
            });
            assertEquals(2, port.inject(EU, NORTH, 33, 2, false));
            assertFalse(port.overloaded(level));
            overload.verifyNoInteractions();
            assertEquals(2, port.inject(EU, NORTH, 33, 2, true));
            assertEquals(0, port.stored());
            assertEquals(0, port.inject(EU, NORTH, 16, 1, true));
            assertTrue(port.overloaded(level));
            when(level.getGameTime()).thenReturn(20L);
            assertFalse(port.overloaded(level));
        }
    }

    @Test
    void oldFlatKeysRestoreBoundedChargeAndOnlyARealJobCanKeepDebt() {
        var tag = new CompoundTag();
        tag.putLong("gt.energy", Long.MAX_VALUE);
        tag.putLong("gt.aux_energy", Long.MAX_VALUE);
        tag.putLong("gt.startup_energy", 15);
        port.load(tag);
        port.sanitize(true);
        assertEquals(32, port.stored());
        assertEquals(12, port.auxStored());
        assertFalse(port.payStartup());
        var saved = new CompoundTag();
        port.save(saved);
        assertEquals(3, saved.getLong("gt.startup_energy"));
        assertEquals(0, saved.getLong("gt.aux_energy"));
        port.load(saved);
        port.sanitize(false);
        assertEquals(0, port.startup());
        port.load(new CompoundTag());
        assertEquals(0, port.stored());
        runtime.assertSilent();
    }
}

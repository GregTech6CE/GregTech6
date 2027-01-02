package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.LU;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineRecipeLine;
import gregtech.testjunit.VanillaTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MachineRecipeLineTest {
    private final BasicMachineBlockEntity machine = mock(BasicMachineBlockEntity.class);
    private final ServerLevel level = MachineRuntimeTest.serverLevel(machine);
    private final DefaultMachineRuntime runtime = new RecordingRuntime(machine);
    private final ControlPanel.Activity activity = new ControlPanel.Activity();
    private final ControlPanel control = new ControlPanel(
            runtime.context(),
            activity,
            new ControlPanel.Meters(() -> 8, () -> 64, () -> 16, () -> 0, () -> 32),
            () -> {},
            this::stop);
    private final MachineEnergyPort energy = newEnergyPort();
    private final BasicMachineBlockEntity primary = mock(BasicMachineBlockEntity.class);
    private final BasicMachineBlockEntity auxiliary = mock(BasicMachineBlockEntity.class);
    private final Runnable autoIO = mock(Runnable.class);
    private MachineRecipeLine line;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private MachineEnergyPort newEnergyPort() {
        return new MachineEnergyPort(
                runtime.context(),
                () -> NORTH,
                control::stopped,
                () -> 32,
                new BasicMachineSpec.Energy(EU, 1, 16, 0, new BasicMachineSpec.InputRange(8, 32, true)),
                1 << FaceConfig.FRONT,
                new BasicMachineSpec.AuxiliaryEnergy(LU, 4, 1, 8, 12, 1 << FaceConfig.BACK, true));
    }

    private void stop() {
        energy.clearStored();
        activity.stop();
    }

    @BeforeEach
    void runningJob() {
        when(machine.machineControl(null)).thenReturn(control.view());
        when(level.hasChunkAt(BlockPos.ZERO.north())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.north())).thenReturn(primary);
        when(primary.isEnergyEmittingTo(EU, SOUTH, false)).thenReturn(true);
        when(primary.getEnergyOffered(EU, SOUTH, 16)).thenReturn(1L);
        when(level.hasChunkAt(BlockPos.ZERO.south())).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO.south())).thenReturn(auxiliary);
        var spec = mock(BasicMachineSpec.class);
        when(spec.energyTag()).thenReturn(EU);
        when(spec.energyInMin()).thenReturn(8L);
        when(spec.energyInMax()).thenReturn(32L);
        line = new MachineRecipeLine(
                runtime.context(),
                spec,
                mock(MachineInventory.class),
                energy,
                activity,
                MachineRecipeLine.Rules.standard(),
                false,
                autoIO);
        runtime.seal();
        var job = new CompoundTag();
        job.putLong("gt.progress", 8);
        job.putLong("gt.max_progress", 64);
        job.put("gt.pending_outputs", new CompoundTag());
        line.processor().load(job, null);
        runtime.attach();
        activity.run(true);
    }

    @Test
    void aSecondLineCannotClaimAnExistingJobBudgetEvenAfterReload() {
        energy.setStartup(4);
        var tag = new CompoundTag();
        energy.save(tag);
        assertThrows(IllegalStateException.class, () -> anotherLine(energy));
        energy.load(tag);
        energy.sanitize(true);
        assertThrows(IllegalStateException.class, () -> anotherLine(energy));
        var independent = newEnergyPort();
        anotherLine(independent);
        independent.clearStartup();
        when(primary.doEnergyExtraction(EU, SOUTH, 16, 1, true)).thenReturn(1L);
        runtime.serverTick(level, server -> line.step(server, true, true));
        assertEquals(4, energy.startup());
        assertEquals(8, line.processor().progress());
    }

    private MachineRecipeLine anotherLine(MachineEnergyPort port) {
        return new MachineRecipeLine(
                runtime.context(),
                mock(BasicMachineSpec.class),
                mock(MachineInventory.class),
                port,
                new ControlPanel.Activity(),
                MachineRecipeLine.Rules.standard(),
                false,
                () -> {});
    }

    @Test
    void idleLocalStepDoesNotRequeryItsHostOrPollNeighbors() {
        activity.stop();
        when(level.getGameTime()).thenReturn(5L);
        clearInvocations(level);
        line.step(level, false, false);
        verify(level, never()).hasChunkAt(BlockPos.ZERO);
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        verifyNoInteractions(primary, auxiliary, autoIO);
        assertEquals(8, line.processor().progress());
    }

    private long stopAndDeliver() {
        machine.machineControl(null).setEnabled(false);
        return 1L;
    }

    @Test
    void primarySourceStoppingItsReceiverInterruptsWorkButCreditsTheReceipt() {
        when(primary.doEnergyExtraction(EU, SOUTH, 16, 1, true))
                .thenAnswer(call -> stopAndDeliver())
                .thenReturn(0L);
        runtime.serverTick(level, server -> line.step(server, true, true));
        assertFalse(control.view().enabled());
        assertFalse(activity.running());
        assertEquals(16, energy.stored());
        assertEquals(8, line.processor().progress());
        verifyNoInteractions(auxiliary, autoIO);

        control.view().setEnabled(true);
        runtime.serverTick(level, server -> line.step(server, true, true));
        assertEquals(24, line.processor().progress());
        assertEquals(0, energy.stored());
        verify(autoIO).run();
    }

    @Test
    void stoppedAuxiliaryReceiptIsBankedWithoutPayingStartupOrResettingProgress() {
        energy.setStartup(4);
        when(primary.doEnergyExtraction(EU, SOUTH, 16, 1, true)).thenReturn(1L);
        when(auxiliary.isEnergyEmittingTo(LU, NORTH, false)).thenReturn(true);
        when(auxiliary.getEnergyOffered(LU, NORTH, 4)).thenReturn(1L);
        when(auxiliary.doEnergyExtraction(LU, NORTH, 4, 1, true)).thenAnswer(call -> stopAndDeliver());
        runtime.serverTick(level, server -> line.step(server, true, true));
        assertFalse(control.view().enabled());
        assertEquals(0, energy.stored());
        assertEquals(4, energy.auxStored());
        assertEquals(4, energy.startup());
        assertEquals(8, line.processor().progress());
        verifyNoInteractions(autoIO);
    }
}

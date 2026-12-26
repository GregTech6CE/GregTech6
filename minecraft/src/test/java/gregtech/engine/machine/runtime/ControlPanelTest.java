package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.api.platform.machine.MachineEffects;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineEnergyPort.StartupCharge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ControlPanelTest {
    private final BlockEntity owner = mock(BlockEntity.class);
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, mock(MachineEffects.class));
    private final ControlPanel.Activity activity = new ControlPanel.Activity();
    private final Runnable toggled = mock(Runnable.class);
    private final ControlPanel control = new ControlPanel(
            runtime.context(),
            activity,
            new ControlPanel.Meters(() -> 3, () -> 8, () -> 1, () -> 4, () -> 16),
            toggled,
            activity::stop);

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @Test
    void chargingIsNotProcessingAndCompletionIsAnIndependentPulse() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var view = control.view();
        assertFalse(control.allows(false));
        assertTrue(view.enabled());
        activity.run(false);
        assertTrue(view.running());
        assertFalse(view.active());
        assertEquals(0, view.progressPerTick());
        assertEquals(3, view.progress());
        assertEquals(8, view.progressMax());
        activity.run(true);
        assertTrue(view.active());
        assertEquals(1, view.progressPerTick());
        activity.complete();
        activity.stop();
        assertFalse(view.running());
        assertEquals(1, view.progress());
        assertEquals(1, view.progressMax());
        assertTrue(activity.state(false).success());
        activity.clearCompletion();
        assertEquals(3, view.progress());
        assertFalse(activity.state(false).success());
    }

    @Test
    void packedWorldFacesRoundTripAndACachedViewCannotWriteAReplacement() {
        var level = MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var view = control.view();
        assertFalse(view.setExternalSignal(null, 1));
        assertFalse(view.setExternalSignal(Direction.DOWN, -1));
        assertFalse(view.setExternalSignal(Direction.UP, 16));
        for (var side : Direction.values()) assertTrue(view.setExternalSignal(side, 10 + side.ordinal()));
        control.beginTick();
        activity.run(true);
        assertFalse(view.setEnabled(false));
        assertFalse(view.running());
        assertFalse(view.setEnabled(false));
        verify(toggled).run();
        var tag = new CompoundTag();
        control.save(tag);
        assertEquals(0xfedcba, tag.getInt("gt.external_signals"));
        assertTrue(tag.getBoolean("gt.control_stopped"));
        control.load(new CompoundTag());
        assertEquals(0, view.externalSignal(Direction.EAST));
        assertTrue(view.enabled());
        control.load(tag);
        assertEquals(1, control.ticks());
        assertFalse(view.enabled());
        for (var side : Direction.values()) assertEquals(10 + side.ordinal(), view.externalSignal(side));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        assertFalse(view.setEnabled(true));
        assertFalse(view.setExternalSignal(Direction.EAST, 0));
        assertFalse(view.available());
        assertEquals(0, view.externalSignal(Direction.EAST));
        control.save(tag);
        assertEquals(0xfedcba, tag.getInt("gt.external_signals"));
        assertTrue(tag.getBoolean("gt.control_stopped"));
        when(owner.isRemoved()).thenReturn(true);
        assertFalse(view.available());
        assertEquals(0, view.progressMax());
        assertEquals(0, view.energy());
    }

    @Test
    void startupOnlyAcceptsPositiveWholePacketsAndNeverOverflows() {
        var charge = new StartupCharge(16384);
        charge.begin(17, false);
        assertEquals(0, charge.accept(-4, 1, true));
        assertEquals(0, charge.accept(0, 1, true));
        assertEquals(0, charge.accept(16385, 1, true));
        assertEquals(0, charge.accept(4, -1, true));
        assertEquals(5, charge.accept(4, 100, false));
        assertEquals(17, charge.remaining());
        assertEquals(4, charge.accept(4, 4, true));
        assertEquals(1, charge.remaining());
        assertFalse(charge.ready());
        charge.restore(17, charge.remaining());
        assertEquals(1, charge.accept(4, Long.MAX_VALUE, true));
        assertTrue(charge.ready());
        assertEquals(17, charge.paid());
        charge.begin(17, true);
        assertEquals(0, charge.demand(4));
        charge.begin(Long.MAX_VALUE, false);
        assertEquals(1L << 62, charge.accept(2, Long.MAX_VALUE, true));
        assertEquals(Long.MAX_VALUE, charge.paid());
        assertTrue(charge.ready());
    }
}

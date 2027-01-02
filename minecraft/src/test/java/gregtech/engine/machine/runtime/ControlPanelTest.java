package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.machine.BlockFace;
import gregtech.api.sensor.ProgressSensorSource;
import gregtech.content.cover.CoverProgress;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineEnergyPort.StartupCharge;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ControlPanelTest {
    private final BlockEntity owner = mock(BlockEntity.class);
    private final DefaultMachineRuntime runtime = new RecordingRuntime(owner);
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
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void aCachedSwitchMustNotWriteThroughAReplacedHost() {
        var level = MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var view = ControlPanel.switchable(
                runtime.context(), () -> true, value -> toggled.run(), () -> false, () -> false);
        var replacement = mock(BlockEntity.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        view.setEnabled(false);
        org.mockito.Mockito.verifyNoInteractions(toggled);
        assertFalse(view.available());
    }

    @Test
    void optionalGaugeTracksItsLiveSourceWithoutAddingCoverOrModeAccess() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var charge = new AtomicInteger(8);
        var panel = new ControlPanel(
                runtime.context(), () -> true, () -> false, new ControlPanel.Meters(charge::get, () -> 320));
        var view = panel.view();
        assertTrue(view.supportsProgress());
        assertFalse(view.supportsMode());
        assertFalse(view.setExternalSignal(Direction.NORTH, 12));
        assertEquals(8, view.progress());
        assertEquals(320, view.progressMax());
        assertEquals(0, view.progressPerTick());
        assertEquals(0, view.energy());
        assertTrue(view.running());
        assertFalse(view.active());
        assertFalse(view.setEnabled(false));
        assertTrue(panel.stopped());
        charge.set(4);
        assertEquals(4, view.progress());
        runtime.suspend();
        assertEquals(0, view.progress());
        assertEquals(0, view.progressMax());
        assertFalse(view.setEnabled(true));
        assertTrue(panel.stopped());
    }

    @Test
    void aModeSwitchCannotWriteThroughASuspendedHostOrAdvertiseProgress() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var mode = new AtomicInteger();
        var view = ControlPanel.switchable(
                runtime.context(), () -> true, value -> {}, () -> false, () -> false, mode::get, mode::set);
        assertTrue(view.supportsMode());
        assertFalse(view.supportsProgress());
        assertEquals(0, view.setMode(-1));
        assertEquals(15, view.setMode(16));
        runtime.suspend();
        assertEquals(0, view.setMode(3));
        assertEquals(15, mode.get());
    }

    @Test
    void coverMeterPrefersExactProgressAndNeverGrantsSwitchAccess() {
        var host = mock(PanelCoverHost.class);
        var sensor = mock(BlockEntity.class, withSettings().extraInterfaces(ProgressSensorSource.class));
        when(host.coverOwner()).thenReturn(sensor);
        when(((ProgressSensorSource) sensor).progressValue(BlockFace.NORTH)).thenReturn(7L);
        when(((ProgressSensorSource) sensor).progressMaximum(BlockFace.NORTH)).thenReturn(20L);
        var meter = CoverProgress.control(host, Direction.NORTH);
        assertFalse(meter.supportsSwitch());
        assertEquals(7, meter.progress());
        assertEquals(20, meter.progressMax());
        verify(host, never()).componentItems(Direction.NORTH);
        verify(host, never()).componentFluids(Direction.NORTH);
        when(sensor.isRemoved()).thenReturn(true);
        assertEquals(0, meter.progress());
        assertEquals(0, meter.progressMax());
    }

    @Test
    void coverMeterFallsBackToLiveContentsWithoutExposingAControlSwitch() {
        var host = mock(PanelCoverHost.class);
        when(host.coverOwner()).thenReturn(owner);
        var items = mock(GTItemHandler.class);
        var stack = mock(ItemStack.class);
        when(stack.getCount()).thenReturn(5, 3);
        when(items.getSlots()).thenReturn(1);
        when(items.getSlotLimit(0)).thenReturn(64);
        when(items.getStackInSlot(0)).thenReturn(stack);
        when(host.componentItems(Direction.DOWN)).thenReturn(items);
        var meter = CoverProgress.control(host, Direction.DOWN);
        assertFalse(meter.supportsSwitch());
        assertEquals(5, meter.progress());
        assertEquals(64, meter.progressMax());
        assertEquals(3, meter.progress());
        when(owner.isRemoved()).thenReturn(true);
        assertFalse(meter.available());
        assertEquals(0, meter.progress());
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

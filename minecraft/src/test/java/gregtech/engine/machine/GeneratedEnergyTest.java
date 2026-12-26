package gregtech.engine.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.PartContext;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class GeneratedEnergyTest {
    private final PartContext context = mock(PartContext.class);
    private final GeneratedEnergy.Outlet outlet = mock(GeneratedEnergy.Outlet.class);
    private final GeneratedEnergy output = new GeneratedEnergy(context, -32, 3, 2, outlet);

    @Test
    void onlyActualReceiptsSpendWholePacketsAndEnterTheMeter() {
        assertFalse(output.generate(150));
        when(context.canMutate()).thenReturn(true);
        assertEquals(64, output.needed());
        assertTrue(output.generate(150));
        assertFalse(output.generate(1));
        assertEquals(0, output.needed());
        assertEquals(150, output.capacity());
        when(outlet.send(-32, 3)).thenReturn(0L, 2L);
        assertEquals(0, output.emit(10));
        assertEquals(150, output.stored());
        verify(context).changed(Change.SAVE);
        assertEquals(2, output.emit(11));
        assertEquals(86, output.stored());
        assertEquals(64, output.meter().output(12));

        when(outlet.send(-32, 2)).thenReturn(-1L, Long.MAX_VALUE);
        assertEquals(0, output.emit(12));
        assertEquals(2, output.emit(13));
        assertEquals(22, output.stored());
        assertFalse(output.hasPacket());
        assertEquals(0, output.emit(14));
        assertEquals(64, output.meter().output(14));
        assertEquals(42, output.needed());
        verify(context, times(3)).changed(Change.SAVE);
    }

    @Test
    void aFailedOutletUnlocksAndADetachingReceiverStillPaysForItsReceipt() {
        when(context.canMutate()).thenReturn(true);
        output.restore(32);
        when(outlet.send(-32, 1)).thenThrow(new IllegalStateException("outlet")).thenAnswer(call -> {
            assertEquals(0, output.emit(5));
            assertFalse(output.generate(100));
            when(context.canMutate()).thenReturn(false);
            return 1L;
        });
        assertThrows(IllegalStateException.class, () -> output.emit(4));
        assertEquals(32, output.stored());
        verify(context, never()).changed(Change.SAVE);
        assertEquals(1, output.emit(5));
        assertEquals(0, output.stored());
        output.restore(96);
        assertEquals(0, output.emit(6));
        assertEquals(96, output.stored());
        verify(outlet, times(2)).send(-32, 1);
        verify(outlet, never()).send(-32, 3);
    }

    @Test
    void wholeChargesCannotOverflowOrBeTruncatedByReload() {
        assertThrows(IllegalArgumentException.class, () -> new GeneratedEnergy(context, Long.MIN_VALUE, 1, 1, outlet));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedEnergy(context, 0, 1, 1, outlet));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedEnergy(context, 1, 0, 1, outlet));
        assertThrows(ArithmeticException.class, () -> new GeneratedEnergy(context, Long.MAX_VALUE, 1, 2, outlet));
        when(context.canMutate()).thenReturn(true);
        output.restore(12);
        assertFalse(output.generate(Long.MAX_VALUE));
        assertEquals(12, output.stored());
        assertTrue(output.generate(Long.MAX_VALUE - 12));
        var tag = new CompoundTag();
        output.save(MachineStates.writer(tag));
        output.load(MachineStates.reader(new CompoundTag()));
        assertEquals(0, output.stored());
        output.load(MachineStates.reader(tag));
        assertEquals(Long.MAX_VALUE, output.stored());
        verify(context).changed(Change.SAVE);
        verifyNoInteractions(outlet);
    }
}

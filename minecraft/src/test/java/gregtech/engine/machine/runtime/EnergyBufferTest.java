package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.engine.machine.EnergyBuffer;
import org.junit.jupiter.api.Test;

class EnergyBufferTest {
    @Test
    void localConversionsRespectReservationsAndDoNotOverflowOrPublishIntermediateChanges() {
        var context = mock(PartContext.class);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        var buffer = new EnergyBuffer(context);
        buffer.add(32);
        buffer.add(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, buffer.stored());
        assertEquals(0, buffer.roomFor(1));
        buffer.dispatch(8, offer -> {
            buffer.add(Long.MIN_VALUE);
            assertEquals(8, buffer.stored());
            return 4;
        });
        assertEquals(4, buffer.stored());
        buffer.creditPackets(17, -8, 2);
        assertEquals(17, buffer.stored());
        verify(context).changed(Change.SAVE);
    }

    @Test
    void reservedEnergyIsVisibleButCannotBeSpentTwice() {
        var context = mock(PartContext.class);
        when(context.canRead()).thenReturn(true);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        var buffer = new EnergyBuffer(context, 80);
        buffer.restore(80);
        assertEquals(64, buffer.dispatch(64, offer -> {
            assertEquals(80, buffer.stored());
            assertEquals(16, buffer.available());
            assertEquals(0, buffer.dispatch(32, n -> n));
            assertThrows(IllegalStateException.class, () -> buffer.restore(0));
            assertEquals(16, buffer.extract(32, true));
            assertEquals(16, buffer.extract(32, false));
            when(context.revalidate()).thenReturn(false);
            return offer;
        }));
        assertEquals(0, buffer.stored());
        assertFalse(buffer.sending());
        verify(context).changed(Change.SAVE);
    }

    @Test
    void hardCapacityOnlyAcceptsWholePacketsAndKeepsTheHostsSaveKey() {
        var context = mock(PartContext.class);
        when(context.canRead()).thenReturn(true);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        var buffer = new EnergyBuffer(context, 100);
        assertEquals(0, buffer.receive(Long.MIN_VALUE, 1, true));
        assertEquals(0, buffer.receive(0, 1, true));
        assertEquals(3, buffer.receive(-32, Long.MAX_VALUE, false));
        assertEquals(0, buffer.stored());
        assertEquals(3, buffer.receive(-32, Long.MAX_VALUE, true));
        assertEquals(0, buffer.receive(5, 1, true));
        var tag = new net.minecraft.nbt.CompoundTag();
        buffer.save(tag, "stock");
        buffer.restore(0);
        buffer.load(tag, "stock");
        assertEquals(96, buffer.stored());
        assertThrows(IllegalStateException.class, () -> buffer.dispatch(4, amount -> 5));
        assertEquals(96, buffer.available());
        buffer.restore(Long.MAX_VALUE);
        assertEquals(100, buffer.stored());
        buffer.load(tag, "absent");
        assertEquals(0, buffer.stored());
        verify(context).changed(Change.SAVE);
    }

    @Test
    void signedHeatStopsAtNumericBoundsAndDetachedHostsRejectTransfers() {
        var context = mock(PartContext.class);
        var buffer = new EnergyBuffer(context);
        buffer.restore(4);
        assertEquals(0, buffer.insert(3, false));
        when(context.canRead()).thenReturn(true);
        assertEquals(-4, buffer.insert(-10, true));
        assertEquals(4, buffer.stored());
        when(context.canMutate()).thenReturn(true);
        assertEquals(0, buffer.insert(-10, false));
        assertEquals(4, buffer.stored());
        when(context.revalidate()).thenReturn(true);
        assertEquals(-4, buffer.insert(-10, false));
        assertEquals(0, buffer.stored());
        assertEquals(-3, buffer.extract(-3, true));
        assertEquals(0, buffer.stored());
        assertEquals(-3, buffer.extract(-3, false));
        assertEquals(Long.MAX_VALUE - 3, buffer.insert(Long.MAX_VALUE, false));
        assertEquals(0, buffer.insert(1, false));
        assertEquals(0, buffer.insert(Long.MIN_VALUE, false));
        assertEquals(0, buffer.extract(Long.MIN_VALUE, false));
        assertEquals(Long.MAX_VALUE, buffer.stored());
        assertEquals(5, buffer.extract(5, false));
        assertEquals(Long.MAX_VALUE - 5, buffer.stored());
        verify(context, times(4)).changed(Change.SAVE);
    }
}

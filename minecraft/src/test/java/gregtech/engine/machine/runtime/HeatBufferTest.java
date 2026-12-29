package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.engine.machine.HeatBuffer;
import org.junit.jupiter.api.Test;

class HeatBufferTest {
    @Test
    void signedHeatStopsAtNumericBoundsAndDetachedHostsRejectTransfers() {
        var context = mock(PartContext.class);
        var buffer = new HeatBuffer(context);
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

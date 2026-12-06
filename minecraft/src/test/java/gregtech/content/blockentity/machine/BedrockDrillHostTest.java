package gregtech.content.blockentity.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.content.block.OreHostStone;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link BedrockDrillControllerBlockEntity#hostStoneFor}. */
@ExtendWith(MockitoExtension.class)
class BedrockDrillHostTest {
    @Mock
    private IntFunction<OreHostStone> gtStoneHost;

    @Test
    void hostStoneForAlwaysReturnsNetherrackInNether() {
        assertEquals(OreHostStone.NETHERRACK, BedrockDrillControllerBlockEntity.hostStoneFor(true, 0, 19, gtStoneHost));
        assertEquals(
                OreHostStone.NETHERRACK, BedrockDrillControllerBlockEntity.hostStoneFor(true, 20, 19, gtStoneHost));
        verifyNoInteractions(gtStoneHost);
    }

    @Test
    void hostStoneForDelegatesInRangeIndexToGtStoneHost() {
        when(gtStoneHost.apply(0)).thenReturn(OreHostStone.GRANITE_BLACK);
        when(gtStoneHost.apply(2)).thenReturn(OreHostStone.BASALT);

        assertEquals(
                OreHostStone.GRANITE_BLACK, BedrockDrillControllerBlockEntity.hostStoneFor(false, 0, 3, gtStoneHost));
        assertEquals(OreHostStone.BASALT, BedrockDrillControllerBlockEntity.hostStoneFor(false, 2, 3, gtStoneHost));
        verify(gtStoneHost).apply(0);
        verify(gtStoneHost).apply(2);
    }

    @Test
    void hostStoneForAlternatesDeepslateAndStoneBeyondGtStoneRange() {
        assertEquals(OreHostStone.STONE, BedrockDrillControllerBlockEntity.hostStoneFor(false, 3, 3, gtStoneHost));
        assertEquals(OreHostStone.DEEPSLATE, BedrockDrillControllerBlockEntity.hostStoneFor(false, 4, 3, gtStoneHost));
        assertEquals(OreHostStone.DEEPSLATE, BedrockDrillControllerBlockEntity.hostStoneFor(false, -2, 3, gtStoneHost));
        assertEquals(OreHostStone.STONE, BedrockDrillControllerBlockEntity.hostStoneFor(false, -1, 3, gtStoneHost));
        verifyNoInteractions(gtStoneHost);
    }
}

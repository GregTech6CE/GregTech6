package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.content.block.OreDropPolicy.DropKind;
import org.junit.jupiter.api.Test;

class OreDropPolicyTest {
    @Test
    void dropKindMatrixCoversAllHostsAndPrioritizesSmallBeforeSediment() {
        for (OreHostStone host : OreHostStone.values()) {
            if (host.isBedrock()) {
                assertEquals(DropKind.NONE, OreDropPolicy.dropKind(false, host, false), host.id());
                assertEquals(DropKind.NONE, OreDropPolicy.dropKind(false, host, true), host.id());
                assertEquals(DropKind.NONE, OreDropPolicy.dropKind(true, host, false), host.id());
                assertEquals(DropKind.NONE, OreDropPolicy.dropKind(true, host, true), host.id());
            } else if (host.isSediment()) {
                // Normal sediment ores always drop themselves regardless of Silk Touch.
                assertEquals(DropKind.SELF_BLOCK, OreDropPolicy.dropKind(false, host, false), host.id());
                assertEquals(DropKind.SELF_BLOCK, OreDropPolicy.dropKind(false, host, true), host.id());
                // Small ores in sediment hosts stay on SmallOreDrops and never drop themselves.
                assertEquals(DropKind.SMALL_ORE, OreDropPolicy.dropKind(true, host, false), host.id());
                assertEquals(DropKind.SMALL_ORE, OreDropPolicy.dropKind(true, host, true), host.id());
            } else {
                assertEquals(DropKind.RAW_ORE, OreDropPolicy.dropKind(false, host, false), host.id());
                assertEquals(DropKind.SELF_BLOCK, OreDropPolicy.dropKind(false, host, true), host.id());
                assertEquals(DropKind.SMALL_ORE, OreDropPolicy.dropKind(true, host, false), host.id());
                assertEquals(DropKind.SMALL_ORE, OreDropPolicy.dropKind(true, host, true), host.id());
            }
        }
    }

    @Test
    void expDropMatrixSuppressesSilkTouchBedrockAndNormalSediments() {
        for (OreHostStone host : OreHostStone.values()) {
            assertEquals(0, OreDropPolicy.expDrop(false, host, true, b -> b - 1), host.id());
            assertEquals(0, OreDropPolicy.expDrop(true, host, true, b -> b - 1), host.id());
            if (host.isBedrock()) {
                assertEquals(0, OreDropPolicy.expDrop(false, host, false, b -> b - 1));
                assertEquals(0, OreDropPolicy.expDrop(true, host, false, b -> b - 1));
            } else if (host.isSediment()) {
                assertEquals(0, OreDropPolicy.expDrop(false, host, false, b -> b - 1), host.id());
                assertEquals(1, OreDropPolicy.expDrop(true, host, false, b -> 0), host.id());
                assertEquals(3, OreDropPolicy.expDrop(true, host, false, b -> b - 1), host.id());
            } else if (host == OreHostStone.END_STONE) {
                assertEquals(2, OreDropPolicy.expDrop(false, host, false, b -> 0));
                assertEquals(5, OreDropPolicy.expDrop(false, host, false, b -> b - 1));
            } else {
                assertEquals(0, OreDropPolicy.expDrop(false, host, false, b -> 0), host.id());
                assertEquals(1, OreDropPolicy.expDrop(false, host, false, b -> b - 1), host.id());
                assertEquals(1, OreDropPolicy.expDrop(true, host, false, b -> 0), host.id());
                assertEquals(3, OreDropPolicy.expDrop(true, host, false, b -> b - 1), host.id());
            }
        }
    }

    @Test
    void rawOreCountScalesWithFortune() {
        assertEquals(1, OreDropPolicy.rawOreCount(0, b -> 0));
        assertEquals(1, OreDropPolicy.rawOreCount(0, b -> b - 1));
        assertEquals(1, OreDropPolicy.rawOreCount(-2, b -> b - 1));
        assertEquals(1, OreDropPolicy.rawOreCount(3, b -> 0));
        assertEquals(4, OreDropPolicy.rawOreCount(3, b -> b - 1));
    }
}

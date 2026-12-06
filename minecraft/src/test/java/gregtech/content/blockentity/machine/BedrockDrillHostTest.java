package gregtech.content.blockentity.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.MaterialCatalogSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BedrockDrillHostTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    @Test
    void netherAlwaysProducesNetherrackHost() {
        for (int i = 0; i < StoneType.values().length + 2; i++) {
            assertEquals(OreHostStone.NETHERRACK, BedrockDrillControllerBlockEntity.hostStoneFor(true, i));
        }
    }

    @Test
    void overworldCyclesThroughStoneTypesAndVanillaParityHosts() {
        StoneType[] types = StoneType.values();
        for (int i = 0; i < types.length; i++) {
            OreHostStone host = BedrockDrillControllerBlockEntity.hostStoneFor(false, i);
            assertEquals(OreHostStone.of(types[i]), host);
            assertEquals(types[i], host.stoneType());
        }
        int base = types.length;
        assertEquals(
                base % 2 == 0 ? OreHostStone.DEEPSLATE : OreHostStone.STONE,
                BedrockDrillControllerBlockEntity.hostStoneFor(false, base));
        assertEquals(
                (base + 1) % 2 == 0 ? OreHostStone.DEEPSLATE : OreHostStone.STONE,
                BedrockDrillControllerBlockEntity.hostStoneFor(false, base + 1));
    }
}

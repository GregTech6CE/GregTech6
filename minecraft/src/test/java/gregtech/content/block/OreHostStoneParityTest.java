package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import gregtech.content.block.stone.RetiredStoneIds;
import gregtech.engine.resource.ProceduralModels;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class OreHostStoneParityTest {
    @Test
    void prismarineHostsAreRemovedWithoutLegacySaveShims() {
        assertNoHost("stone_prismarine_light");
        assertNoHost("stone_prismarine_dark");
        assertEquals(OreHostStone.STONE, OreHostStone.byId("stone_prismarine_light"));
        assertEquals(OreHostStone.STONE, OreHostStone.byId("stone_prismarine_dark"));
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_light"));
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_dark"));
    }

    @Test
    void everyProceduralStoneSpecHasMatchingOreHostStone() {
        for (ProceduralModels.StoneSpec spec : ProceduralModels.stoneSpecs()) {
            OreHostStone host = OreHostStone.byId(spec.registryId());
            assertNotEquals(OreHostStone.STONE, host, spec.registryId());
            assertEquals(spec.registryId(), host.id());
        }
    }

    private static void assertNoHost(String id) {
        assertFalse(
                Arrays.stream(OreHostStone.values()).anyMatch(h -> h.id().equals(id)),
                "Retired host still present: " + id);
    }
}

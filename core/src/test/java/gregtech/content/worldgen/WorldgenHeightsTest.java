package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorldgenHeightsTest {
    @Test
    void legacyOverworldRemapUsesSeparateVeinAndStratumFloors() {
        assertEquals(-48, WorldgenHeights.legacyHeight("minecraft:overworld", 0));
        assertEquals(40, WorldgenHeights.legacyHeight("minecraft:overworld", 40));
        assertEquals(64, WorldgenHeights.legacyHeight("minecraft:overworld", 64));
        assertEquals(0, WorldgenHeights.legacyHeight("minecraft:the_nether", 0));
        assertEquals(-64, WorldgenHeights.overworldHeight(0, WorldgenHeights.STRATUM_ORE_FLOOR));
    }

    @Test
    void legacySmallOreEndsBeforeItsUpperBound() {
        MaterialTestFixture.ensureInitialized();
        var ore = new GTOreVeins.SmallOre("sample", 40, 41, 2, Materials.Copper, GTOreVeins.Distribution.LEGACY);
        var heights = ore.heights("minecraft:the_nether", 0, 127);
        assertEquals(new GTOreVeins.HeightRange(40, 40), heights);
        assertEquals(40, ore.distribution().sample(heights.min(), heights.max(), bound -> bound - 1));
        assertTrue(ore.heights("minecraft:the_nether", 41, 127).isEmpty());
    }

    @Test
    void coltanDistanceAvoidsIntOverflowForDistantChunks() {
        var center = new SpecialOreDeposits.ColtanCenter(0, 0);
        assertEquals(1_800_000_000_000_000L, center.distanceSquaredTo(-30_000_000, 30_000_000));
        assertEquals(SpecialOreDeposits.coltanCenter(42L), SpecialOreDeposits.coltanCenter(42L));
    }

    @Test
    void derivedBedrockKeepsHistoricalDeposits() {
        MaterialTestFixture.ensureInitialized();
        var deposits = OreSourceCatalog.current()
                .bedrockOres("minecraft:overworld", OreSourceCatalog.Geology.WITH_VANILLA_ORES);
        var names = new HashSet<String>();
        for (var deposit : deposits) assertTrue(names.add(deposit.name()));
        assertTrue(names.containsAll(List.of(
                "hematite",
                "sphalerite",
                "pentlandite",
                "bauxite",
                "cassiterite",
                "chalcopyrite",
                "gold_a",
                "gold_b",
                "chromite")));
    }
}

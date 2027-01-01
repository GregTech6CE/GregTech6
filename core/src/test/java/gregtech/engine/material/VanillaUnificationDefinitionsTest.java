package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.prefix.BlockPrefixRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

class VanillaUnificationDefinitionsTest {
    @Test
    void vanillaOreFormKeepsTheHost() {
        assertEquals("oreDeepslate", VanillaUnificationDefinitions.vanillaOreForm("deepslate_iron_ore"));
        assertEquals("oreNetherrack", VanillaUnificationDefinitions.vanillaOreForm("nether_quartz_ore"));
        assertEquals("oreNetherrack", VanillaUnificationDefinitions.vanillaOreForm("nether_gold_ore"));
        assertEquals("oreVanillastone", VanillaUnificationDefinitions.vanillaOreForm("iron_ore"));
        assertEquals("oreNetherrack", VanillaUnificationDefinitions.vanillaOreForm("ancient_debris"));
    }

    @Test
    void extraPrefixesExposeSecondaryForms() {
        assertEquals(List.of(MaterialPrefix.plateGem), VanillaUnificationDefinitions.extraPrefixes("glass_pane"));
        assertTrue(VanillaUnificationDefinitions.extraPrefixes("iron_ore").isEmpty());
    }

    @Test
    void prismarineRetainsNativeIngotGemAndBlockWeights() {
        MaterialTestFixture.ensureInitialized();
        var entries = VanillaUnificationDefinitions.entries();
        assertTrue(entries.contains(new VanillaUnificationDefinitions.Entry(
                "prismarine_shard", MaterialPrefix.ingot, "Prismarine", GTValues.U)));
        assertTrue(entries.contains(new VanillaUnificationDefinitions.Entry(
                "prismarine_crystals", MaterialPrefix.gem, "Prismarine", GTValues.U)));
        var target = VanillaUnificationDefinitions.blockTarget("prismarine");
        assertEquals("Prismarine", target.materialName());
        assertEquals(4 * GTValues.U, weight("prismarine"));
        assertEquals(
                weight("prismarine"),
                BlockPrefixRegistry.byName(target.blockPrefix()).getMaterialWeight());
        assertEquals(9 * GTValues.U, BlockPrefixRegistry.byName("blockIngot").getMaterialWeight());
    }

    @Test
    void stoneRowsCarryTheBlockWeight() {
        for (var path : List.of(
                "stone",
                "cobblestone",
                "mossy_cobblestone",
                "granite",
                "diorite",
                "andesite",
                "basalt",
                "deepslate",
                "cobbled_deepslate",
                "tuff")) assertEquals(9 * GTValues.U, weight(path), path);
    }

    private static long weight(String itemPath) {
        return VanillaUnificationDefinitions.entries().stream()
                .filter(entry -> entry.itemPath().equals(itemPath))
                .findFirst()
                .orElseThrow()
                .amount();
    }
}

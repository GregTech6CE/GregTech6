package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorldgenInfoAliasesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    private static final List<String> EXPECTED_SUBTYPES = List.of("stone", "sand", "red_sand", "gravel", "mud");

    private static final class RecordingSink implements WorldgenInfoData.AliasSink {
        final List<String> catalogHosts = new ArrayList<>();
        final List<GTMaterial> raws = new ArrayList<>();
        final List<GTMaterial> crushed = new ArrayList<>();
        final List<GTMaterial> smalls = new ArrayList<>();
        final List<String> explicit = new ArrayList<>();

        @Override
        public void addCatalogOre(GTMaterial material, OreHostStone host) {
            catalogHosts.add(host.id());
        }

        @Override
        public void addRaw(GTMaterial material) {
            raws.add(material);
        }

        @Override
        public void addCrushed(GTMaterial material) {
            crushed.add(material);
        }

        @Override
        public void addSmallOre(GTMaterial material) {
            smalls.add(material);
        }

        @Override
        public void addExplicitBlock(String blockId) {
            explicit.add(blockId);
        }
    }

    @Test
    void catalogHostsMatchStonePlusFourSedimentsOnly() {
        assertEquals(
                List.of(
                        OreHostStone.STONE,
                        OreHostStone.SAND,
                        OreHostStone.RED_SAND,
                        OreHostStone.GRAVEL,
                        OreHostStone.MUD),
                OreHostStone.CATALOG_HOSTS);
        assertFalse(OreHostStone.CATALOG_HOSTS.contains(OreHostStone.BASALT));
        assertFalse(OreHostStone.CATALOG_HOSTS.contains(OreHostStone.BEDROCK));
    }

    @Test
    void stratumAndMixedVeinAliasesCoverCatalogSubtypesWithoutHiddenRocks() {
        var ordinary = new RecordingSink();
        WorldgenInfoData.collectOreAliases(OreMaterials.Tetrahedrite, "", ordinary);
        assertEquals(EXPECTED_SUBTYPES, ordinary.catalogHosts);
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.raws);
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.smalls);
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.crushed);

        var rockOre = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Salt, "gt6ce:block_ore_salt", rockOre);
        assertTrue(rockOre.catalogHosts.isEmpty());
        assertEquals(List.of(Materials.Salt), rockOre.raws);

        var vanilla = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Iron, "minecraft:iron_ore", vanilla);
        assertTrue(vanilla.catalogHosts.isEmpty());
        assertEquals(List.of("minecraft:iron_ore"), vanilla.explicit);
    }

    @Test
    void specialSitesAndBedrockAliasesCoverCatalogSubtypesAndDeduplicateMaterials() {
        var site = new RecordingSink();
        WorldgenInfoData.collectSpecialSiteAliases(List.of(OreMaterials.Coltan, OreMaterials.Coltan), site);
        assertEquals(EXPECTED_SUBTYPES, site.catalogHosts);
        assertEquals(List.of(OreMaterials.Coltan), site.raws);
        assertEquals(List.of(OreMaterials.Coltan), site.crushed);

        var bedrock = new RecordingSink();
        WorldgenInfoData.collectBedrockAliases(Materials.Iron, bedrock);
        assertEquals(EXPECTED_SUBTYPES, bedrock.catalogHosts);
        assertEquals(List.of(Materials.Iron), bedrock.raws);
    }
}

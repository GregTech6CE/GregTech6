package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import gregtech.content.material.MaterialCatalogSupport;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.content.material.generated.OreMaterials;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorldgenInfoAliasesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialCatalogSupport.ensureInitialized();
    }

    private static final List<String> EXPECTED_SUBTYPES = List.of("stone", "sand", "red_sand", "gravel", "mud");

    private static final class RecordingSink implements WorldgenInfoData.AliasSink {
        final Map<GTMaterial, List<String>> catalogHosts = new LinkedHashMap<>();
        final List<GTMaterial> raws = new ArrayList<>();
        final List<GTMaterial> crushed = new ArrayList<>();
        final List<GTMaterial> smalls = new ArrayList<>();
        final List<String> explicit = new ArrayList<>();

        @Override
        public void addCatalogOre(GTMaterial material, OreHostStone host) {
            catalogHosts.computeIfAbsent(material, key -> new ArrayList<>()).add(host.id());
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

        List<String> hostsFor(GTMaterial material) {
            return catalogHosts.getOrDefault(material, List.of());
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
    void stratumAndMixedVeinAliasesCoverCatalogSubtypesSeamsAndVanillaBlocks() {
        var ordinary = new RecordingSink();
        WorldgenInfoData.collectOreAliases(OreMaterials.Tetrahedrite, "", ordinary);
        assertEquals(EXPECTED_SUBTYPES, ordinary.hostsFor(OreMaterials.Tetrahedrite));
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.raws);
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.smalls);
        assertEquals(List.of(OreMaterials.Tetrahedrite), ordinary.crushed);
        assertTrue(ordinary.explicit.isEmpty());

        var anthracite = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Coal, "gt6ce:block_ore_anthracite", anthracite);
        assertEquals(EXPECTED_SUBTYPES, anthracite.hostsFor(Materials.Coal));
        assertEquals(List.of(Materials.Coal), anthracite.raws);
        assertEquals(List.of(Materials.Coal), anthracite.crushed);
        assertTrue(anthracite.smalls.isEmpty());
        assertEquals(
                List.of("minecraft:coal_ore", "minecraft:deepslate_coal_ore", "minecraft:coal"), anthracite.explicit);

        var lignite = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Lignite, "gt6ce:block_ore_lignite", lignite);
        assertEquals(EXPECTED_SUBTYPES, lignite.hostsFor(Materials.Lignite));
        assertEquals(List.of(Materials.Lignite), lignite.raws);
        assertEquals(List.of(Materials.Lignite), lignite.crushed);

        var oilShale = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.OilShale, "gt6ce:block_ore_oil", oilShale);
        assertEquals(EXPECTED_SUBTYPES, oilShale.hostsFor(Materials.OilShale));
        assertEquals(List.of(Materials.OilShale), oilShale.raws);
        assertEquals(List.of(Materials.OilShale), oilShale.crushed);

        var vanilla = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Iron, "minecraft:iron_ore", vanilla);
        assertEquals(EXPECTED_SUBTYPES, vanilla.hostsFor(Materials.Iron));
        assertEquals(List.of(Materials.Iron), vanilla.raws);
        assertEquals(List.of(Materials.Iron), vanilla.crushed);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"), vanilla.explicit);
    }

    @Test
    void hematiteBridgesIronCatalogOresRawAndVanillaItemsAcrossAllViewerPages() {
        var vein = new RecordingSink();
        WorldgenInfoData.collectOreAliases(Materials.Hematite, "", vein);
        assertEquals(EXPECTED_SUBTYPES, vein.hostsFor(Materials.Hematite));
        assertEquals(EXPECTED_SUBTYPES, vein.hostsFor(Materials.Iron));
        assertEquals(List.of(Materials.Hematite, Materials.Iron), vein.raws);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"), vein.explicit);

        var site = new RecordingSink();
        WorldgenInfoData.collectSpecialSiteAliases(List.of(Materials.Hematite), site);
        assertEquals(EXPECTED_SUBTYPES, site.hostsFor(Materials.Hematite));
        assertEquals(EXPECTED_SUBTYPES, site.hostsFor(Materials.Iron));
        assertEquals(List.of(Materials.Hematite, Materials.Iron), site.raws);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"), site.explicit);

        var bedrock = new RecordingSink();
        WorldgenInfoData.collectBedrockAliases(Materials.Hematite, bedrock);
        assertEquals(EXPECTED_SUBTYPES, bedrock.hostsFor(Materials.Hematite));
        assertEquals(EXPECTED_SUBTYPES, bedrock.hostsFor(Materials.Iron));
        assertEquals(List.of(Materials.Hematite, Materials.Iron), bedrock.raws);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"), bedrock.explicit);
    }

    @Test
    void vanillaMaterialAliasesCoverOverworldAndNetherOres() {
        assertEquals(
                List.of("minecraft:copper_ore", "minecraft:deepslate_copper_ore", "minecraft:raw_copper"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Copper));
        assertEquals(
                List.of(
                        "minecraft:gold_ore",
                        "minecraft:deepslate_gold_ore",
                        "minecraft:nether_gold_ore",
                        "minecraft:raw_gold"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Gold));
        assertEquals(
                List.of("minecraft:redstone_ore", "minecraft:deepslate_redstone_ore", "minecraft:redstone"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Redstone));
        assertEquals(
                List.of("minecraft:lapis_ore", "minecraft:deepslate_lapis_ore", "minecraft:lapis_lazuli"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Lapis));
        assertEquals(
                List.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:diamond"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Diamond));
        assertEquals(
                List.of("minecraft:emerald_ore", "minecraft:deepslate_emerald_ore", "minecraft:emerald"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.Emerald));
        assertEquals(
                List.of("minecraft:nether_quartz_ore", "minecraft:quartz"),
                WorldgenInfoData.vanillaMaterialAliases(Materials.NetherQuartz));
        assertEquals(
                List.of("minecraft:ancient_debris"), WorldgenInfoData.vanillaMaterialAliases(Materials.AncientDebris));
        assertEquals(List.of("minecraft:glowstone"), WorldgenInfoData.vanillaMaterialAliases(Materials.Glowstone));
    }

    @Test
    void smallOreAndSpecialSiteAliasesCoverCatalogSubtypesAndDeduplicateMaterials() {
        var site = new RecordingSink();
        WorldgenInfoData.collectSpecialSiteAliases(
                List.of(OreMaterials.Coltan, OreMaterials.Coltan, Materials.NetherQuartz), site);
        assertEquals(EXPECTED_SUBTYPES, site.hostsFor(OreMaterials.Coltan));
        assertEquals(EXPECTED_SUBTYPES, site.hostsFor(Materials.NetherQuartz));
        assertEquals(List.of(OreMaterials.Coltan, Materials.NetherQuartz), site.raws);
        assertEquals(List.of(OreMaterials.Coltan, Materials.NetherQuartz), site.crushed);
        assertEquals(List.of("minecraft:nether_quartz_ore", "minecraft:quartz"), site.explicit);

        var small = new RecordingSink();
        var smallMaterials = List.of(
                Materials.Tin,
                Materials.Zinc,
                Materials.Bismuth,
                Materials.Platinum,
                CompoundMaterials.Eudialyte,
                Materials.Tanzanite,
                Materials.Diamond);
        WorldgenInfoData.collectSmallOreAliases(smallMaterials, small);
        for (GTMaterial material : smallMaterials) {
            assertEquals(EXPECTED_SUBTYPES, small.hostsFor(material));
        }
        assertEquals(smallMaterials, small.raws);
        assertEquals(smallMaterials, small.crushed);
        assertEquals(
                List.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:diamond"),
                small.explicit);

        var bedrock = new RecordingSink();
        WorldgenInfoData.collectBedrockAliases(Materials.AncientDebris, bedrock);
        assertEquals(EXPECTED_SUBTYPES, bedrock.hostsFor(Materials.AncientDebris));
        assertEquals(List.of(Materials.AncientDebris), bedrock.raws);
        assertEquals(List.of("minecraft:ancient_debris"), bedrock.explicit);
    }
}

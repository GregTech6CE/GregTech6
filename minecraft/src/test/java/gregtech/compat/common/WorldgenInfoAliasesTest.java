package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link WorldgenInfoData} alias helpers. */
@ExtendWith(MockitoExtension.class)
class WorldgenInfoAliasesTest {
    @Mock
    private WorldgenInfoData.AliasSink sink;

    private static GTMaterial material(String name) {
        GTMaterial m = mock(GTMaterial.class);
        when(m.resolve()).thenReturn(m);
        when(m.getName()).thenReturn(name);
        return m;
    }

    @Test
    void catalogHostsContainStoneAndFourLooseSedimentsOnly() {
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
        assertTrue(OreHostStone.NON_BEDROCK_HOSTS.contains(OreHostStone.LIMESTONE));
        assertTrue(OreHostStone.NON_BEDROCK_HOSTS.contains(OreHostStone.DEEPSLATE));
        assertFalse(OreHostStone.NON_BEDROCK_HOSTS.contains(OreHostStone.BEDROCK));
    }

    @Test
    void vanillaMaterialAliasesMapOverworldAndNetherMaterials() {
        assertEquals(
                List.of("minecraft:coal_ore", "minecraft:deepslate_coal_ore", "minecraft:coal"),
                WorldgenInfoData.vanillaMaterialAliases(material("Coal")));
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"),
                WorldgenInfoData.vanillaMaterialAliases(material("Iron")));
        assertEquals(
                List.of("minecraft:copper_ore", "minecraft:deepslate_copper_ore", "minecraft:raw_copper"),
                WorldgenInfoData.vanillaMaterialAliases(material("Copper")));
        assertEquals(
                List.of(
                        "minecraft:gold_ore",
                        "minecraft:deepslate_gold_ore",
                        "minecraft:nether_gold_ore",
                        "minecraft:raw_gold"),
                WorldgenInfoData.vanillaMaterialAliases(material("Gold")));
        assertEquals(
                List.of("minecraft:nether_quartz_ore", "minecraft:quartz"),
                WorldgenInfoData.vanillaMaterialAliases(material("NetherQuartz")));
        assertEquals(
                List.of("minecraft:ancient_debris"),
                WorldgenInfoData.vanillaMaterialAliases(material("AncientDebris")));
        assertEquals(List.of("minecraft:glowstone"), WorldgenInfoData.vanillaMaterialAliases(material("Glowstone")));
        assertEquals(List.of(), WorldgenInfoData.vanillaMaterialAliases(material("Tetrahedrite")));
    }

    @Test
    void collectOreAliasesEmitsRawAllRockHostsSmallHostsAndCrushedForOrdinaryOre() {
        GTMaterial tetra = material("Tetrahedrite");

        WorldgenInfoData.collectOreAliases(tetra, "", sink, () -> material("Iron"));

        verify(sink).addRaw(tetra);
        verify(sink).addCatalogOres(tetra, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addSmallOres(tetra, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addCrushed(tetra);
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectOreAliasesEmitsExplicitRockOreBlockAndKeepsFringeSmallHosts() {
        GTMaterial coal = material("Coal");

        WorldgenInfoData.collectOreAliases(coal, "gt6ce:block_ore_anthracite", sink, () -> material("Iron"));

        verify(sink).addRaw(coal);
        verify(sink).addCatalogOres(coal, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addSmallOres(coal, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addCrushed(coal);
        verify(sink).addExplicitBlock("gt6ce:block_ore_anthracite");
        verify(sink).addExplicitBlock("minecraft:coal_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_coal_ore");
        verify(sink).addExplicitBlock("minecraft:coal");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectOreAliasesSkipsSmallOreForVanillaBlocksAndEmitsVanillaBlocksWithoutDuplicates() {
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(iron, "minecraft:iron_ore", sink, () -> iron);

        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink, never()).addSmallOres(iron, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addCrushed(iron);
        verify(sink, times(1)).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectOreAliasesEmitsCustomVanillaBlockIdNotInDefaultList() {
        GTMaterial custom = material("CustomOre");

        WorldgenInfoData.collectOreAliases(custom, "minecraft:gilded_blackstone", sink, () -> material("Iron"));

        verify(sink).addExplicitBlock("minecraft:gilded_blackstone");
        verify(sink, never()).addSmallOres(custom, OreHostStone.NON_BEDROCK_HOSTS);
    }

    @Test
    void collectOreAliasesBridgesIronAliasesForHematite() {
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(hematite, "", sink, () -> iron);

        verify(sink).addRaw(hematite);
        verify(sink).addCatalogOres(hematite, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addSmallOres(hematite, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addCrushed(hematite);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectSpecialSiteAliasesDeduplicatesMaterialsAndBridgesHematite() {
        GTMaterial coltan = material("Coltan");
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectSpecialSiteAliases(List.of(coltan, coltan, hematite), sink, () -> iron);

        verify(sink, times(1)).addCatalogOres(coltan, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink, times(1)).addRaw(coltan);
        verify(sink, times(1)).addCrushed(coltan);
        verify(sink).addCatalogOres(hematite, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addRaw(hematite);
        verify(sink).addCrushed(hematite);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectSmallOreAliasesDeduplicatesAndAddsAllHostVariantsAndVanillaAliases() {
        GTMaterial diamond = material("Diamond");

        WorldgenInfoData.collectSmallOreAliases(List.of(diamond, diamond), sink, () -> material("Iron"));

        verify(sink, times(1)).addCatalogOres(diamond, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink, times(1)).addSmallOres(diamond, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink, times(1)).addRaw(diamond);
        verify(sink, times(1)).addCrushed(diamond);
        verify(sink).addExplicitBlock("minecraft:diamond_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_diamond_ore");
        verify(sink).addExplicitBlock("minecraft:diamond");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectBedrockAliasesEmitsRawAllHostsVanillaAndIronBridgeWithoutCrushedOrSmall() {
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectBedrockAliases(hematite, sink, () -> iron);

        verify(sink).addRaw(hematite);
        verify(sink).addCatalogOres(hematite, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.NON_BEDROCK_HOSTS);
        verify(sink).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void veinAliasHostsNarrowIntrusiveVeinsAndWholeRockLayersOutOfSediments() {
        GTMaterial mat = material("Cassiterite");
        var intrusive = new gregtech.content.worldgen.GTOreVeins.OreVein(
                "cassiterite",
                -32,
                64,
                40,
                4,
                20,
                mat,
                mat,
                mat,
                mat,
                gregtech.api.addon.worldgen.HeightCoordinates.ABSOLUTE,
                160,
                List.of("GraniteBlack", "GraniteRed"),
                List.of(mat),
                gregtech.content.worldgen.GTOreVeins.DepositKind.VEIN);
        var intrusiveHosts =
                WorldgenInfoData.veinAliasHosts(gregtech.api.addon.worldgen.OreVeinDeclaration.OVERWORLD, intrusive);
        assertEquals(
                List.of(
                        OreHostStone.GRANITE_BLACK,
                        OreHostStone.GRANITE_RED,
                        OreHostStone.STONE,
                        OreHostStone.DEEPSLATE),
                intrusiveHosts);
        for (var sediment : OreHostStone.SEDIMENTS) {
            org.junit.jupiter.api.Assertions.assertFalse(intrusiveHosts.contains(sediment));
        }
        org.junit.jupiter.api.Assertions.assertFalse(intrusiveHosts.contains(OreHostStone.SANDSTONE));

        var layer = new gregtech.content.worldgen.GTOreVeins.OreVein(
                "coal",
                16,
                80,
                40,
                4,
                24,
                mat,
                mat,
                mat,
                mat,
                gregtech.api.addon.worldgen.HeightCoordinates.ABSOLUTE,
                160,
                List.of(),
                List.of(mat),
                gregtech.content.worldgen.GTOreVeins.DepositKind.LAYER);
        var layerHosts =
                WorldgenInfoData.veinAliasHosts(gregtech.api.addon.worldgen.OreVeinDeclaration.OVERWORLD, layer);
        assertEquals(List.of(OreHostStone.STONE, OreHostStone.DEEPSLATE), layerHosts);

        var endHosts = WorldgenInfoData.veinAliasHosts(
                gregtech.api.addon.worldgen.OreVeinDeclaration.END,
                new gregtech.content.worldgen.GTOreVeins.OreVein("cassiterite", 10, 60, 40, 4, 20, mat, mat, mat, mat));
        assertEquals(List.of(OreHostStone.END_STONE), endHosts);

        // Whole-rock layer alias emission skips fringe small ores.
        WorldgenInfoData.collectOreAliases(
                mat, "gt6ce:block_ore_anthracite", layerHosts, false, sink, () -> material("Iron"));
        verify(sink).addRaw(mat);
        verify(sink).addCatalogOres(mat, layerHosts);
        verify(sink).addCrushed(mat);
        verify(sink).addExplicitBlock("gt6ce:block_ore_anthracite");
        verifyNoMoreInteractions(sink);
    }
}

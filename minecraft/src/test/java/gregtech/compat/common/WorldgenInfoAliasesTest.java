package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void collectOreAliasesEmitsRawCatalogSmallAndCrushedForOrdinaryOre() {
        GTMaterial tetra = material("Tetrahedrite");

        WorldgenInfoData.collectOreAliases(tetra, "", sink, () -> material("Iron"));

        verify(sink).addRaw(tetra);
        verify(sink).addCatalogOres(tetra, OreHostStone.CATALOG_HOSTS);
        verify(sink).addSmallOre(tetra);
        verify(sink).addCrushed(tetra);
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectOreAliasesSkipsSmallOreForSeamBlocksAndEmitsVanillaBlocksWithoutDuplicates() {
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(iron, "minecraft:iron_ore", sink, () -> iron);

        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.CATALOG_HOSTS);
        verify(sink, never()).addSmallOre(iron);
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
        verify(sink, never()).addSmallOre(custom);
    }

    @Test
    void collectOreAliasesBridgesIronAliasesForHematite() {
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(hematite, "", sink, () -> iron);

        verify(sink).addRaw(hematite);
        verify(sink).addCatalogOres(hematite, OreHostStone.CATALOG_HOSTS);
        verify(sink).addSmallOre(hematite);
        verify(sink).addCrushed(hematite);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.CATALOG_HOSTS);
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

        verify(sink, times(1)).addCatalogOres(coltan, OreHostStone.CATALOG_HOSTS);
        verify(sink, times(1)).addRaw(coltan);
        verify(sink, times(1)).addCrushed(coltan);
        verify(sink).addCatalogOres(hematite, OreHostStone.CATALOG_HOSTS);
        verify(sink).addRaw(hematite);
        verify(sink).addCrushed(hematite);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.CATALOG_HOSTS);
        verify(sink).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectSmallOreAliasesDeduplicatesAndAddsVanillaAliases() {
        GTMaterial diamond = material("Diamond");

        WorldgenInfoData.collectSmallOreAliases(List.of(diamond, diamond), sink, () -> material("Iron"));

        verify(sink, times(1)).addCatalogOres(diamond, OreHostStone.CATALOG_HOSTS);
        verify(sink, times(1)).addRaw(diamond);
        verify(sink, times(1)).addCrushed(diamond);
        verify(sink).addExplicitBlock("minecraft:diamond_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_diamond_ore");
        verify(sink).addExplicitBlock("minecraft:diamond");
        verifyNoMoreInteractions(sink);
    }

    @Test
    void collectBedrockAliasesEmitsRawCatalogVanillaAndIronBridgeWithoutCrushedOrSmall() {
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectBedrockAliases(hematite, sink, () -> iron);

        verify(sink).addRaw(hematite);
        verify(sink).addCatalogOres(hematite, OreHostStone.CATALOG_HOSTS);
        verify(sink).addRaw(iron);
        verify(sink).addCatalogOres(iron, OreHostStone.CATALOG_HOSTS);
        verify(sink).addExplicitBlock("minecraft:iron_ore");
        verify(sink).addExplicitBlock("minecraft:deepslate_iron_ore");
        verify(sink).addExplicitBlock("minecraft:raw_iron");
        verifyNoMoreInteractions(sink);
    }
}

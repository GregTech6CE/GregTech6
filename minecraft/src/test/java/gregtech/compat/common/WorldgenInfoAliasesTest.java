package gregtech.compat.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreHostStone;
import gregtech.content.worldgen.GTOreVeins;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link WorldgenInfoData} alias collection and host-stone selection. */
class WorldgenInfoAliasesTest {
    private int nextMaterialId = 1;

    private GTMaterial material(String name) {
        return new GTMaterial(nextMaterialId++, name, name, 0);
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
        var sink = new RecordingAliasSink();
        GTMaterial tetra = material("Tetrahedrite");

        WorldgenInfoData.collectOreAliases(tetra, "", sink, () -> material("Iron"));

        assertEquals(List.of(tetra), sink.raw);
        assertEquals(List.of(tetra), sink.crushed);
        assertEquals(hostEntries(tetra, OreHostStone.NON_BEDROCK_HOSTS), sink.catalogOres);
        assertEquals(hostEntries(tetra, OreHostStone.NON_BEDROCK_HOSTS), sink.smallOres);
        assertEquals(List.of(), sink.explicitBlocks);
    }

    @Test
    void collectOreAliasesEmitsExplicitRockOreBlockAndKeepsFringeSmallHosts() {
        var sink = new RecordingAliasSink();
        GTMaterial coal = material("Coal");

        WorldgenInfoData.collectOreAliases(coal, "gt6ce:block_ore_anthracite", sink, () -> material("Iron"));

        assertEquals(List.of(coal), sink.raw);
        assertEquals(List.of(coal), sink.crushed);
        assertEquals(hostEntries(coal, OreHostStone.NON_BEDROCK_HOSTS), sink.catalogOres);
        assertEquals(hostEntries(coal, OreHostStone.NON_BEDROCK_HOSTS), sink.smallOres);
        assertEquals(
                List.of(
                        "gt6ce:block_ore_anthracite",
                        "minecraft:coal_ore",
                        "minecraft:deepslate_coal_ore",
                        "minecraft:coal"),
                sink.explicitBlocks);
    }

    @Test
    void collectOreAliasesSkipsSmallOreForVanillaBlocksAndEmitsVanillaBlocksWithoutDuplicates() {
        var sink = new RecordingAliasSink();
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(iron, "minecraft:iron_ore", sink, () -> iron);

        assertEquals(List.of(iron), sink.raw);
        assertEquals(List.of(iron), sink.crushed);
        assertEquals(hostEntries(iron, OreHostStone.NON_BEDROCK_HOSTS), sink.catalogOres);
        assertEquals(List.of(), sink.smallOres);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"),
                sink.explicitBlocks);
    }

    @Test
    void collectOreAliasesEmitsCustomVanillaBlockIdNotInDefaultList() {
        var sink = new RecordingAliasSink();
        GTMaterial custom = material("CustomOre");

        WorldgenInfoData.collectOreAliases(custom, "minecraft:gilded_blackstone", sink, () -> material("Iron"));

        assertEquals(List.of(custom), sink.raw);
        assertEquals(List.of(custom), sink.crushed);
        assertEquals(hostEntries(custom, OreHostStone.NON_BEDROCK_HOSTS), sink.catalogOres);
        assertEquals(List.of(), sink.smallOres);
        assertEquals(List.of("minecraft:gilded_blackstone"), sink.explicitBlocks);
    }

    @Test
    void collectOreAliasesBridgesIronAliasesForHematite() {
        var sink = new RecordingAliasSink();
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectOreAliases(hematite, "", sink, () -> iron);

        assertEquals(List.of(hematite, iron), sink.raw);
        assertEquals(List.of(hematite), sink.crushed);
        assertEquals(
                concat(
                        hostEntries(hematite, OreHostStone.NON_BEDROCK_HOSTS),
                        hostEntries(iron, OreHostStone.NON_BEDROCK_HOSTS)),
                sink.catalogOres);
        assertEquals(hostEntries(hematite, OreHostStone.NON_BEDROCK_HOSTS), sink.smallOres);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"),
                sink.explicitBlocks);
    }

    @Test
    void collectSpecialSiteAliasesDeduplicatesMaterialsAndBridgesHematite() {
        var sink = new RecordingAliasSink();
        GTMaterial coltan = material("Coltan");
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectSpecialSiteAliases(List.of(coltan, coltan, hematite), sink, () -> iron);

        assertEquals(List.of(coltan, hematite, iron), sink.raw);
        assertEquals(List.of(coltan, hematite), sink.crushed);
        assertEquals(
                concat(
                        hostEntries(coltan, OreHostStone.NON_BEDROCK_HOSTS),
                        hostEntries(hematite, OreHostStone.NON_BEDROCK_HOSTS),
                        hostEntries(iron, OreHostStone.NON_BEDROCK_HOSTS)),
                sink.catalogOres);
        assertEquals(List.of(), sink.smallOres);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"),
                sink.explicitBlocks);
    }

    @Test
    void collectSmallOreAliasesDeduplicatesAndAddsAllHostVariantsAndVanillaAliases() {
        var sink = new RecordingAliasSink();
        GTMaterial diamond = material("Diamond");

        WorldgenInfoData.collectSmallOreAliases(List.of(diamond, diamond), sink, () -> material("Iron"));

        assertEquals(List.of(diamond), sink.raw);
        assertEquals(List.of(diamond), sink.crushed);
        assertEquals(hostEntries(diamond, OreHostStone.NON_BEDROCK_HOSTS), sink.catalogOres);
        assertEquals(hostEntries(diamond, OreHostStone.NON_BEDROCK_HOSTS), sink.smallOres);
        assertEquals(
                List.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:diamond"),
                sink.explicitBlocks);
    }

    @Test
    void collectBedrockAliasesEmitsRawAllHostsVanillaAndIronBridgeWithoutCrushedOrSmall() {
        var sink = new RecordingAliasSink();
        GTMaterial hematite = material("Hematite");
        GTMaterial iron = material("Iron");

        WorldgenInfoData.collectBedrockAliases(hematite, sink, () -> iron);

        assertEquals(List.of(hematite, iron), sink.raw);
        assertEquals(List.of(), sink.crushed);
        assertEquals(
                concat(
                        hostEntries(hematite, OreHostStone.NON_BEDROCK_HOSTS),
                        hostEntries(iron, OreHostStone.NON_BEDROCK_HOSTS)),
                sink.catalogOres);
        assertEquals(List.of(), sink.smallOres);
        assertEquals(
                List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"),
                sink.explicitBlocks);
    }

    @Test
    void veinAliasHostsNarrowIntrusiveVeinsAndWholeRockLayersOutOfSediments() {
        GTMaterial mat = material("Cassiterite");
        var intrusive = new GTOreVeins.OreVein(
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
                HeightCoordinates.ABSOLUTE,
                160,
                List.of("GraniteBlack", "GraniteRed"),
                List.of(mat),
                GTOreVeins.DepositKind.VEIN);
        var intrusiveHosts = WorldgenInfoData.veinAliasHosts(OreVeinDeclaration.OVERWORLD, intrusive);
        assertEquals(
                List.of(
                        OreHostStone.GRANITE_BLACK,
                        OreHostStone.GRANITE_RED,
                        OreHostStone.STONE,
                        OreHostStone.DEEPSLATE),
                intrusiveHosts);
        for (var sediment : OreHostStone.SEDIMENTS) {
            assertFalse(intrusiveHosts.contains(sediment));
        }
        assertFalse(intrusiveHosts.contains(OreHostStone.SANDSTONE));

        var layer = new GTOreVeins.OreVein(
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
                HeightCoordinates.ABSOLUTE,
                160,
                List.of(),
                List.of(mat),
                GTOreVeins.DepositKind.LAYER);
        var layerHosts = WorldgenInfoData.veinAliasHosts(OreVeinDeclaration.OVERWORLD, layer);
        assertEquals(List.of(OreHostStone.STONE, OreHostStone.DEEPSLATE), layerHosts);

        var endHosts = WorldgenInfoData.veinAliasHosts(
                OreVeinDeclaration.END, new GTOreVeins.OreVein("cassiterite", 10, 60, 40, 4, 20, mat, mat, mat, mat));
        assertEquals(List.of(OreHostStone.END_STONE), endHosts);

        // Whole-rock layer alias emission skips fringe small ores.
        var sink = new RecordingAliasSink();
        WorldgenInfoData.collectOreAliases(
                mat, "gt6ce:block_ore_anthracite", layerHosts, false, sink, () -> material("Iron"));
        assertEquals(List.of(mat), sink.raw);
        assertEquals(List.of(mat), sink.crushed);
        assertEquals(hostEntries(mat, layerHosts), sink.catalogOres);
        assertEquals(List.of(), sink.smallOres);
        assertEquals(List.of("gt6ce:block_ore_anthracite"), sink.explicitBlocks);
    }

    private static List<HostEntry> hostEntries(GTMaterial material, List<OreHostStone> hosts) {
        var entries = new ArrayList<HostEntry>(hosts.size());
        for (OreHostStone host : hosts) {
            entries.add(new HostEntry(material, host));
        }
        return entries;
    }

    @SafeVarargs
    private static <T> List<T> concat(List<T>... lists) {
        var out = new ArrayList<T>();
        for (List<T> list : lists) {
            out.addAll(list);
        }
        return out;
    }

    private record HostEntry(GTMaterial material, OreHostStone host) {}

    private static final class RecordingAliasSink implements WorldgenInfoData.AliasSink {
        final List<HostEntry> catalogOres = new ArrayList<>();
        final List<HostEntry> smallOres = new ArrayList<>();
        final List<GTMaterial> raw = new ArrayList<>();
        final List<GTMaterial> crushed = new ArrayList<>();
        final List<String> explicitBlocks = new ArrayList<>();

        @Override
        public void addCatalogOre(GTMaterial material, OreHostStone host) {
            catalogOres.add(new HostEntry(material, host));
        }

        @Override
        public void addRaw(GTMaterial material) {
            raw.add(material);
        }

        @Override
        public void addCrushed(GTMaterial material) {
            crushed.add(material);
        }

        @Override
        public void addSmallOre(GTMaterial material) {
            smallOres.add(new HostEntry(material, OreHostStone.STONE));
        }

        @Override
        public void addSmallOres(GTMaterial material, List<OreHostStone> hosts) {
            for (OreHostStone host : hosts) {
                smallOres.add(new HostEntry(material, host));
            }
        }

        @Override
        public void addExplicitBlock(String blockId) {
            explicitBlocks.add(blockId);
        }
    }
}

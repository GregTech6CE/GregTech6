package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.block.stone.OreHostFacts;
import gregtech.content.block.stone.RetiredStoneIds;
import gregtech.content.block.stone.StoneType;
import gregtech.content.data.SourceOreHostPhysics;
import gregtech.content.worldgen.RockPocketLayout;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.resource.ProceduralModels;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class OreHostStoneParityTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void vanillaRockHostsUnifyGraniteDioriteAndesiteAndBasalt() {
        for (var host :
                List.of(OreHostStone.GRANITE, OreHostStone.DIORITE, OreHostStone.ANDESITE, OreHostStone.BASALT)) {
            assertNull(host.stoneType(), host + " should be a vanilla host");
            assertNotNull(OreHostFacts.hostProfile(host.id()), "Missing OreHostFacts for " + host.id());
            assertTrue(
                    SourceOreHostPhysics.lookup(host.id(), SourceOreHostPhysics.Mode.NORMAL, 0)
                            .isPresent(),
                    "Missing SourceOreHostPhysics for " + host.id());
        }
        assertEquals("basalt", OreHostStone.BASALT.id());
        assertEquals("Basalt", OreHostStone.BASALT.smallOreDustMaterial());
        assertEquals("oreBasalt", OreHostStone.BASALT.orePrefix());
        assertEquals("material.gt6ce.basalt", OreHostStone.BASALT.hostTranslationKey());

        Set<StoneType> pocketStones = RockPocketLayout.SPECS.stream()
                .map(RockPocketLayout.Spec::stone)
                .collect(Collectors.toSet());
        assertEquals(Set.copyOf(Arrays.asList(StoneType.values())), pocketStones);
    }

    @Test
    void retiredHostDecodingAndBlockReplacementsTargetVanillaBlocks() {
        var prop = OreHostStone.property();
        assertEquals(OreHostStone.GRANITE, OreHostStone.byId("stone_granite"));
        assertEquals(OreHostStone.DIORITE, OreHostStone.byId("stone_diorite"));
        assertEquals(OreHostStone.ANDESITE, OreHostStone.byId("stone_andesite"));
        assertEquals(OreHostStone.BASALT, OreHostStone.byId("stone_basalt"));
        assertEquals(OreHostStone.STONE, OreHostStone.byId("stone_chalk"));
        assertEquals(Optional.of(OreHostStone.GRANITE), prop.getValue("stone_granite"));
        assertEquals(Optional.of(OreHostStone.DIORITE), prop.getValue("stone_diorite"));
        assertEquals(Optional.of(OreHostStone.ANDESITE), prop.getValue("stone_andesite"));
        assertEquals(Optional.of(OreHostStone.BASALT), prop.getValue("stone_basalt"));
        assertEquals(Optional.of(OreHostStone.STONE), prop.getValue("stone_chalk"));

        // Vanilla block/item replacement targets for retired granite/diorite/andesite/basalt.
        assertEquals("granite", RetiredStoneIds.blockTarget("stone_granite_stone"));
        assertEquals("granite_slab", RetiredStoneIds.blockTarget("stone_granite_stone_slab"));
        assertEquals("polished_granite", RetiredStoneIds.blockTarget("stone_granite_smooth"));
        assertEquals("polished_granite_slab", RetiredStoneIds.blockTarget("stone_granite_smooth_slab"));
        assertEquals("diorite", RetiredStoneIds.blockTarget("stone_diorite_cobble"));
        assertEquals("diorite_slab", RetiredStoneIds.blockTarget("stone_diorite_bricks_slab"));
        assertEquals("polished_diorite", RetiredStoneIds.blockTarget("stone_diorite_smooth"));
        assertEquals("polished_diorite_slab", RetiredStoneIds.blockTarget("stone_diorite_smooth_slab"));
        assertEquals("andesite", RetiredStoneIds.blockTarget("stone_andesite_tiles"));
        assertEquals("andesite_slab", RetiredStoneIds.blockTarget("stone_andesite_cobble_slab"));
        assertEquals("polished_andesite", RetiredStoneIds.blockTarget("stone_andesite_smooth"));
        assertEquals("polished_andesite_slab", RetiredStoneIds.blockTarget("stone_andesite_smooth_slab"));
        assertEquals("basalt", RetiredStoneIds.blockTarget("stone_basalt_stone"));
        assertEquals("basalt", RetiredStoneIds.blockTarget("stone_basalt_cobble"));
        assertEquals("smooth_basalt", RetiredStoneIds.blockTarget("stone_basalt_smooth"));
        assertEquals("polished_basalt", RetiredStoneIds.blockTarget("stone_basalt_bricks"));
        assertEquals("polished_basalt", RetiredStoneIds.blockTarget("stone_basalt_bricks_chiseled"));
        assertEquals("stone", RetiredStoneIds.blockTarget("stone_chalk_stone"));
    }

    @Test
    void everyProceduralStoneSpecHasMatchingOreHostStone() {
        var specs = ProceduralModels.stoneSpecs();
        assertFalse(specs.isEmpty(), "Expected procedural stone specs");
        for (ProceduralModels.StoneSpec spec : specs) {
            OreHostStone host = OreHostStone.byId(spec.registryId());
            assertNotEquals(OreHostStone.STONE, host, spec.registryId());
            assertEquals(spec.registryId(), host.id());
        }
    }

    @Test
    void naturalGtStonesAreTaggedForOverworldOreAndCarverCompatibility() throws Exception {
        var loader = OreHostStoneParityTest.class.getClassLoader();
        String tagDir = loader.getResource("data/minecraft/tags/block/base_stone_overworld.json") != null
                ? "data/minecraft/tags/block/"
                : "data/minecraft/tags/blocks/";
        Set<String> allNaturalIds = Arrays.stream(StoneType.values())
                .map(type -> "gt6ce:" + type.registryId() + "_stone")
                .collect(Collectors.toSet());
        assertFalse(allNaturalIds.isEmpty(), "Expected natural GT stone ids");
        Set<String> baseStone = readTagValues(tagDir + "base_stone_overworld.json");
        Set<String> carver = readTagValues(tagDir + "overworld_carver_replaceables.json");
        Set<String> stoneOre = readTagValues(tagDir + "stone_ore_replaceables.json");
        Set<String> deepslateOre = readTagValues(tagDir + "deepslate_ore_replaceables.json");

        assertEquals(allNaturalIds, baseStone);
        assertEquals(allNaturalIds, carver);
        assertFalse(stoneOre.isEmpty(), "stone_ore_replaceables must contain upper-layer GT stones");
        assertFalse(deepslateOre.isEmpty(), "deepslate_ore_replaceables must contain deep-layer GT stones");
        assertTrue(
                stoneOre.containsAll(Set.of("gt6ce:stone_marble_stone", "gt6ce:stone_limestone_stone")),
                "Representative upper-layer GT stones belong in stone_ore_replaceables");
        assertTrue(
                deepslateOre.containsAll(Set.of("gt6ce:stone_granite_black_stone", "gt6ce:stone_komatiite_stone")),
                "Representative deep-layer GT stones belong in deepslate_ore_replaceables");
        var oreUnion = new java.util.HashSet<>(stoneOre);
        oreUnion.addAll(deepslateOre);
        assertEquals(allNaturalIds, oreUnion);
        assertTrue(stoneOre.stream().noneMatch(deepslateOre::contains));
    }

    private static Set<String> readTagValues(String resourcePath) throws Exception {
        try (var stream = OreHostStoneParityTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(stream, "Missing block tag resource: " + resourcePath);
            String json = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            var root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            var values = new java.util.HashSet<String>();
            for (var el : root.getAsJsonArray("values")) {
                values.add(el.getAsString());
            }
            return values;
        }
    }
}

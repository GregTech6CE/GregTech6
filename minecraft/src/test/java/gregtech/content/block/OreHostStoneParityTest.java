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
import gregtech.content.worldgen.GTStoneLayersGen;
import gregtech.content.worldgen.center.OriginSupport;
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
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void gtStoneTypesExcludeVanillaDuplicatesAndPrismarine() {
        assertEquals(13, StoneType.values().length);
        Set<String> ids =
                Arrays.stream(StoneType.values()).map(StoneType::registryId).collect(Collectors.toSet());
        for (String retired : List.of(
                "stone_granite",
                "stone_diorite",
                "stone_andesite",
                "stone_basalt",
                "stone_prismarine_light",
                "stone_prismarine_dark")) {
            assertFalse(ids.contains(retired), "Retired StoneType still present: " + retired);
            assertNoHost(retired);
            assertNull(OreHostFacts.hostProfile(retired), "Retired host profile still present: " + retired);
            assertTrue(
                    SourceOreHostPhysics.lookup(retired, SourceOreHostPhysics.Mode.NORMAL, 0)
                            .isEmpty(),
                    "Retired host physics still present: " + retired);
        }
        assertEquals("minecraft:basalt", OriginSupport.BlocksGT.Basalt.id());
        assertTrue(Arrays.stream(OriginSupport.BlocksGT.stones)
                .map(b -> b.id())
                .noneMatch(id -> id.equals("gt6ce:stone_granite")
                        || id.equals("gt6ce:stone_diorite")
                        || id.equals("gt6ce:stone_andesite")
                        || id.equals("gt6ce:stone_basalt")
                        || id.contains("prismarine")));
    }

    @Test
    void vanillaRockHostsUnifyGraniteDioriteAndesiteAndBasalt() {
        assertEquals(28, OreHostStone.values().length);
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

        Set<String> vanillaLayerBlocks = GTStoneLayersGen.LAYERS.stream()
                .map(GTStoneLayersGen.LayerDef::blockId)
                .filter(id -> id != null && id.startsWith("minecraft:"))
                .collect(Collectors.toSet());
        assertTrue(vanillaLayerBlocks.containsAll(
                List.of("minecraft:granite", "minecraft:diorite", "minecraft:andesite", "minecraft:basalt")));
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

        // Prismarine has no legacy save shim.
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_light"));
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_dark"));
        assertNull(RetiredStoneIds.blockTarget("stone_prismarine_light_stone"));
        assertEquals(Optional.empty(), prop.getValue("stone_prismarine_light"));
        assertEquals(OreHostStone.STONE, OreHostStone.byId("stone_prismarine_light"));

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
        assertEquals(13, ProceduralModels.stoneSpecs().size());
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

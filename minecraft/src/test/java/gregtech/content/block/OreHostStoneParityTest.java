package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.block.stone.OreHostFacts;
import gregtech.content.block.stone.RetiredStoneIds;
import gregtech.content.data.SourceOreHostPhysics;
import gregtech.content.worldgen.GTStoneLayersGen;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.resource.ProceduralModels;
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
        gregtech.engine.prefix.PrefixRegistry.initialize();
        gregtech.engine.prefix.BlockPrefixRegistry.initialize();
        GTMaterialRegistry.init();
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
        for (ProceduralModels.StoneSpec spec : ProceduralModels.stoneSpecs()) {
            OreHostStone host = OreHostStone.byId(spec.registryId());
            assertNotEquals(OreHostStone.STONE, host, spec.registryId());
            assertEquals(spec.registryId(), host.id());
        }
    }
}

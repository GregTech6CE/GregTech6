package gregtech.content.block.stone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.block.stone.StoneVanillaConversions.ConversionRecipe;
import gregtech.content.block.stone.StoneVanillaConversions.RecipeKind;
import gregtech.content.data.SourceOreHostPhysics;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.worldgen.center.OriginSupport;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.resource.ProceduralModels;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class StoneVanillaConversionsTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void gtPrismarineStonesAreRetiredWithoutRemovingMaterials() {
        Set<String> stoneIds = Arrays.stream(StoneType.values())
                .map(StoneType::registryId)
                .collect(java.util.stream.Collectors.toSet());
        assertFalse(stoneIds.contains("stone_prismarine_light"));
        assertFalse(stoneIds.contains("stone_prismarine_dark"));
        assertNull(OreHostFacts.hostProfile("stone_prismarine_light"));
        assertNull(OreHostFacts.hostProfile("stone_prismarine_dark"));
        assertTrue(SourceOreHostPhysics.lookup("stone_prismarine_light", SourceOreHostPhysics.Mode.NORMAL, 0)
                .isEmpty());
        assertTrue(SourceOreHostPhysics.lookup("stone_prismarine_dark", SourceOreHostPhysics.Mode.NORMAL, 0)
                .isEmpty());
        assertTrue(ProceduralModels.stoneSpecs().stream()
                .noneMatch(spec -> spec.registryId().contains("prismarine")));
        assertTrue(Arrays.stream(OriginSupport.BlocksGT.stones)
                .noneMatch(block -> block.id().contains("prismarine")));
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_light"));
        assertFalse(RetiredStoneIds.isHost("stone_prismarine_dark"));
        assertTrue(GTMaterialRegistry.get("Prismarine").isValid());
        assertTrue(GTMaterialRegistry.get("PrismarineDark").isValid());
    }

    @Test
    void graniteDioriteAndesiteConvertBidirectionallyForStoneAndSmooth() {
        List<ConversionRecipe> recipes = StoneVanillaConversions.conversionRecipes();
        Map<StoneType, String> rocks = Map.of(
                StoneType.GRANITE, "granite",
                StoneType.DIORITE, "diorite",
                StoneType.ANDESITE, "andesite");
        for (var entry : rocks.entrySet()) {
            StoneType type = entry.getKey();
            String rock = entry.getValue();
            String gtStone = type.registryId() + "_stone";
            String gtSmooth = type.registryId() + "_smooth";
            String polished = "polished_" + rock;

            assertEquals(rock, StoneVanillaConversions.generifierTarget(type, StoneVariant.STONE));
            assertEquals(polished, StoneVanillaConversions.generifierTarget(type, StoneVariant.SMOOTH));

            for (RecipeKind kind : RecipeKind.values()) {
                assertTrue(hasRow(recipes, "gt6ce", gtStone, "minecraft", rock, kind), gtStone + " -> " + rock);
                assertTrue(hasRow(recipes, "minecraft", rock, "gt6ce", gtStone, kind), rock + " -> " + gtStone);
                assertTrue(
                        hasRow(recipes, "gt6ce", gtSmooth, "minecraft", polished, kind), gtSmooth + " -> " + polished);
                assertTrue(
                        hasRow(recipes, "minecraft", polished, "gt6ce", gtSmooth, kind), polished + " -> " + gtSmooth);
            }
        }
    }

    @Test
    void basaltConvertsOneWayOnlyToVanillaBasalt() {
        List<ConversionRecipe> recipes = StoneVanillaConversions.conversionRecipes();
        assertEquals("basalt", StoneVanillaConversions.generifierTarget(StoneType.BASALT, StoneVariant.STONE));
        assertEquals(
                "smooth_stone_slab", StoneVanillaConversions.generifierTarget(StoneType.BASALT, StoneVariant.SMOOTH));
        for (RecipeKind kind : RecipeKind.values()) {
            assertTrue(hasRow(recipes, "gt6ce", "stone_basalt_stone", "minecraft", "basalt", kind));
        }
        assertTrue(
                recipes.stream()
                        .noneMatch(r -> r.inputNamespace().equals("minecraft")
                                && r.inputPath().equals("basalt")),
                "Vanilla basalt must not convert into tier-2 GT basalt");
    }

    @Test
    void nonOverlappingStonesKeepDefaultGenerifierTargetsAndCommonTagScope() {
        assertEquals("stone", StoneVanillaConversions.generifierTarget(StoneType.GRANITE_BLACK, StoneVariant.STONE));
        assertEquals(
                "smooth_stone_slab",
                StoneVanillaConversions.generifierTarget(StoneType.GRANITE_BLACK, StoneVariant.SMOOTH));
        assertNull(StoneVanillaConversions.generifierTarget(StoneType.GRANITE, StoneVariant.BRICKS_REINFORCED));
        assertNull(StoneVanillaConversions.generifierTarget(StoneType.GRANITE, StoneVariant.BRICKS_REDSTONE));

        for (StoneType type : StoneType.values()) {
            for (StoneVariant variant : StoneVariant.values()) {
                boolean expected = variant == StoneVariant.STONE
                        && (type == StoneType.GRANITE || type == StoneType.DIORITE || type == StoneType.ANDESITE);
                assertEquals(
                        expected, StoneVanillaConversions.joinsCommonStoneTags(type, variant), type + "/" + variant);
            }
        }
        assertTrue(StoneVanillaConversions.vanillaCommonStones()
                .containsAll(
                        List.of("minecraft:stone", "minecraft:granite", "minecraft:diorite", "minecraft:andesite")));
    }

    private static boolean hasRow(
            List<ConversionRecipe> rows, String inNs, String inPath, String outNs, String outPath, RecipeKind kind) {
        return rows.stream()
                .anyMatch(r -> r.inputNamespace().equals(inNs)
                        && r.inputPath().equals(inPath)
                        && r.outputNamespace().equals(outNs)
                        && r.outputPath().equals(outPath)
                        && r.kind() == kind);
    }
}

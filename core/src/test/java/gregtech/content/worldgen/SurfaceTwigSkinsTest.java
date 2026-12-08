package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SurfaceTwigSkinsTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void vanillaAndGtWoodsUseDedicatedUntintedLogTextures() {
        assertEquals(SurfaceTwigSkins.OAK, SurfaceTwigSkins.forMaterial(null));
        assertTrue(SurfaceTwigSkins.forMaterial(null).isDefaultOak());
        assertTrue(SurfaceTwigSkins.forMaterial("WoodOak").isDefaultOak());

        Map<String, String> expected = Map.ofEntries(
                Map.entry("WoodOak", "minecraft:block/oak_log"),
                Map.entry("WoodSpruce", "minecraft:block/spruce_log"),
                Map.entry("WoodBirch", "minecraft:block/birch_log"),
                Map.entry("WoodJungle", "minecraft:block/jungle_log"),
                Map.entry("WoodAcacia", "minecraft:block/acacia_log"),
                Map.entry("WoodDarkOak", "minecraft:block/dark_oak_log"),
                Map.entry("WoodDead", "gt6ce:block/iconsets/log_side_dry"),
                Map.entry("WoodRotten", "gt6ce:block/iconsets/log_side_rotten"),
                Map.entry("WoodMossy", "gt6ce:block/iconsets/log_side_mossy"),
                Map.entry("WoodFrozen", "gt6ce:block/iconsets/log_side_frozen"),
                Map.entry("WoodMaple", "gt6ce:block/iconsets/log_side_maple"),
                Map.entry("WoodCoconut", "gt6ce:block/iconsets/log_side_coconut"));

        expected.forEach((material, texture) -> {
            var skin = SurfaceTwigSkins.forMaterial(material);
            assertEquals(texture, skin.texture(), material);
            assertFalse(skin.tinted(), material + " should not be tinted");
        });
    }

    @Test
    void crossModAndFallbackWoodsUseTintedWoodTexture() {
        for (String name : Set.of("WoodTowerwood", "PetrifiedWood", "Livingwood", "Dreamwood", "WoodFutureAddon")) {
            var skin = SurfaceTwigSkins.forMaterial(name);
            assertEquals(SurfaceTwigSkins.TINTED_WOOD_TEXTURE, skin.texture(), name);
            assertTrue(skin.tinted(), name + " should use tinted fallback");
            assertFalse(skin.isDefaultOak(), name);
        }

        for (String builtInTinted : Set.of("PetrifiedWood", "Livingwood", "Dreamwood")) {
            var material = GTMaterialRegistry.get(builtInTinted).resolve();
            assertTrue(material.isValid(), builtInTinted + " should be registered");
            assertNotEquals(0, material.getColor() & 0xFFFFFF, builtInTinted + " should have non-black color");
        }
    }

    @Test
    void everySurfaceTwigMaterialMapsToExistingTextureAsset() {
        Set<String> materials = SurfaceTwigRules.allMaterials();
        assertFalse(materials.isEmpty());

        for (String name : materials) {
            var skin = SurfaceTwigSkins.forMaterial(name);
            assertNotNull(skin);
            assertFalse(skin.texture().isBlank(), name);
            if (skin.texture().startsWith("gt6ce:")) {
                String path = "assets/gt6ce/textures/" + skin.texture().substring("gt6ce:".length()) + ".png";
                assertNotNull(
                        SurfaceTwigSkinsTest.class.getClassLoader().getResource(path),
                        "Missing texture resource for " + name + ": " + path);
            } else {
                assertTrue(skin.texture().startsWith("minecraft:block/"), name + " -> " + skin.texture());
            }
        }
    }
}

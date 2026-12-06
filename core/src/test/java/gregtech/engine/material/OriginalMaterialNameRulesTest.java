package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import gregtech.api.material.GTMaterial;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OriginalMaterialNameRulesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    private static String english(String prefix, GTMaterial material) {
        return OriginalMaterialNameRules.name(prefix, material, GTMaterial::getDisplayNameFallback, false);
    }

    @Test
    void redSandIsDistinctFromSand() {
        String sand = english("oreSand", Materials.Iron);
        String redSand = english("oreRedSand", Materials.Iron);
        assertEquals("Sand Iron Ore", sand);
        assertEquals("Red Sand Iron Ore", redSand);
        assertNotEquals(sand, redSand);
        assertEquals("Red Sand Native Gold Ore", english("oreRedSand", Materials.Gold));
    }

    @Test
    void portNativeHostPrefixesFormatRegularAndNativeMetals() {
        assertEquals("Deepslate Native Gold Ore", english("oreDeepslate", Materials.Gold));
        assertEquals("Deepslate Iron Ore", english("oreDeepslate", Materials.Iron));
        assertEquals("Tuff Alunite Ore", english("oreTuff", OreMaterials.Alunite));
        assertEquals("Gypsum Native Gold Ore", english("oreGypsum", Materials.Gold));
        assertEquals("Salt Iron Ore", english("oreSalt", Materials.Iron));
    }
}

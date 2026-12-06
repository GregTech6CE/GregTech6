package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for {@link OriginalMaterialNameRules#name}. */
class OriginalMaterialNameRulesTest {
    private static GTMaterial regularMaterial(String name, String display) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getId()).thenReturn(1001);
        when(material.getName()).thenReturn(name);
        when(material.getDisplayNameFallback()).thenReturn(display);
        return material;
    }

    private static GTMaterial nativeMetal(String name, String display) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getId()).thenReturn(790);
        when(material.getName()).thenReturn(name);
        when(material.getDisplayNameFallback()).thenReturn(display);
        when(material.getMeltingPoint()).thenReturn(1337);
        when(material.getTargetCrushingMaterial()).thenReturn(material);
        when(material.has(MaterialProperty.SMITHABLE)).thenReturn(true);
        return material;
    }

    private static String english(String prefix, GTMaterial material) {
        return OriginalMaterialNameRules.name(prefix, material, GTMaterial::getDisplayNameFallback, false);
    }

    @Test
    void nameDistinguishesRedSandFromSand() {
        GTMaterial iron = regularMaterial("Iron", "Iron");
        String sand = english("oreSand", iron);
        String redSand = english("oreRedSand", iron);
        assertEquals("Sand Iron Ore", sand);
        assertEquals("Red Sand Iron Ore", redSand);
        assertNotEquals(sand, redSand);
    }

    @Test
    void nameInsertsNativeForEligibleSmithableMetals() {
        GTMaterial gold = nativeMetal("Gold", "Gold");
        assertEquals("Red Sand Native Gold Ore", english("oreRedSand", gold));
        assertEquals("Deepslate Native Gold Ore", english("oreDeepslate", gold));
        assertEquals("Gypsum Native Gold Ore", english("oreGypsum", gold));
    }

    @Test
    void nameFormatsPortNativeHostPrefixesForRegularMaterials() {
        GTMaterial iron = regularMaterial("Iron", "Iron");
        GTMaterial alunite = regularMaterial("Alunite", "Alunite");
        assertEquals("Deepslate Iron Ore", english("oreDeepslate", iron));
        assertEquals("Tuff Alunite Ore", english("oreTuff", alunite));
        assertEquals("Salt Iron Ore", english("oreSalt", iron));
    }

    @Test
    void nameReturnsNullForUnknownPrefix() {
        GTMaterial iron = mock(GTMaterial.class);
        assertNull(OriginalMaterialNameRules.name("oreNonexistentHost", iron, m -> "Iron", false));
    }
}

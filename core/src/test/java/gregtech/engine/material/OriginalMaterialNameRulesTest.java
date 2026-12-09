package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialSentinels;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for {@link OriginalMaterialNameRules#name}. */
class OriginalMaterialNameRulesTest {
    @BeforeAll
    static void initializePrefixes() {
        PrefixRegistry.initialize();
        BlockPrefixRegistry.initialize();
    }

    private static GTMaterial regularMaterial(String name, String display) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getName()).thenReturn(name);
        when(material.getDisplayNameFallback()).thenReturn(display);
        return material;
    }

    private static GTMaterial elementalMetal(String name, String display, long protons, int meltingPoint) {
        GTMaterial material = regularMaterial(name, display);
        when(material.has(MaterialProperty.ELEMENT)).thenReturn(true);
        when(material.getProtons()).thenReturn(protons);
        when(material.getMeltingPoint()).thenReturn(meltingPoint);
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
    void nameInsertsNativeForEligibleStableElementalMetals() {
        GTMaterial gold = elementalMetal("Gold", "Gold", 79, 1337);
        assertEquals("Native Gold Ore", english("ore", gold));
        assertEquals("Red Sand Native Gold Ore", english("oreRedSand", gold));
        assertEquals("Deepslate Native Gold Ore", english("oreDeepslate", gold));
        assertEquals("Gypsum Native Gold Ore", english("oreGypsum", gold));
        assertEquals("Crushed Native Gold Ore", english("crushed", gold));
        assertEquals("Block of Native Gold Ore", english("blockRaw", gold));
        assertEquals("Native Bismuth Ore", english("ore", elementalMetal("Bismuth", "Bismuth", 83, 544)));
    }

    @Test
    void nameOmitsNativeForRadioactiveIsotopeLiquidMineralOrNonElementMetals() {
        GTMaterial polonium = elementalMetal("Polonium", "Polonium", 84, 527);
        GTMaterial plutonium = elementalMetal("Plutonium", "Plutonium", 94, 912);
        GTMaterial gold198 = elementalMetal("Gold198", "Gold-198", 79, 1337);
        GTMaterial mercury = elementalMetal("Mercury", "Mercury", 80, 234);
        GTMaterial iron = elementalMetal("Iron", "Iron", 26, 1811);
        GTMaterial hematite = regularMaterial("Hematite", "Hematite");
        when(iron.getTargetCrushingMaterial()).thenReturn(hematite);
        GTMaterial magneticIron = elementalMetal("IronMagnetic", "Magnetic Iron", 0, 1811);

        assertEquals("Polonium Ore", english("ore", polonium));
        assertEquals("Plutonium Ore", english("ore", plutonium));
        assertEquals("Gold-198 Ore", english("ore", gold198));
        assertEquals("Mercury Ore", english("ore", mercury));
        assertEquals("Iron Ore", english("ore", iron));
        assertEquals("Magnetic Iron Ore", english("ore", magneticIron));
    }

    @Test
    void nameFormatsUnidentifiedOresForEmptyAndParticleSentinels() {
        GTMaterial photon = regularMaterial("Photon", "Photon");
        when(photon.has(MaterialProperty.PARTICLE)).thenReturn(true);

        assertEquals("Unidentified Ore", english("ore", MaterialSentinels.EMPTY));
        assertEquals(
                "Schrödingers Ore",
                OriginalMaterialNameRules.name(
                        "ore", MaterialSentinels.EMPTY, GTMaterial::getDisplayNameFallback, true));
        assertEquals("Unidentified Ore", english("ore", photon));
        assertEquals("Processed Unidentified Ore", english("crushed", MaterialSentinels.EMPTY));
    }

    @Test
    void nameFormatsPortNativeHostPrefixesForRegularMaterials() {
        GTMaterial iron = regularMaterial("Iron", "Iron");
        GTMaterial alunite = regularMaterial("Alunite", "Alunite");
        assertEquals("Deepslate Iron Ore", english("oreDeepslate", iron));
        assertEquals("Tuff Alunite Ore", english("oreTuff", alunite));
        assertEquals("Salt Iron Ore", english("oreSalt", iron));
        assertEquals("Iron Item Casing", english("itemCasing", iron));
    }

    @Test
    void registeredPrefixesCoverActiveItemAndBlockFormsAndPruneDeadLegacyPrefixes() {
        Set<String> registered = OriginalMaterialNameRules.registeredPrefixes();
        for (MaterialPrefix prefix : MaterialItemDefinitions.candidatePrefixes()) {
            if (prefix == MaterialPrefix.unit) continue;
            String sourceName = PrefixRegistry.sourceName(prefix.getName());
            assertTrue(registered.contains(sourceName), "Missing active item prefix: " + sourceName);
        }
        for (BlockMaterialPrefix prefix : BlockPrefixRegistry.all()) {
            if (prefix.isAddon()) continue;
            assertTrue(registered.contains(prefix.getName()), "Missing active block prefix: " + prefix.getName());
        }

        GTMaterial iron = regularMaterial("Iron", "Iron");
        for (String dead : List.of(
                "oreNonexistentHost",
                "oreMoon",
                "plateSteamcraft",
                "cleanGravel",
                "armorHelmet",
                "chemtube",
                "wireGt01")) {
            assertNull(OriginalMaterialNameRules.name(dead, iron, m -> "Iron", false), dead);
        }
    }
}

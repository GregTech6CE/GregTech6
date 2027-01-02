package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class DyeCatalogTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void everyCatalogDyeRoundTripsAndBindsToARegisteredDustMaterial() {
        assertFalse(DyeCatalog.DYES.isEmpty(), "DyeCatalog must declare dye entries");
        Set<String> seenIds = new HashSet<>();
        Set<String> seenMaterials = new HashSet<>();
        for (int i = 0; i < DyeCatalog.DYES.size(); i++) {
            var dye = DyeCatalog.DYES.get(i);
            assertEquals(i, dye.index(), "Non-contiguous dye index for " + dye.id());
            assertFalse(dye.id().isBlank(), "Blank dye id at index " + i);
            assertTrue(seenIds.add(dye.id()), "Duplicate dye id: " + dye.id());
            assertEquals(0, dye.rgb() & ~0xFFFFFF, "RGB out of 24-bit range for " + dye.id());

            String materialName = DyeCatalog.dyeMaterial(dye.id());
            assertTrue(materialName.startsWith("Dye"), "Expected Dye prefix for " + dye.id() + ": " + materialName);
            assertFalse(materialName.contains("_"), "Unconverted underscore in " + materialName);
            assertTrue(seenMaterials.add(materialName), "Duplicate dye material mapping: " + materialName);
            assertEquals(dye.id(), DyeCatalog.dyeColor(materialName), "Round-trip color mismatch for " + materialName);

            GTMaterial material = GTMaterialRegistry.get(materialName);
            assertTrue(material.isValid(), "Missing material " + materialName);
            assertTrue(MaterialPrefix.dust.isValidFor(material), "Missing dust form for " + materialName);
        }
    }

    @Test
    void dyeMaterialConvertsSingleAndTwoWordVanillaColorIds() {
        assertEquals("DyeBlack", DyeCatalog.dyeMaterial("black"));
        assertEquals("DyeLightGray", DyeCatalog.dyeMaterial("light_gray"));
        assertEquals("DyeLightBlue", DyeCatalog.dyeMaterial("light_blue"));
    }

    @Test
    void extraDyeMaterialsResolveToCatalogColorsAndHaveDustForms() {
        Set<String> catalogColors =
                DyeCatalog.DYES.stream().map(DyeCatalog.Dye::id).collect(Collectors.toSet());
        Set<String> primaryDyeMaterials =
                catalogColors.stream().map(DyeCatalog::dyeMaterial).collect(Collectors.toSet());

        int extraCount = 0;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            String color = DyeCatalog.dyeColor(material.getName());
            if (color == null) {
                continue;
            }
            assertTrue(catalogColors.contains(color), material.getName() + " mapped to unknown dye color " + color);
            assertTrue(
                    MaterialPrefix.dust.isValidFor(material),
                    "Dye-capable material missing dust form: " + material.getName());
            if (!primaryDyeMaterials.contains(material.getName())) {
                extraCount++;
            }
        }
        assertTrue(extraCount > 0, "Expected non-Dye* materials recognized as extra dyes");
        assertEquals("black", DyeCatalog.dyeColor("Carbon"));
        assertEquals("light_gray", DyeCatalog.dyeColor("Ashes"));
        for (String shade : Set.of("Yellow", "Brown")) {
            assertEquals(DyeCatalog.dyeColor("Dye" + shade), DyeCatalog.dyeColor(shade + "Limonite"));
        }
        assertNull(DyeCatalog.dyeColor("Iron"));
        assertNull(DyeCatalog.dyeColor(""));
        assertNull(DyeCatalog.dyeColor(null));
    }
}

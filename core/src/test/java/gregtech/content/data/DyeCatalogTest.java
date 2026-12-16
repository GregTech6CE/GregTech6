package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class DyeCatalogTest {
    // GT6's dye materials are DyeBlack..DyeWhite; the tag layer reuses this exact naming.
    private static final List<String> DYE_MATERIALS = List.of(
            "DyeBlack",
            "DyeRed",
            "DyeGreen",
            "DyeBrown",
            "DyeBlue",
            "DyePurple",
            "DyeCyan",
            "DyeLightGray",
            "DyeGray",
            "DyePink",
            "DyeLime",
            "DyeYellow",
            "DyeLightBlue",
            "DyeMagenta",
            "DyeOrange",
            "DyeWhite");

    @Test
    void everyDyeNamesItsGt6DyeMaterial() {
        MaterialTestFixture.ensureInitialized();
        assertEquals(DYE_MATERIALS.size(), DyeCatalog.DYES.size());
        for (int i = 0; i < DyeCatalog.DYES.size(); i++) {
            var dye = DyeCatalog.DYES.get(i);
            assertEquals(i, dye.index(), dye.id());
            var name = DyeCatalog.dyeMaterial(dye.id());
            assertEquals(DYE_MATERIALS.get(i), name, dye.id() + " -> " + name);
            assertEquals(dye.id(), DyeCatalog.dyeColor(name), name);
            assertTrue(GTMaterialRegistry.get(name).isValid(), "missing material " + name);
            assertTrue(MaterialPrefix.dust.isValidFor(GTMaterialRegistry.get(name)), "missing dust " + name);
        }
    }

    @Test
    void twoWordColoursUseVanillaSpelling() {
        assertEquals("DyeLightGray", DyeCatalog.dyeMaterial("light_gray"));
        assertEquals("DyeLightBlue", DyeCatalog.dyeMaterial("light_blue"));
    }

    @Test
    void extraDyeMaterialsMapToTheirVanillaColour() {
        MaterialTestFixture.ensureInitialized();
        var expected = Map.ofEntries(
                Map.entry("Carbon", "black"),
                Map.entry("Graphite", "gray"),
                Map.entry("Ashes", "light_gray"),
                Map.entry("DarkAshes", "gray"),
                Map.entry("Cocoa", "brown"),
                Map.entry("Coffee", "brown"),
                Map.entry("Chocolate", "brown"),
                Map.entry("BrownLimonite", "brown"),
                Map.entry("YellowLimonite", "yellow"));
        for (var entry : expected.entrySet()) {
            var material = GTMaterialRegistry.get(entry.getKey());
            assertTrue(material.isValid(), "missing material " + entry.getKey());
            assertTrue(MaterialPrefix.dust.isValidFor(material), "missing dust " + entry.getKey());
            assertEquals(entry.getValue(), DyeCatalog.dyeColor(entry.getKey()), entry.getKey());
        }
        assertNull(DyeCatalog.dyeColor("Iron"));
    }
}

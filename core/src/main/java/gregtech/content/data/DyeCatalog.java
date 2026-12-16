package gregtech.content.data;

import java.util.List;
import java.util.Map;

/** Shared GT6 dye order, RGB tints, and dye-material color mappings. */
public final class DyeCatalog {
    private DyeCatalog() {}

    public record Dye(int index, String id, int rgb) {}

    public static final List<Dye> DYES = List.of(
            new Dye(0, "black", 0x202020),
            new Dye(1, "red", 0xFF0000),
            new Dye(2, "green", 0x00FF00),
            new Dye(3, "brown", 0x604000),
            new Dye(4, "blue", 0x0000FF),
            new Dye(5, "purple", 0x800080),
            new Dye(6, "cyan", 0x00FFFF),
            new Dye(7, "light_gray", 0xC0C0C0),
            new Dye(8, "gray", 0x808080),
            new Dye(9, "pink", 0xFFC0C0),
            new Dye(10, "lime", 0x80FF80),
            new Dye(11, "yellow", 0xFFFF00),
            new Dye(12, "light_blue", 0x8080FF),
            new Dye(13, "magenta", 0xFF00FF),
            new Dye(14, "orange", 0xFF8000),
            new Dye(15, "white", 0xFFFFFF));

    /** Additional GT6 materials registered as dyes in LoaderOreDictReRegistrations. */
    private static final Map<String, String> EXTRA_DYE_MATERIALS = Map.ofEntries(
            Map.entry("Carbon", "black"),
            Map.entry("Graphite", "gray"),
            Map.entry("Ashes", "light_gray"),
            Map.entry("DarkAshes", "gray"),
            Map.entry("Cocoa", "brown"),
            Map.entry("Coffee", "brown"),
            Map.entry("Chocolate", "brown"),
            Map.entry("BrownLimonite", "brown"),
            Map.entry("YellowLimonite", "yellow"));

    /** GT6 dye material name for one color id: {@code light_gray} to {@code DyeLightGray}. */
    public static String dyeMaterial(String colorId) {
        StringBuilder name = new StringBuilder("Dye");
        for (String part : colorId.split("_")) {
            name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return name.toString();
    }

    /** Vanilla dye color id a GT6 material acts as, or {@code null} when it is not a dye material. */
    public static String dyeColor(String materialName) {
        if (materialName == null) {
            return null;
        }
        for (Dye dye : DYES) {
            if (materialName.equals(dyeMaterial(dye.id()))) {
                return dye.id();
            }
        }
        return EXTRA_DYE_MATERIALS.get(materialName);
    }
}

package gregtech.content.material;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Explicit GT6 lens color crafting roles for materials. Color is a recipe role, not inferred from RGB. */
public final class LensRoles {
    public enum Color {
        WHITE,
        RED,
        GREEN,
        BLUE,
        CYAN,
        MAGENTA,
        YELLOW,
        PINK
    }

    private static final Map<String, Color> BY_MATERIAL = Map.ofEntries(
            Map.entry("Zirconium", Color.WHITE),
            Map.entry("Glass", Color.WHITE),
            Map.entry("Diamond", Color.WHITE),
            Map.entry("BlueDiamond", Color.BLUE),
            Map.entry("GreenDiamond", Color.GREEN),
            Map.entry("RedDiamond", Color.RED),
            Map.entry("YellowDiamond", Color.YELLOW),
            Map.entry("PinkDiamond", Color.PINK),
            Map.entry("DiamondIndustrial", Color.YELLOW),
            Map.entry("ManaDiamond", Color.CYAN),
            Map.entry("Emerald", Color.GREEN),
            Map.entry("Aquamarine", Color.CYAN),
            Map.entry("Morganite", Color.PINK),
            Map.entry("Heliodor", Color.YELLOW),
            Map.entry("Goshenite", Color.WHITE),
            Map.entry("Bixbite", Color.RED),
            Map.entry("Maxixe", Color.BLUE),
            Map.entry("Sapphire", Color.BLUE),
            Map.entry("Ruby", Color.RED),
            Map.entry("BlueSapphire", Color.BLUE),
            Map.entry("GreenSapphire", Color.GREEN),
            Map.entry("YellowSapphire", Color.YELLOW),
            Map.entry("Spinel", Color.GREEN),
            Map.entry("BalasRuby", Color.RED),
            Map.entry("Almandine", Color.RED),
            Map.entry("Spessartine", Color.RED),
            Map.entry("Andradite", Color.YELLOW),
            Map.entry("BlueTopaz", Color.BLUE),
            Map.entry("Amazonite", Color.GREEN),
            Map.entry("Opal", Color.BLUE),
            Map.entry("OnyxRed", Color.RED),
            Map.entry("Amethyst", Color.PINK),
            Map.entry("Dioptase", Color.CYAN),
            Map.entry("Craponite", Color.MAGENTA),
            Map.entry("Jade", Color.GREEN),
            Map.entry("Zircon", Color.RED),
            Map.entry("Redstone", Color.RED),
            Map.entry("Nikolite", Color.CYAN),
            Map.entry("HexoriumRed", Color.RED),
            Map.entry("HexoriumGreen", Color.GREEN),
            Map.entry("HexoriumBlue", Color.BLUE),
            Map.entry("HexoriumWhite", Color.WHITE),
            Map.entry("Realgar", Color.RED),
            Map.entry("RedJasper", Color.RED),
            Map.entry("RainforestJasper", Color.YELLOW),
            Map.entry("BlueJasper", Color.BLUE),
            Map.entry("GreenJasper", Color.GREEN),
            Map.entry("YellowJasper", Color.YELLOW),
            Map.entry("TigerEye", Color.YELLOW),
            Map.entry("CatsEye", Color.GREEN),
            Map.entry("DragonEye", Color.RED),
            Map.entry("HawksEye", Color.BLUE),
            Map.entry("TigerIron", Color.YELLOW),
            Map.entry("GreenAventurine", Color.GREEN),
            Map.entry("YellowAventurine", Color.YELLOW),
            Map.entry("BlueAventurine", Color.BLUE),
            Map.entry("RedAventurine", Color.RED));

    private LensRoles() {}

    public static Color color(GTMaterial material) {
        if (material == null || !material.isValid()) return null;
        return BY_MATERIAL.get(material.resolve().getName());
    }

    public static List<GTMaterial> materials(Color color) {
        if (color == null) return List.of();
        var result = new ArrayList<GTMaterial>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (var material : GTMaterialRegistry.allMaterials()) {
            var resolved = material.resolve();
            if (seen.add(resolved) && color(resolved) == color) result.add(resolved);
        }
        return List.copyOf(result);
    }
}

package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.worldgen.GTOreVeins.HeightRange;

/** Legacy 1.7.10 GT6 to modern 1.20+ Overworld Y-coordinate projection. */
public final class WorldgenHeights {
    public static final int HEIGHT_ANCHOR_Y = 40;
    public static final int LEGACY_ORE_FLOOR = -48;
    public static final int STRATUM_ORE_FLOOR = -64;

    private WorldgenHeights() {}

    public static int legacyHeight(String dimension, int declaredY) {
        return OreVeinDeclaration.OVERWORLD.equals(dimension)
                ? overworldHeight(declaredY, LEGACY_ORE_FLOOR)
                : declaredY;
    }

    public static int overworldHeight(int oldY, int floor) {
        if (oldY >= HEIGHT_ANCHOR_Y) return oldY;
        if (oldY <= 0) return floor + oldY;
        double fraction = oldY / (double) HEIGHT_ANCHOR_Y;
        return (int) Math.round(floor + (HEIGHT_ANCHOR_Y - floor) * Math.pow(fraction, 1.5));
    }

    public static int stratumOreMinY(GTStoneLayersGen.OreDef ore) {
        return overworldHeight(ore.minY(), STRATUM_ORE_FLOOR);
    }

    public static int stratumOreMaxY(GTStoneLayersGen.OreDef ore) {
        return overworldHeight(ore.maxY(), STRATUM_ORE_FLOOR);
    }

    public static HeightRange stratumOreRange(GTStoneLayersGen.OreDef ore) {
        return new HeightRange(stratumOreMinY(ore), stratumOreMaxY(ore));
    }
}

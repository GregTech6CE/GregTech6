package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import java.util.List;
import java.util.SplittableRandom;

/** Mineral tables and placement ranges for the special deposits inherited from GT6. */
public final class SpecialOreDeposits {
    private static final WorldgenRandom.Domain COLTAN_CENTER_DOMAIN = WorldgenRandom.domain("coltan.center");
    private static final WorldgenRandom.Domain COLTAN_FIELD_DOMAIN = WorldgenRandom.domain("coltan.field");
    private static final WorldgenRandom.Domain COLTAN_CORE_DOMAIN = WorldgenRandom.domain("coltan.core");

    private SpecialOreDeposits() {}

    public record ColtanCenter(int x, int z) {
        public long distanceSquaredTo(int targetX, int targetZ) {
            long dx = (long) x - targetX;
            long dz = (long) z - targetZ;
            return dx * dx + dz * dz;
        }
    }

    public static final int COLTAN_RADIUS = 480;
    public static final int COLTAN_FULL_ORE_RADIUS = 64;
    private static final int COLTAN_AMOUNT = 32;
    private static final int COLTAN_FIRST_LEGACY_Y = 20;
    private static final int COLTAN_END_LEGACY_Y = 40;
    public static final HeightRange COLTAN_HEIGHTS = new HeightRange(
            WorldgenHeights.overworldHeight(COLTAN_FIRST_LEGACY_Y, WorldgenHeights.LEGACY_ORE_FLOOR),
            WorldgenHeights.overworldHeight(COLTAN_END_LEGACY_Y, WorldgenHeights.LEGACY_ORE_FLOOR) - 1);
    public static final List<GTMaterial> COLTAN_ROLLS = List.of(
            OreMaterials.Columbite,
            OreMaterials.Tantalite,
            OreMaterials.Coltan,
            OreMaterials.Coltan,
            OreMaterials.Coltan);

    public static ColtanCenter coltanCenter(long worldSeed) {
        var rng = COLTAN_CENTER_DOMAIN.rng(worldSeed);
        return new ColtanCenter((int) (rng.nextGaussian() * 1500), (int) (rng.nextGaussian() * 1500));
    }

    public static long coltanFieldSeed(long worldSeed, int minX, int minZ) {
        return WorldgenRandom.at(COLTAN_FIELD_DOMAIN.seed(worldSeed), minX, minZ);
    }

    public static long coltanCoreSeed(long fieldSeed) {
        return COLTAN_CORE_DOMAIN.seed(fieldSeed);
    }

    /** Full blocks occupy the inner circle in addition to the field-wide poor ore. */
    public static boolean scatterColtan(
            long fieldSeed, ColtanCenter center, int minX, int minZ, HeightRange terrain, OrePlacementSink sink) {
        long distance = center.distanceSquaredTo(minX, minZ);
        if (distance > (long) COLTAN_RADIUS * COLTAN_RADIUS) return false;
        var heights = COLTAN_HEIGHTS.intersect(terrain);
        if (heights.isEmpty()) return false;
        var rng = WorldgenRandom.of(fieldSeed);
        boolean placed = scatterColtan(rng, minX, minZ, heights, true, sink);
        if (distance <= (long) COLTAN_FULL_ORE_RADIUS * COLTAN_FULL_ORE_RADIUS)
            placed |= scatterColtan(rng, minX, minZ, heights, false, sink);
        return placed;
    }

    private static boolean scatterColtan(
            SplittableRandom rng, int minX, int minZ, HeightRange heights, boolean small, OrePlacementSink sink) {
        int attempts = GTOreVeins.SmallOre.attempts(COLTAN_AMOUNT, rng::nextInt);
        boolean placed = false;
        for (int i = 0; i < attempts; i++) {
            int x = minX + rng.nextInt(16);
            int z = minZ + rng.nextInt(16);
            int y = heights.min() + rng.nextInt(heights.max() - heights.min() + 1);
            placed |= sink.place(x, y, z, COLTAN_ROLLS.get(rng.nextInt(COLTAN_ROLLS.size())), small);
        }
        return placed;
    }

    public static final int DUNGEON_RAW_ORE_OFFSET = 5;
    public static final List<GTMaterial> DUNGEON_ROLLS = List.of(
            Materials.Redstone,
            Materials.Redstone,
            Materials.Sulfur,
            Materials.Hematite,
            Materials.Pyrolusite,
            Materials.Apatite,
            OreMaterials.Molybdenite,
            OreMaterials.Bauxite,
            OreMaterials.Sphalerite,
            OreMaterials.Tetrahedrite,
            OreMaterials.Cassiterite,
            OreMaterials.Garnierite,
            OreMaterials.Galena);
}

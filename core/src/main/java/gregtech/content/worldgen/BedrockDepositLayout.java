package gregtech.content.worldgen;

import java.util.function.IntUnaryOperator;

/** Seed selection and muffin-vein carving for GT6 basal bedrock deposits. */
public final class BedrockDepositLayout {
    private static final WorldgenRandom.Domain DIMENSION_DOMAIN = WorldgenRandom.domain("bedrock.dimension");
    private static final WorldgenRandom.Domain DEPOSIT_DOMAIN = WorldgenRandom.domain("bedrock.deposit");
    private static final WorldgenRandom.Domain INDICATOR_DOMAIN = WorldgenRandom.domain("bedrock.indicators");
    private static final int[] MUFFIN_INNER = {5, 4, 2, 1, 0, 2, 5};
    private static final int[] MUFFIN_OUTER = {11, 12, 14, 15, 16, 14, 11};

    private BedrockDepositLayout() {}

    public interface VeinSink {
        boolean isBedrockFloor(int x, int y, int z);

        void prepareDrillPad(int x, int floor, int z);

        void prepareStone(int x, int y, int z);

        boolean bedrock(int x, int y, int z, boolean small);

        boolean ore(int x, int y, int z, boolean small);
    }

    public static long dimensionSeed(long worldSeed, String dimension) {
        return WorldgenRandom.named(DIMENSION_DOMAIN.seed(worldSeed), dimension);
    }

    public static long depositSeed(long dimensionSeed, int chunkX, int chunkZ, String name) {
        return WorldgenRandom.at(WorldgenRandom.named(DEPOSIT_DOMAIN.seed(dimensionSeed), name), chunkX, chunkZ);
    }

    public static long indicatorSeed(long depositSeed) {
        return INDICATOR_DOMAIN.seed(depositSeed);
    }

    public static boolean hits(
            long dimensionSeed, int chunkX, int chunkZ, String name, int divisor, int densityPercent) {
        if (divisor <= 0 || densityPercent <= 0) return false;
        return WorldgenRandom.of(WorldgenRandom.named(dimensionSeed, name), chunkX, chunkZ)
                        .nextLong((long) divisor * 100L)
                < densityPercent;
    }

    public static double chancePercent(int divisor, int densityPercent) {
        if (divisor <= 0 || densityPercent <= 0) return 0;
        return Math.min(100.0, (double) densityPercent / divisor);
    }

    public static boolean carve(
            int minX, int minZ, int floor, int tailLimit, boolean prepare, IntUnaryOperator random, VeinSink sink) {
        if (!sink.isBedrockFloor(minX + 8, floor, minZ + 8)) return false;
        boolean core = placeBedrockCore(sink, minX + 6 + random.applyAsInt(4), floor, minZ + 6 + random.applyAsInt(4));
        for (int x = 5; x < 11 && !core; x++) {
            for (int z = 5; z < 11 && !core; z++) core = placeBedrockCore(sink, minX + x, floor, minZ + z);
        }
        if (!core) return false;
        for (int x = 5; x < 11; x++) {
            for (int z = 5; z < 11; z++) {
                switch (random.applyAsInt(6)) {
                    case 0 -> sink.bedrock(minX + x, floor, minZ + z, false);
                    case 1, 2 -> sink.bedrock(minX + x, floor, minZ + z, true);
                    default -> {}
                }
            }
        }
        for (int y = 1; y < MUFFIN_INNER.length; y++) {
            for (int x = MUFFIN_INNER[y]; x < MUFFIN_OUTER[y]; x++) {
                for (int z = MUFFIN_INNER[y]; z < MUFFIN_OUTER[y]; z++) {
                    if (prepare) sink.prepareStone(minX + x, floor + y, minZ + z);
                    switch (random.applyAsInt(6)) {
                        case 0 -> sink.ore(minX + x, floor + y, minZ + z, false);
                        case 1, 2 -> sink.ore(minX + x, floor + y, minZ + z, true);
                        default -> {}
                    }
                }
            }
        }
        for (int i = 5 + random.applyAsInt(3); i > 0; i--) {
            int x = 5 + random.applyAsInt(6);
            int z = 5 + random.applyAsInt(6);
            for (int y = floor + MUFFIN_INNER.length; y < tailLimit; y++) {
                switch (random.applyAsInt(7)) {
                    case 0 -> x++;
                    case 1 -> x--;
                    case 2 -> z++;
                    case 3 -> z--;
                    default -> {}
                }
                if (x <= 0 || x >= 15 || z <= 0 || z >= 15) {
                    sink.ore(minX + x, y, minZ + z, true);
                    break;
                }
                if (random.applyAsInt(3) != 0) sink.ore(minX + x, y, minZ + z, true);
            }
        }
        return true;
    }

    private static boolean placeBedrockCore(VeinSink sink, int x, int floor, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!sink.isBedrockFloor(x + dx, floor, z + dz)) return false;
            }
        }
        if (!sink.bedrock(x, floor, z, false)) return false;
        sink.prepareDrillPad(x, floor, z);
        return true;
    }
}

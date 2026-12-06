package gregtech.content.worldgen;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Fluid spring catalog and crater carving shared by platform features and block entities.
 * The source amount is a per-tick roll bound, not a drainable tank capacity.
 */
public final class FluidSprings {
    private static final int CRATER_LAYERS = 7;
    private static final int CRATER_SPRING_CHANCE = 16;

    private FluidSprings() {}

    public record Spring(String name, String fluidId, String blockId, int probability, int indicatorType, int amount) {
        public String blockPath() {
            return "fluid_spring_" + fluidId.substring(fluidId.indexOf(':') + 1);
        }

        public static int positiveAmount(int amount) {
            return Math.max(1, amount);
        }

        public static boolean rolls(IntUnaryOperator random, int amount) {
            return random.applyAsInt(positiveAmount(amount)) == 0;
        }
    }

    public static final List<Spring> ALL = List.of(
            new Spring(
                    "overworld.fluid.oil.extraheavy",
                    "gt6ce:liquid_extra_heavy_oil",
                    "gt6ce:liquid_extra_heavy_oil",
                    400,
                    2,
                    6000),
            new Spring("overworld.fluid.oil.heavy", "gt6ce:liquid_heavy_oil", "gt6ce:liquid_heavy_oil", 400, 2, 6000),
            new Spring(
                    "overworld.fluid.oil.medium", "gt6ce:liquid_medium_oil", "gt6ce:liquid_medium_oil", 400, 2, 6000),
            new Spring("overworld.fluid.oil.light", "gt6ce:liquid_light_oil", "gt6ce:liquid_light_oil", 400, 2, 6000),
            new Spring("overworld.fluid.gas.natural", "gt6ce:gas_natural_gas", "gt6ce:gas_natural_gas", 200, 1, 3000),
            new Spring("overworld.fluid.water", "gt6ce:watergeothermal", "gt6ce:watergeothermal", 100, 3, 500),
            new Spring("overworld.fluid.lava", "minecraft:lava", "minecraft:lava", 200, 1, 1000));

    /** Returns the fixed spring definition, or {@code null} for an unknown or null fluid ID. */
    public static Spring byFluid(String id) {
        return ALL.stream().filter(s -> s.fluidId().equals(id)).findFirst().orElse(null);
    }

    public interface CraterSink {
        void filler(int x, int relativeY, int z);

        boolean fluid(int x, int relativeY, int z);

        boolean bedrock(int x, int z);

        boolean spring(int x, int z);
    }

    /** Returns whether the field placed any fluid or a spring outlet. */
    public static boolean carveCrater(int minX, int minZ, IntUnaryOperator random, CraterSink sink) {
        boolean placed = false;
        for (int i = 0; i < CRATER_LAYERS; i++) {
            for (int x = minX + i; x <= minX + 15 - i; x++) {
                for (int z = minZ + i; z <= minZ + 15 - i; z++) {
                    sink.filler(x, 1 + i, z);
                    if (i > 0) placed |= sink.fluid(x, i, z);
                    if (i > 2 && random.applyAsInt(CRATER_SPRING_CHANCE) == 0 && sink.bedrock(x, z)) {
                        placed |= sink.spring(x, z);
                    }
                }
            }
        }
        return placed;
    }
}

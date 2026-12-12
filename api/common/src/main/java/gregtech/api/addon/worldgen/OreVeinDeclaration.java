package gregtech.api.addon.worldgen;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * One large ore vein, with the same fields as a built-in {@code OreVein}.
 * The original constructor uses legacy heights. The overworld generator stretches them and other
 * dimensions use them as absolute Y values. Select {@link HeightCoordinates#ABSOLUTE} to declare
 * modern coordinates directly, including negative Y.
 * {@code dimension} accepts any resource location. The host's large-vein feature must be registered
 * for that dimension; the built-in biome modifiers cover the overworld, the nether and the end.
 * {@code hostRocks} lists candidate wall-rock material names (for example {@code "Basalt"} or
 * {@code "GraniteBlack"}); an empty list leaves the vein unrestricted in natural stone. In the
 * Overworld, each vein center deterministically picks one entry from {@code hostRocks} for its
 * eccentric wall-rock envelope, and {@code weight} maps monotonically to its independent 3D
 * stratified spacing.
 */
public record OreVeinDeclaration(
        String name,
        String dimension,
        int minY,
        int maxY,
        int weight,
        int density,
        int size,
        String top,
        String bottom,
        String between,
        String spread,
        HeightCoordinates coordinates,
        List<String> hostRocks
) {
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String NETHER = "minecraft:the_nether";
    public static final String END = "minecraft:the_end";

    public OreVeinDeclaration(
            String name, String dimension, int minY, int maxY, int weight, int density, int size,
            String top, String bottom, String between, String spread) {
        this(name, dimension, minY, maxY, weight, density, size, top, bottom, between, spread,
                HeightCoordinates.LEGACY, List.of());
    }

    public OreVeinDeclaration(
            String name, String dimension, int minY, int maxY, int weight, int density, int size,
            String top, String bottom, String between, String spread, HeightCoordinates coordinates) {
        this(name, dimension, minY, maxY, weight, density, size, top, bottom, between, spread,
                coordinates, List.of());
    }

    public OreVeinDeclaration {
        name = WorldgenNames.check(name, "Ore vein");
        dimension = WorldgenNames.dimension(name, dimension);
        Objects.requireNonNull(coordinates, "coordinates").check(name, minY, maxY);
        if (weight <= 0 || density <= 0 || size <= 0)
            throw new IllegalArgumentException("Ore vein '" + name + "' weight, density and size must be positive");
        top = WorldgenNames.material(name, top);
        bottom = WorldgenNames.material(name, bottom);
        between = WorldgenNames.material(name, between);
        spread = WorldgenNames.material(name, spread);
        Objects.requireNonNull(hostRocks, "hostRocks");
        if (hostRocks.isEmpty()) {
            hostRocks = List.of();
        } else {
            var normalized = new LinkedHashSet<String>(hostRocks.size());
            for (String rock : hostRocks) normalized.add(WorldgenNames.material(name, rock));
            hostRocks = List.copyOf(normalized);
        }
    }

    /** Returns a copy of this declaration restricted to the supplied preferred host rock materials. */
    public OreVeinDeclaration withHostRocks(List<String> hostRocks) {
        return new OreVeinDeclaration(
                name, dimension, minY, maxY, weight, density, size, top, bottom, between, spread,
                coordinates, hostRocks);
    }

    /** Returns a copy of this declaration restricted to the supplied preferred host rock materials. */
    public OreVeinDeclaration withHostRocks(String... hostRocks) {
        return withHostRocks(Arrays.asList(Objects.requireNonNull(hostRocks, "hostRocks")));
    }
}

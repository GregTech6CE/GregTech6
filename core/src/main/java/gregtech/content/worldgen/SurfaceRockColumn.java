package gregtech.content.worldgen;

import java.util.function.UnaryOperator;

/**
 * Stateful per-column rock and companion-ore tracker for stratum surface rocks and indicators.
 * Switching to a different rock layer clears {@code lastOre} so deeper companion ores cannot leak
 * across geological boundaries onto unrelated strata or distant surfaces.
 */
public final class SurfaceRockColumn {
    public static final String INITIAL_ROCK = "Deepslate";
    private static final long CHANCE_DOMAIN = WorldgenRandom.domain("surface_rock.chance");
    private static final long PEBBLE_DOMAIN = WorldgenRandom.domain("surface_rock.pebble");

    public record Pebble(String material, boolean indicator) {
        public boolean shouldPlace(boolean surfaceRocks) {
            return indicator || surfaceRocks;
        }
    }

    private String lastRock = INITIAL_ROCK;
    private String lastOre;
    private int lastOreY = Integer.MIN_VALUE;
    private boolean canPlaceRocks;

    public String lastRock() {
        return lastRock;
    }

    public String lastOre() {
        return lastOre;
    }

    public boolean canPlaceRocks() {
        return canPlaceRocks;
    }

    /** Records a natural or stratum rock block; changing rock clears any tracked companion ore. */
    public void replaced(String surfaceMaterial) {
        if (!surfaceMaterial.equals(lastRock)) {
            lastOre = null;
            lastOreY = Integer.MIN_VALUE;
        }
        lastRock = surfaceMaterial;
        canPlaceRocks = true;
    }

    /** Records a companion or contact ore placed at {@code y} when it carries surface indicators. */
    public void ore(String material, boolean indicators, int y) {
        if (indicators) {
            lastOre = material;
            lastOreY = y;
        }
    }

    public void bedrock() {
        canPlaceRocks = true;
    }

    public void opaque(boolean suitable) {
        canPlaceRocks = suitable;
    }

    public void reset() {
        lastOre = null;
        lastOreY = Integer.MIN_VALUE;
        canPlaceRocks = false;
    }

    public void gap() {
        reset();
        lastRock = "Stone";
    }

    /**
     * Rolls the stratum pebble check at {@code y} and resolves either a crushing-target indicator
     * (when a tracked ore is within {@link SurfaceIndicatorSettings#stratumMaxOreTraceDepth()})
     * or a plain rock pebble for {@link #lastRock()}. Returns {@code null} when not eligible or missed.
     */
    public Pebble trySample(
            int y, long positionSeed, SurfaceIndicatorSettings settings, UnaryOperator<String> targetCrushing) {
        int divisor = settings.stratumChanceDivisor();
        if (!canPlaceRocks || divisor <= 0) return null;
        if (WorldgenRandom.of(positionSeed ^ CHANCE_DOMAIN).nextInt(divisor) != 0) return null;
        boolean oreInRange = lastOre != null && y >= lastOreY && (y - lastOreY) <= settings.stratumMaxOreTraceDepth();
        if (oreInRange && WorldgenRandom.of(positionSeed ^ PEBBLE_DOMAIN).nextBoolean()) {
            return new Pebble(targetCrushing.apply(lastOre), true);
        }
        return new Pebble(lastRock, false);
    }
}

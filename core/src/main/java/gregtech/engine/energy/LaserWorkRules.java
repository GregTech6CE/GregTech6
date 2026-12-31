package gregtech.engine.energy;

import gregtech.content.energy.LaserSpec;

/** Original waste-per-tick converters; capacities are bounded by the five-tier LaserSpec catalog. */
public final class LaserWorkRules {
    private LaserWorkRules() {}

    public static long capacity(LaserSpec spec) {
        return spec.input() * 2;
    }

    public static long converted(LaserSpec spec, long value) {
        return value * spec.output() / spec.input();
    }

    public static boolean active(LaserSpec spec, long output, boolean stopped) {
        return !stopped && output >= Math.max(1, spec.output() / 2);
    }

    public static boolean acceptsFace(boolean backOnly, int front, int side) {
        return side < 0 || (backOnly ? side == (front ^ 1) : side != front);
    }
}

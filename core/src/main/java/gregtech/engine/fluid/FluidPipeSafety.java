package gregtech.engine.fluid;

/** Pipe temperature rules from GT6 MultiTileEntityPipeFluid.onServerTickPre. */
public final class FluidPipeSafety {
    private FluidPipeSafety() {}

    /** First occupied channel replaces the previous tick's temperature, even when colder. */
    public static long observeTemperature(long current, long fluid, boolean first) {
        return first ? fluid : Math.max(current, fluid);
    }

    /** One kelvin per empty world tick, stopping at ambient in either direction. */
    public static long emptyTemperature(long lastFlow, long environment, long elapsed) {
        long drift = Math.min(elapsed, Math.abs(environment - lastFlow));
        return lastFlow + Long.compare(environment, lastFlow) * drift;
    }
}

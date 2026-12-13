package gregtech.api.addon;

/** Declaration limits shared by the addon types. */
public final class AddonLimits {
    /** Largest accepted energy per tick, in energy units. */
    public static final long MAX_PER_TICK = 1_000_000_000_000L;
    /** Largest tank or fluid-buffer capacity, in millibuckets. */
    public static final int MAX_CAPACITY = 1_024_000_000;
    /** Largest processing efficiency, in parts per 10,000. */
    public static final int MAX_EFFICIENCY = 100_000;
    /** Largest accepted processing parallel for a recipe machine. */
    public static final int MAX_PARALLEL = 1_000_000;
    /** Default processing efficiency, in parts per 10,000 (10,000 is 100%). */
    public static final int DEFAULT_EFFICIENCY = 10_000;
    /** @deprecated Legacy tier limit for existing addons. Machine declarations accept any positive tier. */
    @Deprecated(since = "1.16.0")
    public static final int MAX_TIER = 255;
    /** Highest light level a declaration may require. */
    public static final int MAX_LIGHT_LEVEL = 15;

    private AddonLimits() {}
}

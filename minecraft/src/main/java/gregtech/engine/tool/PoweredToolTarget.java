package gregtech.engine.tool;

import net.minecraft.core.Direction;

/** Tool work performed without a player; budget and return value are GT6 tool wear units. */
public interface PoweredToolTarget {
    /** Whether this target accepts powered hammer strikes on {@code side}. */
    default boolean supportsPoweredHammer(Direction side) {
        return false;
    }

    default long usePoweredHammer(Direction side, long budget, int quality) {
        return 0;
    }

    default boolean usePoweredIgniter(Direction side, long budget, int quality) {
        return false;
    }
}

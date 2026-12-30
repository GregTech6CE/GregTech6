package gregtech.engine.fluid;

/** Whole-level water transfers from fluid pipes to cauldrons. */
public final class FluidPipeChannels {
    private FluidPipeChannels() {}

    /** Cauldron increments cost ceil(increments * 1000 / 3), paid in one operation. */
    public static int cauldronCost(int currentLevel, long available) {
        if (currentLevel < 0 || currentLevel >= 3) return 0;
        for (int increments = 3 - currentLevel; increments > 0; increments--) {
            int cost = (increments * 1000 + 2) / 3;
            if (available >= cost) return cost;
        }
        return 0;
    }
}

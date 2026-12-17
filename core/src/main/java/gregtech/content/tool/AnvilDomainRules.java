package gregtech.content.tool;
/** Pure GT6 top/side routing and overflow-safe wear. Direction ordinals are DOWN,UP,NORTH,SOUTH,WEST,EAST. */
public final class AnvilDomainRules {
    static final int TABLE_INSET = 2;

    private AnvilDomainRules() {}

    public static int surface(int facing, int side, double half, boolean powered) {
        // Only the two lowered ends extend beyond the table and base along the long axis.
        if (powered && (side == 0 || side == 1)) return 0;
        if (side == 1 && half >= TABLE_INSET / 16d && half <= 1 - TABLE_INSET / 16d) return 0;
        if (side < 1 || side > 5) throw new IllegalArgumentException("Anvil face");
        // The small end rotates counterclockwise from the facing. Even sides point toward lower coordinates.
        int smallSide = switch (facing) {
            case 2 -> 4;
            case 5 -> 2;
            case 3 -> 5;
            case 4 -> 3;
            default -> throw new IllegalArgumentException("Anvil facing");
        };
        boolean small = side / 2 == smallSide / 2 ? side == smallSide : (smallSide % 2 == 0 ? half < .5 : half > .5);
        return small ? 1 : 2;
    }

    public static long wear(long energyPerTick, long duration, int fatigueLevel, int hasteLevel) {
        // BigInteger keeps high-tier recipe energy and potion multipliers from overflowing.
        var power = java.math.BigInteger.valueOf(energyPerTick)
                .abs()
                .multiply(java.math.BigInteger.valueOf(Math.max(1, duration)));
        var base = power.add(java.math.BigInteger.valueOf(3))
                .divide(java.math.BigInteger.valueOf(4))
                .max(java.math.BigInteger.valueOf(10000));
        var divisor = java.math.BigInteger.valueOf(1L + Math.max(0, hasteLevel));
        return base.multiply(java.math.BigInteger.valueOf(1L + Math.max(0, fatigueLevel)))
                .add(divisor.subtract(java.math.BigInteger.ONE))
                .divide(divisor)
                .min(java.math.BigInteger.valueOf(Long.MAX_VALUE))
                .longValue();
    }
}

package gregtech.content.tool;

/** Pure GT6 top/side routing, 6-face automation I/O roles, and overflow-safe wear.
 * Direction ordinals are DOWN(0), UP(1), NORTH(2), SOUTH(3), WEST(4), EAST(5). */
public final class AnvilDomainRules {
    static final int TABLE_INSET = 2;

    public enum IoRole {
        BOTTOM_OUTPUT,
        SMALL_END_SLOT0,
        BIG_END_SLOT1,
        BALANCED_INPUT
    }

    private AnvilDomainRules() {}

    /** Small-end side ordinal rotating counterclockwise from the anvil facing. */
    public static int smallEnd(int facing) {
        return switch (facing) {
            case 2 -> 4;
            case 5 -> 2;
            case 3 -> 5;
            case 4 -> 3;
            default -> throw new IllegalArgumentException("Anvil facing");
        };
    }

    /** Big-end side ordinal rotating clockwise from the anvil facing. */
    public static int bigEnd(int facing) {
        return switch (facing) {
            case 2 -> 5;
            case 5 -> 3;
            case 3 -> 4;
            case 4 -> 2;
            default -> throw new IllegalArgumentException("Anvil facing");
        };
    }

    /** Maps each face of a placed anvil to its automation I/O role. */
    public static IoRole ioRole(int facing, int side) {
        if (side < 0 || side > 5) throw new IllegalArgumentException("Anvil face");
        if (side == 0) return IoRole.BOTTOM_OUTPUT;
        if (side == smallEnd(facing)) return IoRole.SMALL_END_SLOT0;
        if (side == bigEnd(facing)) return IoRole.BIG_END_SLOT1;
        return IoRole.BALANCED_INPUT;
    }

    /** Split of an incoming batch across {@code work[0]} and {@code work[1]}. */
    public record BalancedSplit(int toSlot0, int toSlot1) {
        public int total() {
            return toSlot0 + toSlot1;
        }
    }

    /**
     * Distributes an incoming batch across {@code work[0]} and {@code work[1]} so both slots stay
     * balanced (1:1 alternating, filling the lower-count slot first). Deterministic and stateless so
     * {@code simulate=true} and {@code simulate=false} agree for every batch size.
     */
    public static BalancedSplit balancedInsertBatch(int amount, int count0, int space0, int count1, int space1) {
        int remaining = Math.max(0, amount);
        int free0 = Math.max(0, space0);
        int free1 = Math.max(0, space1);
        if (remaining == 0 || (free0 == 0 && free1 == 0)) return new BalancedSplit(0, 0);
        if (free0 == 0) return new BalancedSplit(0, Math.min(remaining, free1));
        if (free1 == 0) return new BalancedSplit(Math.min(remaining, free0), 0);

        int add0 = 0;
        int add1 = 0;
        if (count0 < count1) {
            int catchUp = Math.min(remaining, Math.min(free0, count1 - count0));
            add0 += catchUp;
            free0 -= catchUp;
            remaining -= catchUp;
        } else if (count1 < count0) {
            int catchUp = Math.min(remaining, Math.min(free1, count0 - count1));
            add1 += catchUp;
            free1 -= catchUp;
            remaining -= catchUp;
        }
        if (remaining > 0 && free0 > 0 && free1 > 0) {
            int pairs = Math.min(remaining / 2, Math.min(free0, free1));
            add0 += pairs;
            add1 += pairs;
            free0 -= pairs;
            free1 -= pairs;
            remaining -= pairs * 2;
            if (remaining > 0 && free0 > 0 && (count0 + add0) <= (count1 + add1)) {
                add0++;
                free0--;
                remaining--;
            }
        }
        if (remaining > 0 && free0 > 0) {
            int extra = Math.min(remaining, free0);
            add0 += extra;
            remaining -= extra;
        }
        if (remaining > 0 && free1 > 0) {
            add1 += Math.min(remaining, free1);
        }
        return new BalancedSplit(add0, add1);
    }

    public static int surface(int facing, int side, double half, boolean powered) {
        // Only the two lowered ends extend beyond the table and base along the long axis.
        if (powered && (side == 0 || side == 1)) return 0;
        if (side == 1 && half >= TABLE_INSET / 16d && half <= 1 - TABLE_INSET / 16d) return 0;
        if (side < 1 || side > 5) throw new IllegalArgumentException("Anvil face");
        // The small end rotates counterclockwise from the facing. Even sides point toward lower coordinates.
        int smallSide = smallEnd(facing);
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

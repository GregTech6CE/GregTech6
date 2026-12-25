package gregtech.content.tool;

/**
 * Pure KU packet-consumption and tool-configured mode rules for the automatic hammer.
 *
 * <p>Per GT6 {@code WASTE_ENERGY} semantics, an enabled hammer always accepts valid-voltage KU
 * packets so upstream kinetic engines do not stall behind silent backpressure; players save fuel
 * by attaching an Activity Detector (Possible) cover to gate the upstream power source.
 * Forward (+KU) packets charge stored work while the hammer is ready, and reverse (-KU) packets
 * trigger a strike once stored work reaches the required energy while preserving partially charged
 * work across multi-cycle bronze strikes. Oversized KU packets exceeding the hammer's input limit
 * are discarded (consumed without charging, striking, or exploding). When unready (empty anvil,
 * unmet readiness condition, full output buffer, or unsupported target), incoming KU is dissipated
 * without striking.
 */
public final class AutoHammerControl {
    /** Sentinel for a ready generic {@code PoweredToolTarget} without a predeclared wear cost. */
    public static final long UNKNOWN_TARGET_ENERGY = -1L;

    /** Screwdriver-cycled strike surface override for an adjacent anvil. */
    public enum StrikeMode {
        CONTACT_FACE("contact_face"),
        FORCE_TOP("force_top"),
        FORCE_SMALL("force_small"),
        FORCE_BIG("force_big");

        private final String id;

        StrikeMode(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public StrikeMode cycle(boolean reverse) {
            StrikeMode[] all = values();
            return all[(ordinal() + (reverse ? all.length - 1 : 1)) % all.length];
        }

        public static StrikeMode fromId(String id) {
            if (id == null || id.isEmpty()) return CONTACT_FACE;
            for (StrikeMode mode : values()) {
                if (mode.id.equals(id)) return mode;
            }
            return CONTACT_FACE;
        }
    }

    /** Monkey-wrench-cycled workpiece readiness condition driving both hammer strikes and {@code coverPossible}. */
    public enum ReadinessMode {
        NON_EMPTY("non_empty"),
        SINGLE_SLOT("single_slot"),
        BOTH_SLOTS("both_slots");

        private final String id;

        ReadinessMode(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public ReadinessMode cycle(boolean reverse) {
            ReadinessMode[] all = values();
            return all[(ordinal() + (reverse ? all.length - 1 : 1)) % all.length];
        }

        public boolean allowsAnvil(boolean slot0Occupied, boolean slot1Occupied) {
            return switch (this) {
                case NON_EMPTY -> slot0Occupied || slot1Occupied;
                case SINGLE_SLOT -> slot0Occupied != slot1Occupied;
                case BOTH_SLOTS -> slot0Occupied && slot1Occupied;
            };
        }

        public boolean allowsNonAnvil() {
            return this == NON_EMPTY;
        }

        public static ReadinessMode fromId(String id) {
            if (id == null || id.isEmpty()) return NON_EMPTY;
            for (ReadinessMode mode : values()) {
                if (mode.id.equals(id)) return mode;
            }
            return NON_EMPTY;
        }
    }

    private AutoHammerControl() {}

    public record PacketDecision(long accepted, long nextEnergy, boolean nextPullingBack) {
        public static PacketDecision reject(long energy, boolean pullingBack) {
            return new PacketDecision(0, energy, pullingBack);
        }
    }

    public static PacketDecision inject(
            long storedEnergy,
            boolean pullingBack,
            long inputRating,
            long minInput,
            long size,
            long amount,
            long requiredEnergy) {
        if (size == 0 || size == Long.MIN_VALUE || amount <= 0) {
            return PacketDecision.reject(storedEnergy, pullingBack);
        }
        if (Math.abs(size) < minInput) {
            return PacketDecision.reject(storedEnergy, pullingBack);
        }
        if (AutomaticToolRules.overvoltage(size, inputRating)) {
            // Discard oversized KU packets without charging, striking, or exploding.
            return new PacketDecision(amount, storedEnergy, pullingBack);
        }
        if (requiredEnergy == 0) {
            // Unready hammer still consumes valid KU per GT6 WASTE_ENERGY without charging or striking.
            return new PacketDecision(amount, 0, false);
        }
        if (size > 0) {
            long nextEnergy = AutomaticToolRules.hammerStored(storedEnergy, size, amount);
            return new PacketDecision(amount, nextEnergy, false);
        }
        // Negative half-cycle: always accept incoming KU; pull back only once enough work is charged,
        // preserving accumulated work across multi-cycle bronze strikes.
        boolean readyToStrike = storedEnergy > 0 && (requiredEnergy < 0 || storedEnergy >= requiredEnergy);
        return new PacketDecision(amount, storedEnergy, pullingBack || readyToStrike);
    }

    public static long wearToKu(long wear) {
        if (wear <= 0) return 0;
        return (wear + 9L) / 10L;
    }
}

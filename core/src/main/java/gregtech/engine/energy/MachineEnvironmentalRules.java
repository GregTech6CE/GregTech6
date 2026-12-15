package gregtech.engine.energy;

/** GT6 {@code TileEntityBase01Root#doDefaultStructuralChecks} decision rules without world access. */
public final class MachineEnvironmentalRules {
    /** Upstream {@code mTimer % 600 == 5} cadence applied to world game time. */
    public static final int CHECK_PERIOD_TICKS = 600;

    public static final int CHECK_PHASE_TICK = 5;
    public static final float AREA_EXPLOSION_POWER = 4.0F;
    public static final float BREAKING_POWER = 0.1F;

    public enum Hazard {
        FIRE,
        WATER,
        RAIN,
        THUNDER
    }

    /** Effective values of the eight {@code [machines]} environmental hazard rules. */
    public record RuleState(
            boolean fireExplosion,
            boolean fireBreaking,
            boolean rainExplosion,
            boolean rainBreaking,
            boolean waterExplosion,
            boolean waterBreaking,
            boolean thunderExplosion,
            boolean thunderBreaking) {
        public boolean anyEnabled() {
            return fireExplosion
                    || fireBreaking
                    || rainExplosion
                    || rainBreaking
                    || waterExplosion
                    || waterBreaking
                    || thunderExplosion
                    || thunderBreaking;
        }

        public boolean explosionEnabled(Hazard hazard) {
            return switch (hazard) {
                case FIRE -> fireExplosion;
                case RAIN -> rainExplosion;
                case WATER -> waterExplosion;
                case THUNDER -> thunderExplosion;
            };
        }

        public boolean breakingEnabled(Hazard hazard) {
            return switch (hazard) {
                case FIRE -> fireBreaking;
                case RAIN -> rainBreaking;
                case WATER -> waterBreaking;
                case THUNDER -> thunderBreaking;
            };
        }

        public boolean active(Hazard hazard) {
            return explosionEnabled(hazard) || breakingEnabled(hazard);
        }

        /** Explosion power for a confirmed hazard hit, or zero when both rules for that hazard are disabled. */
        public float power(Hazard hazard, boolean explodingEnergy) {
            if (explosionEnabled(hazard)) return explodingEnergy ? AREA_EXPLOSION_POWER : BREAKING_POWER;
            return breakingEnabled(hazard) ? BREAKING_POWER : 0.0F;
        }
    }

    private MachineEnvironmentalRules() {}

    public static boolean onCheckPhase(long gameTime) {
        return Math.floorMod(gameTime - CHECK_PHASE_TICK, CHECK_PERIOD_TICKS) == 0;
    }

    /** Test overrides take priority; a cleared ({@code null}) override restores the configured value. */
    public static boolean effectiveRule(boolean configured, Boolean override) {
        return override != null ? override : configured;
    }
}

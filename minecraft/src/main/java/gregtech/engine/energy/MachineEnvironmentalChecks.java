package gregtech.engine.energy;

import gregtech.GregTechConfig;
import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.MachineEnvironmentalRules.Hazard;
import gregtech.engine.energy.MachineEnvironmentalRules.RuleState;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * GT6 {@code TileEntityBase01Root#doDefaultStructuralChecks}, invoked from each applicable device's server tick
 * on the 600-tick check phase while active/running.
 */
public final class MachineEnvironmentalChecks {
    private static volatile RandomSource hazardRandomOverride;
    private static volatile Boolean checkPhaseOverride;

    interface WorldView {
        boolean isClientSide();

        long gameTime();

        boolean hasChunkAt(BlockPos pos);

        boolean isBurning(BlockPos pos);

        boolean hasFluid(BlockPos pos);

        boolean isRainingAt(BlockPos pos);

        boolean isThundering();

        RandomSource random();
    }

    @FunctionalInterface
    interface DamageAction {
        void apply(BlockEntity machine, float power);
    }

    private MachineEnvironmentalChecks() {}

    /** Periodic environmental check called at the end of a working device's own server tick. */
    public static <T extends BlockEntity & IEnergyBlock> boolean tick(T machine) {
        return tick(machine, machine);
    }

    public static boolean tick(BlockEntity machine, IEnergyBlock energy) {
        if (machine == null || machine.isRemoved() || energy == null) return false;
        Level level = machine.getLevel();
        if (level == null || level.isClientSide) return true;
        if (!isCheckPhase(level.getGameTime())) return true;
        if (!GregTechConfig.anyEnvironmentalRuleEnabled()) return true;
        return check(
                machine, energy, new LevelWorld(level), GregTechConfig.environmentalRules(), MachineOverload::explode);
    }

    static boolean check(
            BlockEntity machine, IEnergyBlock energy, WorldView world, RuleState rules, DamageAction damage) {
        if (machine == null || machine.isRemoved() || energy == null) return false;
        if (world.isClientSide()) return true;
        if (!isCheckPhase(world.gameTime())) return true;
        if (!rules.anyEnabled()) return true;

        BlockPos origin = machine.getBlockPos();
        RandomSource random = world.random();
        for (EnergyType type : energy.getEnergyTypes(null)) {
            if (rules.active(Hazard.FIRE) && GregTechTags.Energy.ALL_WEAK_TO_FIRE.contains(type)) {
                for (Direction side : Direction.values()) {
                    if (energy.isFireProof(side)) continue;
                    BlockPos adjacent = origin.relative(side);
                    if (world.hasChunkAt(adjacent) && world.isBurning(adjacent) && random.nextInt(10) == 0) {
                        return trigger(machine, type, Hazard.FIRE, rules, damage);
                    }
                }
            }

            boolean waterRule = rules.active(Hazard.WATER) && GregTechTags.Energy.ALL_WEAK_TO_WATER.contains(type);
            boolean rainRule = rules.active(Hazard.RAIN) && GregTechTags.Energy.ALL_WEAK_TO_WATER.contains(type);
            if (waterRule || rainRule) {
                for (Direction side : Direction.values()) {
                    if (side == Direction.DOWN) continue;
                    boolean checkWater = waterRule && !energy.isWaterProof(side);
                    boolean checkRain = rainRule && !energy.isRainProof(side);
                    if (!checkWater && !checkRain) continue;
                    BlockPos adjacent = origin.relative(side);
                    if (!world.hasChunkAt(adjacent)) continue;
                    if (checkWater && world.hasFluid(adjacent)) {
                        return trigger(machine, type, Hazard.WATER, rules, damage);
                    }
                    if (checkRain && world.isRainingAt(adjacent) && random.nextInt(100) == 0) {
                        return trigger(machine, type, Hazard.RAIN, rules, damage);
                    }
                }
            }

            if (rules.active(Hazard.THUNDER)
                    && GregTechTags.Energy.ALL_WEAK_TO_THUNDER.contains(type)
                    && world.isThundering()) {
                for (Direction side : Direction.values()) {
                    if (side == Direction.DOWN || energy.isThunderProof(side)) continue;
                    BlockPos adjacent = origin.relative(side);
                    if (world.hasChunkAt(adjacent) && world.isRainingAt(adjacent) && random.nextInt(1000) == 0) {
                        return trigger(machine, type, Hazard.THUNDER, rules, damage);
                    }
                }
            }
        }
        return true;
    }

    private static boolean trigger(
            BlockEntity machine, EnergyType type, Hazard hazard, RuleState rules, DamageAction damage) {
        float power = rules.power(hazard, GregTechTags.Energy.ALL_EXPLODING.contains(type));
        if (power <= 0.0F) return true;
        damage.apply(machine, power);
        return false;
    }

    private static boolean isCheckPhase(long gameTime) {
        Boolean override = checkPhaseOverride;
        return override != null ? override : MachineEnvironmentalRules.onCheckPhase(gameTime);
    }

    /** Runtime tests only: replace the hazard roll source without changing level randomness; {@code null} clears it. */
    public static void overrideHazardRandomForTesting(@Nullable RandomSource random) {
        hazardRandomOverride = random;
    }

    /**
     * Runtime tests only: force the 600-tick environmental check phase on or off so GameTests do not idle for
     * hundreds of ticks; {@code null} restores the production {@code gameTime % 600 == 5} schedule.
     */
    public static void overrideCheckPhaseForTesting(@Nullable Boolean active) {
        checkPhaseOverride = active;
    }

    private static final class LevelWorld implements WorldView {
        private final Level level;

        LevelWorld(Level level) {
            this.level = level;
        }

        @Override
        public boolean isClientSide() {
            return level.isClientSide;
        }

        @Override
        public long gameTime() {
            return level.getGameTime();
        }

        @Override
        public boolean hasChunkAt(BlockPos pos) {
            return level.hasChunkAt(pos);
        }

        @Override
        public boolean isBurning(BlockPos pos) {
            return level.getBlockState(pos).getBlock() instanceof BaseFireBlock;
        }

        @Override
        public boolean hasFluid(BlockPos pos) {
            return !level.getFluidState(pos).isEmpty();
        }

        @Override
        public boolean isRainingAt(BlockPos pos) {
            return level.isRainingAt(pos);
        }

        @Override
        public boolean isThundering() {
            return level.isThundering();
        }

        @Override
        public RandomSource random() {
            RandomSource override = hazardRandomOverride;
            return override != null ? override : level.random;
        }
    }
}

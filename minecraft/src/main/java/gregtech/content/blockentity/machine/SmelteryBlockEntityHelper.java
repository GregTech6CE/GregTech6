package gregtech.content.blockentity.machine;

import gregtech.content.data.GregTechConstants;
import gregtech.engine.machine.ITileEntityMold;
import gregtech.util.GTEntityHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.AABB;

/** Shared utilities for smeltery block entities (GT6 {@code TileEntityBase07Paintable} helpers). */
public final class SmelteryBlockEntityHelper {
    private SmelteryBlockEntityHelper() {}

    /** GT6 biome-temperature-to-Kelvin conversion. */
    public static long environmentTemperature(net.minecraft.world.level.LevelReader level, BlockPos pos) {
        if (level == null) return GregTechConstants.DEF_ENV_TEMP;
        float biomeTemp = level.getBiome(pos).value().getBaseTemperature();
        return GregTechConstants.C + Math.round(biomeTemp * 20.0F);
    }

    /** Direct pours bypass the native capability wrappers. A previous portion may have melted the target. */
    static boolean canPourInto(ITileEntityMold mold) {
        if (!(mold instanceof MachineBlockEntity machine)) return mold != null;
        return machine.permitsWorldTransfer(true);
    }

    /** GT6 meltdown: replace block with flowing lava, damage nearby entities with heat. */
    static void meltdown(MachineBlockEntity machine) {
        if (!machine.canMutate()) return;
        Level level = machine.getLevel();
        BlockPos pos = machine.getBlockPos();
        level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
        if (!machine.canMutate() || !machine.revalidateAfterCallback()) return;
        level.setBlock(pos, Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 4), Block.UPDATE_ALL);
        AABB area = new AABB(pos).inflate(0.5);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            GTEntityHelper.applyHeatDamage(entity, 4.0F);
        }
    }

    /** Vaporize boiling mold/basin content with a hiss and smoke puff, leaving the hull intact. */
    public static void vaporize(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) return;
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                    ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.2, 0.15, 0.2, 0.02);
        }
    }

    public static byte directionToBit(Direction d) {
        return (byte) (1 << d.ordinal());
    }

    /**
     * Heat damage when picking up a hot solid without protection.
     *
     * <p>GT6 has exactly one rule for "a surface of temperature T hurts to touch":
     * {@code UT.Entities.applyTemperatureDamage(entity, temperature, 1, 5.0F)} - above 320&nbsp;K it
     * deals {@code max(1, min(5, (T - 300) / 50))}, below 260&nbsp;K it freezes instead - and it also
     * applies GT6's protections (creative mode, a full heat/frost hazard suit, blazes and fire
     * resistance). The port shares that rule with the fluid pipes and the burning boxes, so the
     * same molten metal cannot burn for 6.8 points here and 5.0 points there.
     */
    public static void applyHeatDamage(Player player, long temperatureK) {
        GTEntityHelper.applyContactTemperatureDamage(player, temperatureK);
    }
}

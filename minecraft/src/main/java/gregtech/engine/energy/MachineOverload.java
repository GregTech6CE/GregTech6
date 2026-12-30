/* Copyright (c) 2025 GregTech-6 Team; Gregorius Techneticies.
 * LGPL-3.0-or-later. Adapted from TileEntityBase01Root.overcharge. */
package gregtech.engine.energy;

import gregtech.GregTechConfig;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.OriginalRotaryConverter;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Native effects of the original optional overload policy; packet limits stay in each device. */
public final class MachineOverload {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private MachineOverload() {}

    public static void apply(BlockEntity machine, long size, String energy) {
        var type = GregTechTags.Energy.ALL.stream()
                .filter(tag -> tag.name().equalsIgnoreCase(energy)
                        || GregTechTags.Energy.id(tag).equals(energy))
                .findFirst()
                .orElse(null);
        apply(machine, size, type);
    }

    public static void apply(BlockEntity machine, long size, EnergyType type) {
        var level = machine.getLevel();
        if (level == null || level.isClientSide) return;
        var pos = machine.getBlockPos();
        boolean exploded = false;
        if (GregTechConfig.breakByOverload()) {
            float power = type == null ? 0.1F : OriginalRotaryConverter.overloadPower(size, type);
            exploded = tryExplode(machine, GregTechConfig.explodeByOverload() ? power : 0.1F);
        }
        // GT6 maps kinetic interruption to random.break, even with both damage options disabled.
        boolean kinetic = type != null && GregTechTags.Energy.ALL_KINETIC.contains(type);
        if (kinetic) level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1, 1);
        else if (!exploded) playExplosionSound(level, pos);
        LOGGER.warn("Machine overcharged at {} with {} {}", pos, size, type == null ? "unknown energy" : type.name());
    }

    /** Direct source explode(), also used by the automatic hammer's deliberate overload exception. */
    public static void explode(BlockEntity machine, float power) {
        tryExplode(machine, power);
    }

    private static boolean tryExplode(BlockEntity machine, float power) {
        var level = machine.getLevel();
        if (level == null
                || level.isClientSide
                || power <= 0
                || machine.isRemoved()
                || level.getBlockEntity(machine.getBlockPos()) != machine) return false;
        var pos = machine.getBlockPos();
        if (!gregtech.content.cover.CoverDrops.withoutDrops(machine, () -> level.removeBlock(pos, false))) return false;
        if (machine instanceof gregtech.engine.inventory.BlockContents contents) {
            contents.dropContents();
        }
        if (power >= 1) {
            level.explode(
                    null,
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5,
                    power,
                    Level.ExplosionInteraction.BLOCK);
        } else {
            playExplosionSound(level, pos);
        }
        return true;
    }

    private static void playExplosionSound(Level level, BlockPos pos) {
        level.playSound(null, pos, Mc.sound(SoundEvents.GENERIC_EXPLODE), SoundSource.BLOCKS, 1, 1);
    }
}

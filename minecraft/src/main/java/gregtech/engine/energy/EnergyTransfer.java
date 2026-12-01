package gregtech.engine.energy;

import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.util.GTEnergySides;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Energy network helpers (GT6 {@code ITileEntityEnergy.Util}).
 */
public final class EnergyTransfer {
    private EnergyTransfer() {}

    public static long emitEnergyToNetwork(GregTechTags.Tag energyType, long size, long amount, IEnergyBlock emitter) {
        if (!(emitter instanceof BlockEntity blockEntity) || amount <= 0) {
            return 0;
        }
        long used = 0;
        if (!MachineEnvironmentalChecks.check(blockEntity, emitter)) return 0;
        for (Direction side : GTEnergySides.ALL) {
            if (emitter.isEnergyEmittingTo(energyType, side, false)) {
                used += emitEnergyToSide(energyType, side, size, amount - used, blockEntity);
                if (used >= amount) {
                    break;
                }
            }
        }
        return used;
    }

    public static long emitEnergyToSide(
            GregTechTags.Tag energyType, Direction sideOutOf, long size, long amount, BlockEntity emitter) {
        return emitEnergyTo(energyType, sideOutOf, 1, size, amount, emitter);
    }

    /** Sends energy to a position along an output face, including the standard compatibility bridges. */
    public static long emitEnergyTo(
            GregTechTags.Tag energyType,
            Direction sideOutOf,
            int distance,
            long size,
            long amount,
            BlockEntity emitter) {
        var level = emitter.getLevel();
        if (amount <= 0
                || distance < 1
                || level == null
                || !MachineEnvironmentalChecks.check(emitter, EnergyBlockViews.view(emitter))) return 0;
        BlockPos position = emitter.getBlockPos().relative(sideOutOf, distance);
        if (!level.hasChunkAt(position)) return 0;
        BlockEntity receiver = level.getBlockEntity(position);
        return receiver == null
                ? 0
                : insertEnergyInto(energyType, GTEnergySides.receiverSide(sideOutOf), size, amount, receiver);
    }

    public static long insertEnergyInto(
            GregTechTags.Tag energyType, @Nullable Direction sideInto, long size, long amount, BlockEntity receiver) {
        if (amount <= 0 || size == 0) return 0;
        IEnergyBlock energyBlock = EnergyBlockViews.view(receiver);
        if (energyBlock != null) {
            if (energyBlock.isEnergyAcceptingFrom(energyType, sideInto, false)
                    && !MachineEnvironmentalChecks.check(receiver, energyBlock)) return 0;
            return energyBlock.doEnergyInjection(energyType, sideInto, size, amount, true);
        }
        return EnergyCompat.insertEnergyInto(energyType, sideInto, size, amount, receiver);
    }

    public static long extractEnergyFrom(
            GregTechTags.Tag energyType, @Nullable Direction sideOutOf, long size, long amount, BlockEntity receiver) {
        IEnergyBlock energyBlock = EnergyBlockViews.view(receiver);
        if (energyBlock != null) {
            return energyBlock.doEnergyExtraction(energyType, sideOutOf, size, amount, true);
        }
        return EnergyCompat.extractEnergyFrom(energyType, sideOutOf, size, amount, receiver);
    }

    /** Units transferred per tick at rated output (HU/Steam amount or EU packet count). */
    public static long unitsFromEuRate(long euPerTick, GregTechTags.Tag energyType) {
        if (energyType == GregTechTags.Energy.STEAM) {
            return euPerTick * GregTechConstants.STEAM_PER_EU;
        }
        return euPerTick;
    }
}

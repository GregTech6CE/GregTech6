package gregtech.engine.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.util.GTEnergySides;
import java.util.function.LongConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Energy network helpers (GT6 {@code ITileEntityEnergy.Util}).
 */
public final class EnergyTransfer {
    private EnergyTransfer() {}

    public static long emitEnergyToNetwork(EnergyType energyType, long size, long amount, EnergyBlock emitter) {
        return emitEnergyToNetwork(energyType, size, amount, emitter, null);
    }

    /** Each face confirms independently; a later receiver or invalidation listener can still throw. */
    public static long emitEnergyToNetwork(
            EnergyType energyType, long size, long amount, EnergyBlock emitter, @Nullable LongConsumer receipt) {
        if (!(emitter instanceof BlockEntity blockEntity) || blockEntity.isRemoved() || amount <= 0) {
            return 0;
        }
        long used = 0;
        for (Direction side : GTEnergySides.ALL) {
            if (blockEntity.isRemoved()) {
                break;
            }
            if (emitter.isEnergyEmittingTo(energyType, side, false)) {
                used += emitEnergyToSide(energyType, side, size, amount - used, blockEntity, receipt);
                if (used >= amount || emitter instanceof MachineBlockEntity host && !host.permitsTransfer(false)) {
                    break;
                }
            }
        }
        return used;
    }

    public static long emitEnergyToSide(
            EnergyType energyType, Direction sideOutOf, long size, long amount, BlockEntity emitter) {
        return emitEnergyToSide(energyType, sideOutOf, size, amount, emitter, null);
    }

    public static long emitEnergyToSide(
            EnergyType energyType,
            Direction sideOutOf,
            long size,
            long amount,
            BlockEntity emitter,
            @Nullable LongConsumer receipt) {
        if (emitter == null || emitter.isRemoved() || amount <= 0 || emitter.getLevel() == null) {
            return 0;
        }
        BlockEntity receiver = GTEnergySides.getNeighbor(emitter.getLevel(), emitter.getBlockPos(), sideOutOf);
        if (receiver == null) {
            return 0;
        }
        long accepted = insertEnergyInto(energyType, GTEnergySides.receiverSide(sideOutOf), size, amount, receiver);
        // Delivery is final before revalidation, even if withdrawing a stale port fails.
        if (receipt != null) {
            accepted = Math.max(0, Math.min(amount, accepted));
            if (accepted > 0) receipt.accept(accepted);
        }
        if (emitter instanceof MachineBlockEntity host) host.revalidateAfterCallback();
        return accepted;
    }

    public static long insertEnergyInto(
            EnergyType energyType, @Nullable Direction sideInto, long size, long amount, BlockEntity receiver) {
        if (receiver == null || receiver.isRemoved() || amount <= 0 || size == 0) return 0;
        if (receiver instanceof EnergyBlock energyBlock) {
            return energyBlock.doEnergyInjection(energyType, sideInto, size, amount, true);
        }
        return EnergyCompat.insertEnergyInto(energyType, sideInto, size, amount, receiver);
    }

    public static long extractEnergyFrom(
            EnergyType energyType, @Nullable Direction sideOutOf, long size, long amount, BlockEntity receiver) {
        if (receiver == null || receiver.isRemoved()) return 0;
        if (receiver instanceof EnergyBlock energyBlock) {
            return energyBlock.doEnergyExtraction(energyType, sideOutOf, size, amount, true);
        }
        return EnergyCompat.extractEnergyFrom(energyType, sideOutOf, size, amount, receiver);
    }

    /** Units transferred per tick at rated output (HU/Steam amount or EU packet count). */
    public static long unitsFromEuRate(long euPerTick, EnergyType energyType) {
        if (energyType == GregTechTags.Energy.STEAM) {
            return euPerTick * GregTechConstants.STEAM_PER_EU;
        }
        return euPerTick;
    }
}

package gregtech.engine.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.blockentity.EnergyRelayBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.BoundMachinePort;
import gregtech.util.GTEnergySides;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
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

    /** Reserve demand only after the offer. A confirmed extraction belongs to the original receiver. */
    public static void pullFromSide(
            PartContext receiver,
            EnergyType type,
            Direction side,
            long size,
            LongSupplier demand,
            LongConsumer receipt) {
        var owner = receiver.owner();
        var level = owner.getLevel();
        if (level == null || !receiver.canMutate()) return;
        var pos = owner.getBlockPos();
        var target = pos.relative(side);
        if (!level.hasChunkAt(target)) return;
        var entity = level.getBlockEntity(target);
        if (!(entity instanceof EnergyBlock source) || entity.isRemoved()) return;
        if (entity instanceof BoundMachinePort part && part.isBoundTo(pos)) return;
        long extracted = pull(source, type, side.getOpposite(), size, () -> {
            if (!receiver.revalidate()
                    || entity.isRemoved()
                    || !level.hasChunkAt(target)
                    || level.getBlockEntity(target) != entity
                    || entity instanceof BoundMachinePort part && part.isBoundTo(pos)) return 0;
            return demand.getAsLong();
        });
        if (extracted > 0) receipt.accept(extracted);
        receiver.revalidate();
    }

    /** A relay must keep the same route open from the offer through extraction. */
    public static long pull(EnergyBlock source, EnergyType type, Direction output, long size, LongSupplier demand) {
        if (source instanceof EnergyRelayBlockEntity relay) return relay.pullEnergy(type, output, size, demand);
        if (!source.isEnergyEmittingTo(type, output, false)) return 0;
        long offered = source.getEnergyOffered(type, output, size);
        if (offered <= 0) return 0;
        long requested = Math.min(offered, demand.getAsLong());
        if (requested <= 0) return 0;
        long extracted = source.doEnergyExtraction(type, output, size, requested, true);
        return Math.max(0, Math.min(extracted, requested));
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

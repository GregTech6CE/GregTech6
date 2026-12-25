package gregtech.content.transport.pipe.fluid;

import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.stack.StackCompat;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/** Shared endpoint IO over the snapshot's ordered members and their native tanks. */
final class SharedFluidPool {
    private static final Direction[] DIRECTIONS = Direction.values();

    private SharedFluidPool() {}

    static @Nullable FluidPipeNetwork networkFrom(FluidPipeBlockEntity source) {
        FluidPipeNetwork network = FluidPipeNetworks.networkOf(source);
        return network == null || hasPressureValve(source) ? null : network;
    }

    static int fill(FluidPipeNetwork network, FluidAmount resource, GTFluidHandler.FluidAction action) {
        network.beginPass();
        FluidAmount remaining = resource;
        for (int index = nextMember(network, 0); index >= 0; index = nextMember(network, index + 1)) {
            FluidPipeBlockEntity pipe = network.pipe(index);
            int channel = pipe.fillableChannel(remaining);
            if (channel < 0) continue;
            int filled = pipe.channelTanks()[channel].fill(remaining, action);
            if (filled == 0) continue;
            if (filled >= remaining.amountInt()) return resource.amountInt();
            remaining = remaining.minus(filled);
        }
        return resource.amountInt() - remaining.amountInt();
    }

    /** An empty request means to choose the first drainable fluid and retain its full identity. */
    static FluidAmount drain(
            FluidPipeNetwork network, FluidAmount resource, int amount, GTFluidHandler.FluidAction action) {
        if (amount <= 0) return FluidAmount.EMPTY;
        network.beginPass();
        boolean hasRequestedFluid = !resource.isEmpty();
        FluidAmount result = FluidAmount.EMPTY;
        int remaining = amount;
        for (int index = nextMember(network, 0); index >= 0; index = nextMember(network, index + 1)) {
            for (FluidTankGT tank : network.pipe(index).channelTanks()) {
                if (tank.isEmpty()) continue;
                FluidAmount drained;
                if (hasRequestedFluid) {
                    if (!StackCompat.sameFluid(tank.getFluidLong(), resource)) continue;
                    drained = tank.drain(resource.withAmount(remaining), action);
                } else {
                    if (!result.isEmpty() && !tank.contains(result)) continue;
                    drained = tank.drain(remaining, action);
                }
                if (drained.isEmpty()) continue;
                result = result.isEmpty() ? drained : result.plus(drained.amount());
                remaining -= drained.amountInt();
                if (remaining <= 0) return result;
            }
        }
        return result;
    }

    /** The filter sees the first stored stack in the same member and channel order as the pool. */
    static FluidAmount firstDrainCandidate(FluidPipeBlockEntity source, @Nullable FluidPipeNetwork network) {
        if (network != null) {
            network.beginPass();
            for (int index = nextMember(network, 0); index >= 0; index = nextMember(network, index + 1)) {
                FluidAmount candidate = firstStoredFluid(network.pipe(index));
                if (!candidate.isEmpty()) return candidate;
            }
        }
        return firstStoredFluid(source);
    }

    private static FluidAmount firstStoredFluid(FluidPipeBlockEntity pipe) {
        for (FluidTankGT tank : pipe.channelTanks()) {
            if (!tank.isEmpty()) return tank.getFluid();
        }
        return FluidAmount.EMPTY;
    }

    private static int nextMember(FluidPipeNetwork network, int from) {
        for (int index = from; index < network.size() && network.live(index); index++) {
            if (!hasPressureValve(network.pipe(index))) return index;
        }
        return -1;
    }

    /** A pressure valve operates on its host's own tank. */
    private static boolean hasPressureValve(FluidPipeBlockEntity pipe) {
        if (!pipe.hasCovers()) return false;
        for (Direction side : DIRECTIONS) {
            if (CoverUtilityBehaviors.PRESSURE_VALVE.equals(CoverItems.behavior(pipe.getCover(side)))) return true;
        }
        return false;
    }
}

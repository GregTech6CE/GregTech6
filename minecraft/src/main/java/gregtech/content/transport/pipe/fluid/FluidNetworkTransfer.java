package gregtech.content.transport.pipe.fluid;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidNetworkFlow;
import gregtech.engine.fluid.FluidPipeChannels;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.PipeSpec;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * The component caches physical links and valve locations, not endpoint capabilities, face
 * permissions, tank availability or channel reservations. External fills/drains and covers
 * still see the original local tanks.
 */
final class FluidNetworkTransfer implements FluidNetworkFlow.Delivery {
    private static final Direction[] SIDES = Direction.values();
    private static final int CAULDRON_STEP = FluidPipeChannels.cauldronCost(2, 1000);
    private final Level level;
    private final FluidPipeNetwork network;
    private final int[] links;
    private final int[] faces;
    private final int[] ports;
    private final int[] valves;
    private final int[] occupied;
    private final int[] channel;
    private final FluidNetworkFlow flow;
    private int firstVariant;
    private int[] turns = new int[1];
    private FluidAmount fluid;
    private boolean water;
    private boolean overflow;

    FluidNetworkTransfer(Level level, FluidPipeNetwork network) {
        this.level = level;
        this.network = network;
        int size = network.size();
        links = new int[size * SIDES.length];
        Arrays.fill(links, -1);
        faces = new int[size];
        occupied = new int[size];
        channel = new int[size];
        // Ordinary outlets and valve faces are disjoint. A valve is a local storage request,
        // not an invitation to fill an external handler on the other side of its cover.
        int[] external = new int[links.length];
        int count = 0;
        int valveStart = external.length;
        for (int node = 0; node < size; node++) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            boolean hasValve = false;
            for (Direction side : SIDES) {
                int port = node * SIDES.length + side.ordinal();
                if (pipe.hasCovers()
                        && pipe.supportsPressureValve()
                        && CoverUtilityBehaviors.PRESSURE_VALVE.equals(CoverItems.behavior(pipe.getCover(side)))) {
                    // Multiple valves on the same tank still share a single headroom reservation.
                    if (!hasValve) external[--valveStart] = port;
                    hasValve = true;
                    continue;
                }
                if (!pipe.connected(side)) continue;
                faces[node] |= 1 << side.ordinal();
                FluidPipeBlockEntity next = FluidPipeTopology.connectedNeighbor(level, pipe, side);
                if (next == null) external[count++] = port;
                else links[port] = network.topology().indexOf(next);
            }
        }
        ports = Arrays.copyOf(external, count);
        valves = Arrays.copyOfRange(external, valveStart, external.length);
        flow = new FluidNetworkFlow(links);
    }

    void route(long generation, List<FluidPipeBlockEntity> ready) {
        if (ports.length == 0 && valves.length == 0) return;
        network.beginPass();
        for (int node = 0; node < network.size(); node++) {
            if (!network.live(node)) return;
            // Loaded but outside the ticking region: no traffic, even through a previously warm route.
            occupied[node] = network.pipe(node).schedulerGeneration() == generation ? 0 : -1;
        }
        List<FluidAmount> variants = FluidPipeContents.variants(network.topology());
        if (variants.isEmpty()) return;
        // Index by physical scan order, not rotating priority. A global turn can always give
        // the odd mB to the same outlet when two fluids alternate on one shared channel.
        if (turns.length < variants.size()) turns = Arrays.copyOf(turns, variants.size());
        if (firstVariant >= variants.size()) firstVariant = 0;
        for (int i = 0; i < variants.size() && network.valid(); i++) {
            int variant = (firstVariant + i) % variants.size();
            fluid = variants.get(variant);
            routeFluid(variant, ready);
        }
        fluid = null;
        firstVariant = (firstVariant + 1) % variants.size();
    }

    private void routeFluid(int variant, List<FluidPipeBlockEntity> ready) {
        flow.reset(turns[variant]);
        water = FluidPipeBlockEntity.isWater(fluid);
        long kelvin = FluidPipeBlockEntity.fluidTemperature(fluid);
        PipeSpec lastSpec = null;
        boolean stop = false;
        boolean supplied = false;
        for (int node = 0; node < network.size(); node++) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            int index = occupied[node] == -1 ? -1 : pipe.fillableChannel(fluid, occupied[node]);
            channel[node] = index;
            if (index < 0) {
                flow.pipe(node, 0, 0, 0, false);
                continue;
            }
            FluidTankGT tank = pipe.channelTanks()[index];
            long supply = pipe.networkSupply() ? tank.getAmount() : 0;
            supplied |= supply > 0;
            if (pipe.spec() != lastSpec) {
                lastSpec = pipe.spec();
                stop = pipe.requiresSafetyStop(fluid, kelvin);
            }
            flow.pipe(node, lastSpec.bandwidthPerTank(), supply, openOutputs(node, pipe, index), stop);
            if (stop) flow.storageLimit(node, storageRoom(tank));
        }
        if (!supplied) return;
        for (int port : ports) {
            int node = port / SIDES.length;
            if (!flow.open(port)) continue;
            int probe = FluidTankGT.bindInt(network.pipe(node).spec().bandwidthPerTank());
            offer(port, probe, SIMULATE);
        }
        overflow = false;
        flow.dispatch(this);
        if (valves.length > 0 && network.valid()) routeOverflow();
        boolean transferred = false;
        for (int node = 0; node < network.size(); node++) {
            long actual = flow.used(node);
            if (actual == 0) continue;
            transferred = true;
            occupied[node] |= 1 << channel[node];
            FluidPipeBlockEntity pipe = network.pipe(node);
            long debit = flow.drawn(node);
            if (debit > 0) pipe.channelTanks()[channel[node]].remove(debit);
            pipe.recordFlow(actual, kelvin, ready);
        }
        if (transferred) turns[variant]++;
    }

    private long storageRoom(FluidTankGT tank) {
        return Math.max(0, tank.capacity(fluid) - tank.getAmount());
    }

    /** Reuse only unspent supply and bandwidth; the normal cover tick handles actual release. */
    private void routeOverflow() {
        flow.beginOverflow();
        for (int port : valves) {
            int node = port / SIDES.length;
            if (channel[node] < 0) continue;
            FluidPipeBlockEntity host = network.pipe(node);
            FluidTankGT tank = host.channelTanks()[channel[node]];
            int room = host.panels().stopped() ? 0 : FluidTankGT.bindInt(storageRoom(tank));
            flow.requestOverflow(port, room);
        }
        overflow = true;
        flow.dispatch(this);
    }

    private int openOutputs(int node, FluidPipeBlockEntity pipe, int index) {
        int allowed = faces[node] & ~pipe.receivedMask(index);
        for (int mask = allowed; mask != 0; mask &= mask - 1) {
            int side = Integer.numberOfTrailingZeros(mask);
            int next = links[node * SIDES.length + side];
            Direction face = SIDES[side];
            if (!pipe.permitsFlow(face, false, fluid)
                    || next >= 0 && !network.pipe(next).permitsFlow(face.getOpposite(), true, fluid)) {
                allowed &= ~(1 << side);
            }
        }
        return allowed;
    }

    private int offer(int port, int amount, FluidAction action) {
        FluidPipeBlockEntity pipe = network.pipe(port / SIDES.length);
        Direction side = SIDES[port % SIDES.length];
        BlockPos pos = pipe.getBlockPos().relative(side);
        if (!level.hasChunkAt(pos)) return 0;
        // A one-sided pipe connection must not be treated as an ordinary external capability.
        var target = level.getBlockEntity(pos);
        if (target instanceof FluidPipeBlockEntity) return 0;
        var state = level.getBlockState(pos);
        // NeoForge's generic cauldron capability only accepts whole buckets. Preserve GT's
        // individual water levels before asking the loader about any other type of receiver.
        if (water) {
            int paid = FluidPipeBlockEntity.fillCauldron(level, pos, state, amount, action);
            if (paid >= 0) {
                if (action.simulate()) flow.request(port, paid, CAULDRON_STEP);
                return paid;
            }
        }
        var handler = BlockCapabilities.fluidHandler(level, pos, state, target, side.getOpposite());
        if (handler == null) return 0;
        int accepted = handler.fill(fluid.withAmount(amount), action);
        if (action.simulate() && accepted > 0) flow.request(port, accepted, handler.minimumFillAmount(accepted));
        return accepted;
    }

    @Override
    public long deliver(int port, long offered) {
        if (!network.valid()) return 0;
        if (overflow) {
            int node = port / SIDES.length;
            return network.pipe(node).channelTanks()[channel[node]].fill(fluid.withAmount(offered), EXECUTE);
        }
        return offer(port, (int) offered, EXECUTE);
    }

    @Override
    public long store(int node, int incomingMask, long offered) {
        return network.valid()
                ? network.pipe(node).storeForSafety(channel[node], incomingMask, fluid.withAmount(offered))
                : 0;
    }
}

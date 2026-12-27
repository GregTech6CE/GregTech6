package gregtech.content.transport.pipe.fluid;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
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
import net.minecraft.world.level.block.Blocks;

/**
 * Physical links last for the lifetime of the component. Endpoint capabilities, cover decisions,
 * tank availability and channel reservations never outlive a pass. No remote inventory is exposed:
 * external fills/drains and covers still see the original local tanks.
 */
final class FluidNetworkTransfer implements FluidNetworkFlow.Delivery {
    private static final Direction[] SIDES = Direction.values();
    private static final int CAULDRON_STEP = FluidPipeChannels.cauldronCost(2, 1000);
    private final Level level;
    private final FluidPipeNetwork network;
    private final int[] links;
    private final int[] faces;
    private final int[] ports;
    private final int[] occupied;
    private final int[] channel;
    private final FluidNetworkFlow flow;
    private int firstVariant;
    private FluidAmount fluid;
    private boolean water;

    FluidNetworkTransfer(Level level, FluidPipeNetwork network) {
        this.level = level;
        this.network = network;
        int size = network.size();
        links = new int[size * SIDES.length];
        Arrays.fill(links, -1);
        faces = new int[size];
        occupied = new int[size];
        channel = new int[size];
        int[] external = new int[links.length];
        int count = 0;
        for (int node = 0; node < size; node++) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            for (Direction side : SIDES) {
                if (!pipe.connected(side)) continue;
                int port = node * SIDES.length + side.ordinal();
                faces[node] |= 1 << side.ordinal();
                FluidPipeBlockEntity next = FluidPipeTopology.connectedNeighbor(level, pipe, side);
                if (next == null) external[count++] = port;
                else links[port] = network.topology().indexOf(next);
            }
        }
        ports = Arrays.copyOf(external, count);
        flow = new FluidNetworkFlow(links);
    }

    void route(long generation, List<FluidPipeBlockEntity> ready) {
        if (ports.length == 0) return;
        network.beginPass();
        for (int node = 0; node < network.size(); node++) {
            if (!network.live(node)) return;
            // Loaded but outside the ticking region: no traffic, even through a previously warm route.
            occupied[node] = network.pipe(node).schedulerGeneration() == generation ? 0 : -1;
        }
        List<FluidAmount> variants = FluidPipeContents.variants(network.topology());
        if (variants.isEmpty()) return;
        if (firstVariant >= variants.size()) firstVariant = 0;
        for (int i = 0; i < variants.size() && network.valid(); i++) {
            fluid = variants.get((firstVariant + i) % variants.size());
            routeFluid(ready);
        }
        fluid = null;
        firstVariant = (firstVariant + 1) % variants.size();
    }

    private void routeFluid(List<FluidPipeBlockEntity> ready) {
        flow.reset();
        water = FluidPipeBlockEntity.isWater(fluid);
        long kelvin = FluidPipeBlockEntity.fluidTemperature(fluid);
        PipeSpec lastSpec = null;
        boolean stop = false;
        for (int node = 0; node < network.size(); node++) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            int index = occupied[node] == -1 ? -1 : pipe.fillableChannel(fluid, occupied[node]);
            channel[node] = index;
            if (index < 0) {
                flow.pipe(node, 0, 0, 0, false);
                continue;
            }
            long supply = pipe.networkSupply() ? pipe.channelTanks()[index].getAmount() : 0;
            if (pipe.spec() != lastSpec) {
                lastSpec = pipe.spec();
                stop = kelvin > lastSpec.maxTemperature()
                        || FluidHazards.hasUnprotectedHazard(fluid.fluid(), lastSpec.protections());
            }
            flow.pipe(node, lastSpec.bandwidthPerTank(), supply, openOutputs(node, pipe, index), stop);
        }
        for (int port : ports) {
            int node = port / SIDES.length;
            if (!flow.open(port)) continue;
            int probe = FluidTankGT.bindInt(network.pipe(node).spec().bandwidthPerTank());
            offer(port, probe, SIMULATE);
        }
        flow.dispatch(this);
        for (int node = 0; node < network.size(); node++) {
            long actual = flow.used(node);
            if (actual == 0) continue;
            occupied[node] |= 1 << channel[node];
            FluidPipeBlockEntity pipe = network.pipe(node);
            long debit = flow.drawn(node);
            if (debit > 0) pipe.channelTanks()[channel[node]].remove(debit);
            pipe.recordFlow(actual, kelvin, ready);
        }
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
        boolean cauldron = water && (state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON));
        int accepted;
        if (cauldron) {
            accepted = FluidPipeBlockEntity.fillCauldron(level, pos, amount, action);
        } else {
            var handler = BlockCapabilities.fluidHandler(level, pos, state, target, side.getOpposite());
            if (handler == null) return 0;
            accepted = handler.fill(fluid.withAmount(amount), action);
        }
        if (action.simulate()) flow.request(port, accepted, cauldron ? CAULDRON_STEP : 1);
        return accepted;
    }

    @Override
    public long deliver(int port, long offered) {
        if (!network.valid()) return 0;
        if (port < 0) {
            int node = ~port;
            FluidTankGT tank = network.pipe(node).channelTanks()[channel[node]];
            return tank.fill(fluid.withAmount(offered), EXECUTE);
        }
        return offer(port, (int) offered, EXECUTE);
    }
}

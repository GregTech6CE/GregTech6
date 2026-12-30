package gregtech.content.transport.pipe.fluid;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.machine.LogisticsTankBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources.Inlet;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources.Stock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidHazards.PipeFailure;
import gregtech.engine.fluid.FluidKey;
import gregtech.engine.fluid.FluidNetworkFlow;
import gregtech.engine.fluid.FluidPipeChannels;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.PipeSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Physical faces are cached. A request, a source offer and a solver path never outlive their pass. */
final class FluidNetworkTransfer implements FluidNetworkFlow.Delivery {
    private static final Direction[] SIDES = Direction.values();
    private static final int STEP = FluidPipeChannels.cauldronCost(2, 1000);
    private final Level level;
    private final FluidPipeNetwork network;
    private final int[] links, faces, ports, valves;
    private final BlockPos[] targets;
    private final int[] channel, priorChannels, inputs, outputs;
    private final PipeSpec[] specs;
    private final int[] specIndex, leakage;
    private final PipeFailure[] failures;
    private final BitSet alwaysRefresh = new BitSet(), changed = new BitSet();
    private boolean trackChanges;
    private final Inlet[] inlets;
    private final FluidNetworkFlow flow;
    private final List<FluidKey> variants = new ArrayList<>();
    private int[] turns = new int[1];
    private int firstVariant, firstInlet;
    private FluidAmount fluid;
    private FluidAction action;
    private long tick, kelvin;
    private boolean water, overflow, unsafe, ruptured;

    FluidNetworkTransfer(Level level, FluidPipeNetwork network) {
        this.level = level;
        this.network = network;
        int size = network.size();
        links = new int[size * SIDES.length];
        Arrays.fill(links, -1);
        targets = new BlockPos[links.length];
        faces = new int[size];
        channel = new int[size];
        priorChannels = new int[size];
        specIndex = new int[size];
        var materials = new LinkedHashMap<PipeSpec, Integer>();
        inputs = new int[size];
        outputs = new int[size];
        inlets = new Inlet[size];
        int[] external = new int[links.length];
        int count = 0;
        int valveStart = external.length;
        for (int node = 0; node < size; node++) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            specIndex[node] = materials.computeIfAbsent(pipe.spec(), spec -> materials.size());
            for (Direction side : SIDES) {
                int port = node * SIDES.length + side.ordinal();
                if (pipe.hasCovers()
                        && pipe.supportsPressureValve()
                        && CoverUtilityBehaviors.PRESSURE_VALVE.equals(CoverItems.behavior(pipe.getCover(side)))) {
                    external[--valveStart] = port;
                } else {
                    if (!pipe.connected(side)) continue;
                    FluidPipeBlockEntity next = FluidPipeTopology.connectedNeighbor(level, pipe, side);
                    if (next == null) external[count++] = port;
                    else links[port] = network.topology().indexOf(next);
                }
                if (links[port] < 0) targets[port] = pipe.getBlockPos().relative(side);
                faces[node] |= 1 << side.ordinal();
            }
        }
        specs = materials.keySet().toArray(PipeSpec[]::new);
        failures = new PipeFailure[specs.length];
        leakage = new int[specs.length];
        ports = Arrays.copyOf(external, count);
        valves = Arrays.copyOfRange(external, valveStart, external.length);
        flow = new FluidNetworkFlow(links);
    }

    /** External callers cannot be debited later: finish the single offer before returning. */
    int push(int source, Direction face, FluidAmount offered, FluidAction operation) {
        if (offered.isEmpty() || ports.length + valves.length == 0) return 0;
        inputs[source] = face == null ? 0 : 1 << face.ordinal();
        try {
            action = operation;
            fluid = offered;
            int result = run(source, turns[0], false);
            if (result > 0 && operation.execute()) turns[0]++;
            return result;
        } finally {
            inputs[source] = 0;
            fluid = null;
        }
    }

    void route(List<Inlet> sources) {
        if (ports.length + valves.length == 0) return;
        action = EXECUTE;
        for (Inlet inlet : sources) {
            FluidKey key = inlet.stock().fluid.key();
            if (!variants.contains(key)) variants.add(key);
            inputs[index(inlet)] |= 1 << inlet.face().ordinal();
        }
        int count = variants.size();
        if (turns.length < count) turns = Arrays.copyOf(turns, count);
        try {
            // Each distinct key gets exactly one first pass. Only slots occupied before
            // this batch (e.g. by a synchronous fill) can already hold that key.
            if (count > 1) {
                long now = level.getGameTime();
                alwaysRefresh.clear();
                for (int port : ports) alwaysRefresh.set(port / SIDES.length);
                for (int port : valves) alwaysRefresh.set(port / SIDES.length);
                for (int i = 0; i < priorChannels.length; i++) {
                    priorChannels[i] = network.pipe(i).occupiedChannels(now);
                    if (priorChannels[i] > 0 || inputs[i] != 0) alwaysRefresh.set(i);
                }
            }
            for (int i = 0; i < count && network.valid(); i++) {
                int variant = (firstVariant + i) % count;
                routeVariant(sources, variant);
            }
            firstVariant = (firstVariant + 1) % count;
            firstInlet = (firstInlet + 1) % sources.size();
        } finally {
            trackChanges = false;
            variants.clear();
            Arrays.fill(inputs, 0);
            Arrays.fill(inlets, null);
            fluid = null;
        }
    }

    private int index(Inlet inlet) {
        return network.topology().indexOf(inlet.pipe());
    }

    private void routeVariant(List<Inlet> sources, int variant) {
        fluid = FluidAmount.of(variants.get(variant), 1);
        // Two covers on one pipe must not impersonate a single source for a whole casting.
        // Group independent pipes in one solve, then give remaining faces the spare bandwidth.
        List<Inlet> pending = sources;
        int start = firstInlet % sources.size();
        boolean delivered = false;
        while (pending != null && network.valid()) {
            List<Inlet> extra = null;
            for (int i = 0; i < pending.size(); i++) {
                Inlet inlet = pending.get((start + i) % pending.size());
                if (!fluid.sameFluid(inlet.stock().fluid)) continue;
                int node = index(inlet);
                if (inlets[node] == null) {
                    inlets[node] = inlet;
                    inlet.stock().group = node;
                } else {
                    if (extra == null) extra = new ArrayList<>();
                    extra.add(inlet);
                }
            }
            // A second inlet on the same pipe must find the slot used by the first pass.
            run(-1, turns[variant], pending == sources && variants.size() > 1);
            for (Inlet inlet : pending) {
                int node = index(inlet);
                delivered |= flow.drawn(node) != 0;
                inlets[node] = null;
            }
            pending = extra;
            start = 0;
        }
        if (delivered) turns[variant]++;
    }

    private int run(int direct, int turn, boolean firstPass) {
        flow.reset(turn);
        tick = level.getGameTime();
        kelvin = FluidPipeBlockEntity.fluidTemperature(fluid);
        water = FluidPipeBlockEntity.isWater(fluid);
        if (!network.beginPass()) return 0;
        int[] permitted = filterFaces();
        boolean incremental = trackChanges;
        trackChanges = firstPass && network.allTicking();
        unsafe = ruptured = false;
        for (int i = 0; i < specs.length; i++) {
            failures[i] = FluidHazards.pipeFailure(fluid.fluid(), kelvin, specs[i]);
            unsafe |= failures[i] != null;
            leakage[i] = FluidHazards.pipeLeakage(fluid.fluid(), specs[i].protections());
            if (leakage[i] != 0) trackChanges = false;
        }
        // Between distinct, lossless first passes, untouched interior pipes still offer
        // the same free slot and full rate. Recheck endpoints, pre-existing channels and
        // every pipe actually charged by the last pass, including newly saturated pipes.
        incremental &= trackChanges;
        if (incremental) changed.or(alwaysRefresh);
        boolean supplied = false;
        for (int node = incremental ? changed.nextSetBit(0) : 0;
                node >= 0 && node < network.size();
                node = incremental ? changed.nextSetBit(node + 1) : node + 1) {
            if (!network.ticking(node)) {
                if (!network.valid()) return 0;
                flow.pipe(node, 0, 0, 0);
                continue;
            }
            FluidPipeBlockEntity pipe = network.pipe(node);
            int slot = pipe.channel(fluid.key(), tick, firstPass ? priorChannels[node] : Integer.MAX_VALUE);
            channel[node] = slot;
            long rate = pipe.remaining(slot, tick);
            if (rate == 0) {
                flow.pipe(node, 0, 0, 0);
                continue;
            }
            int loss = leakage[specIndex[node]];
            int unpaid = (int) Math.max(0L, loss - (pipe.spec().bandwidthPerTank() - rate));
            long available = node == direct ? fluid.amountInt() : available(node);
            supplied |= available > 0;
            flow.pipe(node, rate, available, permitted[node] & ~inputs[node], unpaid);
            if (node != direct && available > 0 && inlets[node].stock().shared) {
                Stock stock = inlets[node].stock();
                flow.share(node, stock.group, stock.available());
            }
        }
        changed.clear();
        if (!supplied) return 0;
        overflow = false;
        dispatch(ports);
        if (valves.length != 0 && !ruptured && network.valid()) {
            overflow = true;
            flow.beginOverflow();
            dispatch(valves);
        }
        return direct < 0 ? 0 : (int) flow.drawn(direct);
    }

    private long available(int node) {
        Inlet inlet = inlets[node];
        if (inlet == null || !inlet.attached()) return 0;
        return Math.min(inlet.portLimit(), inlet.stock().available());
    }

    private void dispatch(int[] endpoints) {
        FluidAmount probe = fluid;
        for (int port : endpoints) {
            if (!flow.open(port)) continue;
            int node = port / SIDES.length;
            FluidPipeBlockEntity pipe = network.pipe(node);
            int amount = FluidTankGT.bindInt(pipe.remaining(channel[node], tick));
            if (probe.amount() != amount) probe = fluid.withAmount(amount);
            offer(port, probe, SIMULATE, true);
        }
        flow.dispatch(this);
    }

    /** Only covered nodes can restrict a physical edge. An incoming filter closes the
     * corresponding output on the other end, even when that pipe has no covers of its own. */
    private int[] filterFaces() {
        int first = network.nextCovered(0);
        if (first < 0) return faces;
        System.arraycopy(faces, 0, outputs, 0, faces.length);
        for (int node = first; node >= 0; node = network.nextCovered(node + 1)) {
            FluidPipeBlockEntity pipe = network.pipe(node);
            if (!pipe.hasCovers() || !network.ticking(node)) continue;
            for (int mask = faces[node]; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                Direction face = SIDES[side];
                // Keep affected nodes in the refresh set until the batch ends, even
                // when the next fluid reopens the face or the cover is detached.
                if (!pipe.permitsFlow(face, false, fluid)) {
                    outputs[node] &= ~(1 << side);
                    alwaysRefresh.set(node);
                }
                int next = links[node * SIDES.length + side];
                if (next >= 0 && !pipe.permitsFlow(face, true, fluid)) {
                    outputs[next] &= ~(1 << face.getOpposite().ordinal());
                    alwaysRefresh.set(next);
                }
            }
        }
        return outputs;
    }

    private int offer(int port, FluidAmount offered, FluidAction operation, boolean register) {
        FluidPipeBlockEntity pipe = network.pipe(port / SIDES.length);
        Direction side = SIDES[port % SIDES.length];
        var pos = targets[port];
        if (!level.hasChunkAt(pos) || overflow && !pipe.canRelieve()) return 0;
        var target = level.getBlockEntity(pos);
        if (target instanceof FluidPipeBlockEntity) return 0;
        var state = level.getBlockState(pos);
        int amount = offered.amountInt();
        if (water) {
            int paid = FluidPipeBlockEntity.fillCauldron(level, pos, state, amount, operation);
            if (paid >= 0) {
                if (register) flow.request(port, paid, STEP);
                return paid;
            }
        }
        var handler = BlockCapabilities.fluidHandler(level, pos, state, target, side.getOpposite());
        if (handler != null) {
            // Only a known single-tank face can rule out a probe by identity. Query the
            // live key (including retained filters); never infer acceptance or cache capacity.
            if (register
                    && target instanceof TankBlockEntity tank
                    && (tank.getClass() == TankBlockEntity.class || tank instanceof LogisticsTankBlockEntity)
                    && ComponentCoverAccess.wrapsFluidHandler(handler, tank)) {
                var storage = tank.getFluidTank();
                if (!storage.getFluidKey().isEmpty() && !storage.contains(offered)) return 0;
            }
            int accepted = handler.fill(offered, operation);
            if (register && accepted > 0) flow.request(port, accepted, handler.minimumFillAmount(accepted));
            return accepted;
        }
        if (!overflow
                || !FluidHazards.isGas(fluid.fluid())
                || !state.getCollisionShape(level, pos).isEmpty()) return 0;
        if (register) flow.request(port, amount);
        if (operation.execute()) CoverUtilityBehaviors.vent(level, pipe.getBlockPos(), fluid);
        return amount;
    }

    /** Only a payable path can rupture. A previous leak may consume the entire slice before
     * it reaches the first incompatible pipe. Simulations stop here too, without changing the world. */
    private boolean rupture(int[] path, int length, int debit) {
        for (int i = 0; i < length; i++) {
            int node = path[i];
            PipeFailure failure = failures[specIndex[node]];
            if (failure == null) continue;
            if (flow.net(debit, path, i) == 0) return false;
            ruptured = true;
            if (action.execute()) network.pipe(node).rupture(failure);
            return true;
        }
        return false;
    }

    @Override
    public long deliver(int source, int port, long offered, int[] path, int length) {
        if (ruptured || !network.valid()) return 0;
        Inlet inlet = inlets[source];
        Stock stock = inlet == null ? null : inlet.stock();
        if (inlet != null && !inlet.attached()) return 0;
        // Probe the actual slice, not the earlier full-rate request. Several faces may share
        // one tank. Losses are paid once per active channel and are part of the source debit.
        int net = flow.net((int) offered, path, length);
        int leak = (int) offered - net;
        int accepted = net == 0 ? 0 : offer(port, fluid.withAmount(net), SIMULATE, false);
        if (net > 0 && accepted == 0) return 0;
        int debit = accepted + leak;
        if (stock != null) {
            // A pump may face an output-only tank that rounds withdrawals to whole units.
            // Check the exact debit before committing; the tank might not take a refund.
            int slice = (int) stock.available(debit);
            if (slice < debit
                    && (slice <= leak || offer(port, fluid.withAmount(slice - leak), SIMULATE, false) != slice - leak))
                return 0;
            debit = slice;
        }
        if (unsafe && rupture(path, length, debit)) return 0;
        if (!action.execute()) return debit;
        if (stock != null) {
            int drawn = stock.withdraw(debit);
            leak = Math.min(leak, drawn);
            accepted = drawn - leak;
        }
        int paid = accepted == 0 ? 0 : offer(port, fluid.withAmount(accepted), EXECUTE, false);
        debit = paid + leak;
        if (stock != null) stock.settle(debit, accepted - paid);
        return debit;
    }

    @Override
    public void recordFlow(int node, long amount, boolean hazardous) {
        if (trackChanges) changed.set(node);
        if (action.execute()) network.pipe(node).recordFlow(fluid, amount, channel[node], tick, kelvin, hazardous);
    }
}

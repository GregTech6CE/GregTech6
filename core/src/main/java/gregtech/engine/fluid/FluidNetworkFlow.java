package gregtech.engine.fluid;

import java.util.Arrays;

/**
 * A reusable single-fluid transport plan. Flow through a pipe's input -> output arc pays for
 * its bandwidth exactly once, regardless of how many sources, exits or parallel paths it has.
 * No tank or external handler is touched while finding paths or negotiating shares.
 */
public final class FluidNetworkFlow {
    private static final int SIDES = 6;

    @FunctionalInterface
    public interface Delivery {
        long deliver(int port, long offered);

        /** Incoming fluid may not leave this segment before its next safety check. */
        default long store(int node, int incomingMask, long offered) {
            throw new UnsupportedOperationException("Missing safety storage");
        }
    }

    private final int[] links, neighbors, outputs;
    private final long[] bandwidth, supply, used, drawn;
    private final boolean[] stop;
    private final long[] room;
    private final int[] ports, request, minimum;
    private int requests, rotation = -1;
    private boolean hazards, increments;
    private final FluidFlowGraph graph;
    private final FluidFlowTerminals stocks, sinks;
    private final int[] pipeArc, linkArc, incoming;
    private final long[] passing;

    /** Each node has six ordered ports, -1 for external faces. */
    public FluidNetworkFlow(int[] links) {
        this.links = links;
        int count = links.length / SIDES;
        neighbors = new int[count];
        int edges = 0;
        for (int p = 0; p < links.length; p++) {
            if (links[p] < 0) continue;
            neighbors[p / SIDES] |= 1 << (p % SIDES);
            edges++;
        }
        outputs = new int[count];
        bandwidth = new long[count];
        supply = new long[count];
        used = new long[count];
        drawn = new long[count];
        stop = new boolean[count];
        room = new long[count];
        ports = new int[links.length - edges];
        request = new int[links.length];
        minimum = new int[links.length];
        int exits = Math.max(count, ports.length);
        graph = new FluidFlowGraph(2 * count, edges + 2 * count + exits);
        stocks = new FluidFlowTerminals(count, true);
        sinks = new FluidFlowTerminals(exits, false);
        pipeArc = new int[count];
        linkArc = new int[links.length];
        passing = new long[count];
        incoming = new int[count];
    }

    public void reset() {
        reset(rotation + 1);
    }

    /** When sharing the workspace, each fluid supplies its own turn for indivisible units. */
    public void reset(int turn) {
        rotation = turn;
        Arrays.fill(used, 0);
        Arrays.fill(drawn, 0);
        hazards = false;
        requests = 0;
        increments = false;
    }

    public void pipe(int node, long rate, long available, int outputMask, boolean mustStore) {
        bandwidth[node] = rate;
        supply[node] = Math.min(rate, available);
        outputs[node] = outputMask;
        stop[node] = mustStore;
        room[node] = rate;
        hazards |= mustStore;
    }

    public void storageLimit(int node, long capacity) {
        room[node] = Math.min(room[node], capacity);
    }

    public boolean open(int port) {
        return (outputs[port / SIDES] & (1 << (port % SIDES))) != 0;
    }

    public void request(int port, int amount) {
        request(port, amount, 1);
    }

    public void request(int port, int amount, int minimumOffer) {
        if (amount >= minimumOffer && open(port)) register(port, amount, minimumOffer);
    }

    private void register(int port, int amount, int step) {
        ports[requests++] = port;
        request[port] = amount;
        minimum[port] = step;
        increments |= step > 1;
    }

    /** Keep unused bandwidth and unspent supplies; valves only receive surplus. */
    public void beginOverflow() {
        requests = 0;
        increments = false;
    }

    public void requestOverflow(int port, int capacity) {
        supply[port / SIDES] = 0;
        if (capacity > 0) register(port, capacity, 1);
    }

    public long used(int node) {
        return used[node];
    }

    public long drawn(int node) {
        return drawn[node];
    }

    public void dispatch(Delivery delivery) {
        if (requests == 0) return;
        // A continuously emptied discrete receiver must not reserve the entire line
        // forever. Rotate first refusal with ordinary consumers, then reuse the surplus.
        if (increments && minimum[ports[Math.floorMod(rotation, requests)]] == 1) {
            deliverDirect(delivery, true);
        }
        deliverDirect(delivery, false);
        if (hazards && plan(true, false)) {
            stageStops();
            commit(delivery, true);
        }
    }

    private void deliverDirect(Delivery delivery, boolean continuousOnly) {
        // First exhaust routes which can deliver immediately. Only a rejected or partial
        // offer requires replanning: the simulation otherwise already found a maximum flow.
        while (plan(false, continuousOnly)) {
            if (!commit(delivery, false)) break;
        }
    }

    private static int input(int node) {
        return node * 2;
    }

    private static int output(int node) {
        return node * 2 + 1;
    }

    private boolean plan(boolean stage, boolean continuousOnly) {
        sinks.size = 0;
        long demand = 0;
        int index = increments ? Math.floorMod(rotation, requests) : 0;
        for (int k = 0; k < requests; k++) {
            int port = ports[index];
            if (++index == requests) index = 0;
            if (request[port] < minimum[port] || continuousOnly && minimum[port] > 1) continue;
            sinks.add(port, output(port / SIDES), request[port]);
            demand += request[port];
        }
        if (sinks.size == 0) return false;
        stocks.size = 0;
        for (int i = 0; i < supply.length; i++) {
            // A long tank can dwarf the combined int-sized offers. Never inject unused
            // inventory into the graph just to return it at the end of the solve.
            long available = Math.min(demand, Math.min(supply[i], bandwidth[i]));
            if (available > 0) stocks.add(i, input(i), available);
        }
        if (stocks.size == 0) return false;

        graph.clear();
        for (int i = 0; i < supply.length; i++) {
            // A resident supply has already passed its safety check. Incoming fluid cannot
            // share that privilege, nor can the same pipe be both a source and a safety stop.
            long cap = stage && stop[i] && supply[i] == 0 ? Math.min(room[i], bandwidth[i]) : bandwidth[i];
            pipeArc[i] = graph.add(input(i), output(i), Math.min(cap, demand));
        }
        if (stage) Arrays.fill(linkArc, -1);
        for (int i = 0; i < supply.length; i++) {
            if (bandwidth[i] == 0) continue;
            for (int mask = outputs[i] & neighbors[i]; mask != 0; mask &= mask - 1) {
                int port = i * SIDES + Integer.numberOfTrailingZeros(mask);
                int next = links[port];
                if (bandwidth[next] == 0 || stop[next] && (!stage || supply[next] > 0)) continue;
                long limit = Math.min(bandwidth[i], bandwidth[next]);
                linkArc[port] = graph.add(output(i), input(next), Math.min(limit, demand));
            }
        }
        int mark = graph.mark();
        stocks.connect(graph);
        if (increments && !continuousOnly) {
            for (int i = 0; i < sinks.size; i++) {
                int step = minimum[sinks.id[i]];
                if (step > 1) sinks.reserve(graph, i, step);
            }
        }
        sinks.connect(graph);
        graph.augment();
        stocks.read(graph);
        sinks.read(graph);
        graph.truncate(mark);
        boolean any = false;
        for (int i = 0; i < sinks.size; i++) any |= sinks.amount[i] > 0;
        if (!any) return false;

        sinks.balance(graph, rotation);
        stocks.balance(graph, rotation);
        int[] order = graph.removeCycles();
        if (stage) trace(order);
        else for (int i = 0; i < supply.length; i++) passing[i] = graph.flow(pipeArc[i]);
        return true;
    }

    /** Truncate each planned path at its first unsafe segment. Everything downstream was
     * used to bound the demand, but will not be charged or reported as transit. */
    private void trace(int[] order) {
        Arrays.fill(passing, 0);
        Arrays.fill(incoming, 0);
        for (int i = 0; i < stocks.size; i++) passing[stocks.id[i]] = stocks.amount[i];
        for (int k = 0; k < supply.length * 2; k++) {
            int vertex = order[k];
            if ((vertex & 1) == 0) continue;
            int node = vertex / 2;
            if (stop[node] && supply[node] == 0) {
                // No path in the final settlement may cross a safety stop.
                graph.cutAfter(vertex);
                continue;
            }
            long remaining = passing[node];
            for (int mask = outputs[node] & neighbors[node]; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                int port = node * SIDES + side;
                int arc = linkArc[port];
                if (arc < 0) continue;
                long sent = Math.min(remaining, graph.flow(arc));
                if (sent > 0) {
                    int next = links[port];
                    passing[next] += sent;
                    incoming[next] |= 1 << (side ^ 1);
                    remaining -= sent;
                }
            }
        }
    }

    private void stageStops() {
        sinks.size = 0;
        for (int i = 0; i < supply.length; i++) {
            if (!stop[i] || incoming[i] == 0) continue;
            sinks.add(i, output(i), passing[i]);
            sinks.amount[sinks.size - 1] = passing[i];
        }
    }

    private boolean commit(Delivery delivery, boolean stage) {
        boolean partial = false;
        for (int i = 0; i < sinks.size; i++) {
            int key = sinks.id[i];
            long offered = sinks.amount[i];
            sinks.limit[i] = 0;
            if (offered == 0) continue;
            long accepted = stage ? delivery.store(key, incoming[key], offered) : delivery.deliver(key, offered);
            if (stage) room[key] -= accepted;
            else request[key] = accepted == offered ? request[key] - (int) accepted : 0;
            sinks.limit[i] = accepted;
            partial |= accepted != offered;
        }
        if (partial || stage) settle();
        for (int i = 0; i < supply.length; i++) {
            used[i] += passing[i];
            bandwidth[i] -= passing[i];
        }
        for (int i = 0; i < stocks.size; i++) {
            int node = stocks.id[i];
            drawn[node] += stocks.amount[i];
            supply[node] -= stocks.amount[i];
        }
        return partial;
    }

    /** A receiver changed between simulation and execution. Keep only the paid subset of
     * the original paths, without invoking any external handler a second time. */
    private void settle() {
        graph.restrictToFlow();
        int mark = graph.mark();
        for (int i = 0; i < stocks.size; i++) stocks.limit[i] = stocks.amount[i];
        stocks.connect(graph);
        for (int i = 0; i < sinks.size; i++) graph.add(sinks.vertex[i], graph.sink, sinks.limit[i]);
        graph.augment();
        stocks.read(graph);
        graph.truncate(mark);
        stocks.balance(graph, rotation);
        for (int i = 0; i < supply.length; i++) passing[i] = graph.flow(pipeArc[i]);
    }
}

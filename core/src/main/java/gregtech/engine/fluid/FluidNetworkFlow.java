package gregtech.engine.fluid;

import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;

/**
 * A reusable single-fluid transport plan. Flow through a pipe's input -> output arc pays for
 * its bandwidth exactly once, regardless of how many sources, exits or parallel paths it has.
 * No tank or external handler is touched while finding paths or negotiating shares.
 */
public final class FluidNetworkFlow {
    private static final int SIDES = 6;

    @FunctionalInterface
    public interface Delivery {
        /**
         * Execute one source-to-receiver transfer. Return the actual source debit in mB,
         * including any loss in transit. The borrowed path contains both physical endpoints
         * in traversal order and is reused immediately after this call.
         */
        long deliver(int source, int port, long offered, int[] path, int length);

        /** Flow entering this physical channel, before paying its remaining loss. */
        default void recordFlow(int node, long amount, boolean hazardous) {}
    }

    private final int[] links, neighbors, outputs, loss;
    private final long[] bandwidth, supply, used, drawn;
    private final int[] ports, request, minimum;
    private int requests, discrete, rotation = -1;
    private FluidFlowGraph graph;
    private FluidFlowTerminals stocks, sinks;
    private final boolean[] transit, groupedTransit;
    private final int[] segment, boundary, boundaryStart, linkArc;
    private final long[] capacity;
    private int segments, activeEdges;
    private final int[] path, pathArcs, towardOutlet, firstSink;
    private int[] nextSink;
    private long[] linkLeft, sinkLeft;
    private final FluidFlowPlans plans;
    private boolean firstDispatch;
    private boolean shared;
    private int[] groupOf, groupVertex, inletArc;
    private long[] groupSupply;

    /** Each node has six ordered ports, -1 for external faces. */
    public FluidNetworkFlow(int[] links) {
        this.links = links;
        int count = links.length / SIDES;
        plans = new FluidFlowPlans(count);
        neighbors = new int[count];
        int edges = 0;
        for (int p = 0; p < links.length; p++) {
            if (links[p] < 0) continue;
            neighbors[p / SIDES] |= 1 << (p % SIDES);
            edges++;
        }
        outputs = new int[count];
        loss = new int[count];
        bandwidth = new long[count];
        supply = new long[count];
        used = new long[count];
        drawn = new long[count];
        ports = new int[links.length - edges];
        request = new int[links.length];
        minimum = new int[links.length];
        transit = new boolean[count];
        groupedTransit = new boolean[count];
        segment = new int[count];
        boundaryStart = new int[count + 1];
        boundary = new int[edges];
        capacity = new long[count];
        linkArc = new int[edges];
        path = new int[count];
        pathArcs = new int[count];
        towardOutlet = new int[count];
        firstSink = new int[count];
    }

    public void reset() {
        reset(rotation + 1);
    }

    /** When sharing the workspace, each fluid supplies its own turn for indivisible units. */
    public void reset(int turn) {
        rotation = turn;
        Arrays.fill(used, 0);
        Arrays.fill(drawn, 0);
        requests = 0;
        discrete = 0;
        shared = false;
        firstDispatch = true;
    }

    /** Available mB must come from one supplier, not a sum of competing input faces. */
    public void pipe(int node, long rate, long available, int outputMask) {
        pipe(node, rate, available, outputMask, 0);
    }

    /** Unpaid loss is charged once across all slices sharing this channel, including overflow. */
    public void pipe(int node, long rate, long available, int outputMask, int unpaidLoss) {
        bandwidth[node] = rate;
        supply[node] = Math.min(rate, available);
        outputs[node] = outputMask;
        loss[node] = unpaidLoss;
        transit[node] = available == 0
                && Integer.bitCount(neighbors[node]) == 2
                && (outputMask & neighbors[node]) == neighbors[node];
    }

    /** Inlets of the same tank share one withdrawal limit in mB. The caller identifies
     * the tank by one of its inlet node indices; each face still has its own pipe limit. */
    public void share(int node, int group, long limit) {
        if (!shared) {
            if (groupOf == null) {
                groupOf = new int[supply.length];
                groupVertex = new int[supply.length];
                inletArc = new int[supply.length];
                groupSupply = new long[supply.length];
            }
            Arrays.fill(groupOf, -1);
            shared = true;
        }
        groupOf[node] = group;
        groupSupply[group] = limit;
    }

    private long available(int node) {
        long left = supply[node] - drawn[node];
        return shared && groupOf[node] >= 0 ? Math.min(left, groupSupply[groupOf[node]]) : left;
    }

    private long remaining(int node) {
        return bandwidth[node] - used[node];
    }

    public boolean open(int port) {
        return (outputs[port / SIDES] & (1 << (port % SIDES))) != 0;
    }

    public void request(int port, int amount) {
        request(port, amount, 1);
    }

    public void request(int port, int amount, int minimumOffer) {
        if (amount < minimumOffer || !open(port)) return;
        transit[port / SIDES] = false;
        ports[requests++] = port;
        request[port] = amount;
        minimum[port] = minimumOffer;
        if (minimumOffer > 1) discrete++;
    }

    /** Replace ordinary receivers without renewing the supply or any pipe's bandwidth. */
    public void beginOverflow() {
        firstDispatch = false;
        requests = discrete = 0;
    }

    public long used(int node) {
        return used[node];
    }

    public long drawn(int node) {
        return drawn[node];
    }

    public int net(int gross, int[] path, int length) {
        for (int i = 0; i < length && gross > 0; i++) gross -= loss[path[i]];
        return Math.max(0, gross);
    }

    public void dispatch(Delivery delivery) {
        if (requests == 0) return;
        if (discrete == 0) {
            continuous(delivery);
            return;
        }
        // Rotate first refusal across both kinds of receiver, then spend the surplus.
        int index = Math.floorMod(rotation, requests);
        boolean continuousFirst = minimum[ports[index]] == 1;
        if (continuousFirst) continuous(delivery);
        for (int i = 0; i < requests; i++) {
            int port = ports[index];
            if (++index == requests) index = 0;
            if (minimum[port] > 1) deliverWhole(delivery, port);
        }
        if (!continuousFirst && requests > discrete) continuous(delivery);
    }

    /** Search upstream for one source that can pay the whole net minimum plus all losses.
     * A pipe adds the same loss from every direction, so the first visit from a cheapest
     * downstream node gives its lowest possible charge. Lossless networks stay plain BFS. */
    private void deliverWhole(Delivery delivery, int port) {
        int outlet = port / SIDES;
        // These continuous-flow scratch arrays are idle while selecting a whole route.
        long[] required = capacity;
        int[] queue = pathArcs;
        required[outlet] = (long) minimum[port] + loss[outlet];
        if (remaining(outlet) < required[outlet]) return;
        Arrays.fill(towardOutlet, -1);
        towardOutlet[outlet] = outlet;
        queue[0] = outlet;
        int start = 0, end = 1;
        PriorityQueue<Integer> leaking = null;
        while (start < end || leaking != null && !leaking.isEmpty()) {
            int node = start < end ? queue[start++] : leaking.remove();
            long available = available(node);
            if (available >= required[node]) {
                // Additional cauldron levels pay no further loss along this path.
                long extra = Math.min(available - required[node], request[port] - minimum[port]);
                int length = 0;
                for (int at = node; ; at = towardOutlet[at]) {
                    path[length++] = at;
                    extra = Math.min(extra, remaining(at) - required[at]);
                    if (at == outlet) break;
                }
                if (transfer(delivery, port, required[node] + extra, length) > 0) return;
            }
            for (int mask = neighbors[node]; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                int next = links[node * SIDES + side];
                if (towardOutlet[next] >= 0 || !open(next * SIDES + (side ^ 1))) continue;
                required[next] = required[node] + loss[next];
                if (remaining(next) < required[next]) continue;
                towardOutlet[next] = node;
                if (loss[next] == 0) queue[end++] = next;
                else {
                    if (leaking == null) leaking = new PriorityQueue<>(Comparator.comparingLong(i -> required[i]));
                    leaking.add(next);
                }
            }
        }
    }

    private void continuous(Delivery delivery) {
        boolean ordinary = firstDispatch && !shared && discrete == 0;
        firstDispatch = false;
        if (ordinary) {
            var cached = plans.lookup(bandwidth, neighbors, outputs, transit, supply, ports, request, requests);
            if (cached != null) {
                activeEdges = cached.restore(stocks, sinks, linkArc, linkLeft);
                if (activeEdges < 0 || !commit(delivery)) return;
                ordinary = false; // Rebuild the graph only if an endpoint short-paid.
            }
        }
        prepareGraph();
        while (plan(ordinary)) {
            if (!commit(delivery)) return;
            // A partial receipt changes residual supply and demand. Replan the remainder only.
            ordinary = false;
        }
    }

    private void prepareGraph() {
        groupPipes();
        // Each segment needs a split vertex pair. Only multi-face suppliers need an
        // additional vertex and arc, even if the physical grouping did not change.
        int vertices = shared ? 3 : 2;
        if (graph == null || segments > stocks.id.length || graph.source < vertices * segments) {
            int count = stocks == null ? segments : stocks.id.length;
            if (segments > count) count = Math.min(segment.length, Math.max(segments, 2 * count));
            graph = new FluidFlowGraph(vertices * count, (SIDES + vertices) * count);
            linkLeft = new long[Math.min(boundary.length, SIDES * count)];
            if (stocks == null || count > stocks.id.length) stocks = new FluidFlowTerminals(count, true);
        }
        int exits = requests - discrete;
        if (sinks == null || sinks.id.length < exits) {
            sinks = new FluidFlowTerminals(sinks == null ? exits : Math.max(exits, 2 * sinks.id.length), false);
            nextSink = new int[sinks.id.length];
            sinkLeft = new long[sinks.id.length];
        }
    }

    /**
     * A bidirectional chain with no local supply or outlet carries the same
     * net flow through every member. Collapse it to one capacity arc. Eligibility is per
     * dispatch: a cover, a second fluid or a change in supply can split a chain.
     */
    private void groupPipes() {
        if (segments != 0 && Arrays.equals(transit, groupedTransit)) return;
        System.arraycopy(transit, 0, groupedTransit, 0, transit.length);
        Arrays.fill(segment, -1);
        segments = 0;
        int edges = 0;
        for (int node = 0; node < segment.length; node++) {
            if (segment[node] >= 0) continue;
            segment[node] = segments;
            // Keep physical exit faces: the far end of a bend can face any direction.
            for (int mask = neighbors[node]; mask != 0; mask &= mask - 1) {
                int port = node * SIDES + Integer.numberOfTrailingZeros(mask);
                if (transit[node]) {
                    int at = links[port];
                    while (transit[at] && segment[at] < 0) {
                        segment[at] = segments;
                        int forward = neighbors[at] & ~(1 << ((port % SIDES) ^ 1));
                        port = at * SIDES + Integer.numberOfTrailingZeros(forward);
                        at = links[port];
                    }
                    if (transit[at]) continue; // Closed ring without a source or outlet.
                }
                boundary[edges++] = port;
            }
            boundaryStart[++segments] = edges;
        }
    }

    private int input(int node) {
        return segment[node] * 2;
    }

    private int output(int node) {
        return input(node) + 1;
    }

    private void addSources(long demand) {
        stocks.size = 0;
        int vertex = 2 * segments;
        if (shared) {
            Arrays.fill(groupVertex, -1);
            Arrays.fill(inletArc, -1);
        }
        for (int i = 0; i < supply.length; i++) {
            // A long tank can dwarf the combined int-sized offers. Never inject unused
            // inventory into the graph just to return it at the end of the solve.
            long limit = Math.min(demand, Math.min(available(i), remaining(i)));
            if (limit == 0) continue;
            if (!shared || groupOf[i] < 0) {
                stocks.add(i, input(i), limit);
                continue;
            }
            // Balance by physical tank, not by the number of faces exposing it.
            int group = groupOf[i];
            if (groupVertex[group] < 0) {
                groupVertex[group] = vertex++;
                stocks.add(-1, groupVertex[group], Math.min(demand, groupSupply[group]));
            }
            inletArc[i] = graph.add(groupVertex[group], input(i), limit);
        }
    }

    /** Expand each tank's final share into the actual inlets chosen by the solver. */
    private void readInlets() {
        int count = 0;
        for (int i = 0; i < stocks.size; i++) {
            if (stocks.id[i] < 0) continue;
            stocks.id[count] = stocks.id[i];
            stocks.amount[count++] = stocks.amount[i];
        }
        for (int i = 0; i < inletArc.length; i++) {
            if (inletArc[i] < 0) continue;
            stocks.id[count] = i;
            stocks.amount[count++] = graph.flow(inletArc[i]);
        }
        stocks.size = count;
    }

    private boolean plan(boolean ordinary) {
        sinks.size = 0;
        long demand = 0;
        for (int k = 0; k < requests; k++) {
            int port = ports[k];
            if (request[port] == 0 || minimum[port] > 1) continue;
            sinks.add(port, output(port / SIDES), request[port]);
            demand += request[port];
        }
        if (sinks.size == 0) return false;
        graph.clear();
        addSources(demand);
        if (stocks.size == 0) return false;
        Arrays.fill(capacity, 0, segments, demand);
        for (int i = 0; i < supply.length; i++) {
            capacity[segment[i]] = Math.min(capacity[segment[i]], remaining(i));
        }
        for (int s = 0; s < segments; s++) graph.add(2 * s, 2 * s + 1, capacity[s]);
        for (int k = 0; k < boundaryStart[segments]; k++) {
            int port = boundary[k];
            int from = port / SIDES;
            int next = links[port];
            linkArc[k] = -1;
            if (!open(port)) continue;
            long limit = Math.min(capacity[segment[from]], capacity[segment[next]]);
            if (limit > 0) linkArc[k] = graph.add(output(from), input(next), limit);
        }
        int mark = graph.mark();
        stocks.connect(graph);
        sinks.connect(graph);
        if (graph.augment() == 0) {
            if (ordinary) plans.rememberBlocked();
            return false;
        }
        stocks.read(graph);
        sinks.read(graph);
        graph.truncate(mark);
        sinks.balance(graph, rotation);
        stocks.balance(graph, rotation);
        graph.removeCycles();
        if (shared) readInlets();
        // Compact the solver arc array in place to physical exits in node/side order.
        // Between junctions a transit pipe has only one possible way forward.
        activeEdges = 0;
        for (int k = 0; k < boundaryStart[segments]; k++) {
            if (linkArc[k] < 0 || transit[boundary[k] / SIDES]) continue;
            long amount = graph.flow(linkArc[k]);
            if (amount == 0) continue;
            linkArc[activeEdges] = boundary[k];
            linkLeft[activeEdges++] = amount;
        }
        if (ordinary && !stocks.rounded && !sinks.rounded) {
            plans.remember(stocks, sinks, linkArc, linkLeft, activeEdges);
        }
        return true;
    }

    /** The acyclic positive flow can be peeled one source-to-receiver path at a time.
     * Consume the planned share here, but only charge what the caller actually withdrew. */
    private boolean commit(Delivery delivery) {
        int[] firstArc = towardOutlet;
        for (int i = activeEdges - 1; i >= 0; i--) firstArc[linkArc[i] / SIDES] = i;
        Arrays.fill(firstSink, -1);
        for (int i = sinks.size - 1; i >= 0; i--) {
            sinkLeft[i] = sinks.amount[i];
            if (sinkLeft[i] == 0) continue;
            int node = sinks.id[i] / SIDES;
            nextSink[i] = firstSink[node];
            firstSink[node] = i;
        }
        boolean partial = false;
        int index = Math.floorMod(rotation, stocks.size);
        for (int i = 0; i < stocks.size; i++) {
            int source = stocks.id[index];
            long remaining = stocks.amount[index];
            if (++index == stocks.size) index = 0;
            while (remaining > 0) {
                int node = source;
                int length = 0, arcs = 0;
                long amount = remaining;
                path[length++] = source;
                while (firstSink[node] < 0) {
                    int b = firstArc[node];
                    while (linkLeft[b] == 0) b++;
                    firstArc[node] = b;
                    pathArcs[arcs++] = b;
                    amount = Math.min(amount, linkLeft[b]);
                    int exit = linkArc[b];
                    node = links[exit];
                    path[length++] = node;
                    while (transit[node]) {
                        int entrance = (exit % SIDES) ^ 1;
                        int forward = neighbors[node] & ~(1 << entrance);
                        exit = node * SIDES + Integer.numberOfTrailingZeros(forward);
                        node = links[exit];
                        path[length++] = node;
                    }
                }
                int sink = firstSink[node];
                amount = Math.min(amount, sinkLeft[sink]);
                remaining -= amount;
                for (int a = 0; a < arcs; a++) linkLeft[pathArcs[a]] -= amount;
                sinkLeft[sink] -= amount;
                if (sinkLeft[sink] == 0) firstSink[node] = nextSink[sink];
                partial |= transfer(delivery, sinks.id[sink], amount, length) < amount;
            }
        }
        return partial;
    }

    private long transfer(Delivery delivery, int port, long amount, int length) {
        int source = path[0];
        long actual = delivery.deliver(source, port, amount, path, length);
        if (actual == 0 && minimum[port] > 1) return 0; // Another source may still pay the whole request.
        drawn[source] += actual;
        if (shared && groupOf[source] >= 0) groupSupply[groupOf[source]] -= actual;
        long passing = actual;
        for (int i = 0; i < length && passing > 0; i++) {
            int node = path[i];
            used[node] += passing;
            delivery.recordFlow(node, passing, loss[node] > 0);
            int lost = (int) Math.min(passing, loss[node]);
            passing -= lost;
            loss[node] -= lost;
        }
        // A partial offer invalidates this end's simulated demand for any further solve.
        if (actual < amount) request[port] = 0;
        else if (request[port] > 0) request[port] -= (int) passing;
        return actual;
    }
}

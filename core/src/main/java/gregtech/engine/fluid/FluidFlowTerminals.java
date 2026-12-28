package gregtech.engine.fluid;

/**
 * One side of a transport plan: local suppliers or receiving faces. The max flow determines
 * how much can travel. Residual exchanges then redistribute that fixed amount without
 * preselecting paths, changing the other side's totals, or reducing throughput.
 */
final class FluidFlowTerminals {
    final int[] id, vertex;
    final long[] amount, limit;
    private final long[] floor, target;
    private final int[] edge, order, partitions;
    private final boolean sources;
    int size;

    FluidFlowTerminals(int count, boolean sources) {
        this.sources = sources;
        id = new int[count];
        vertex = new int[count];
        amount = new long[count];
        limit = new long[count];
        floor = new long[count];
        target = new long[count];
        edge = new int[count];
        order = new int[count];
        partitions = new int[count];
    }

    void add(int key, int v, long capacity) {
        id[size] = key;
        vertex[size] = v;
        limit[size] = capacity;
        floor[size++] = 0;
    }

    void reserve(FluidFlowGraph graph, int i, int minimum) {
        if (graph.reserve(vertex[i], minimum)) floor[i] = minimum;
        else limit[i] = 0;
    }

    void connect(FluidFlowGraph graph) {
        for (int i = 0; i < size; i++) {
            edge[i] = sources
                    ? graph.add(graph.source, vertex[i], limit[i])
                    : graph.add(vertex[i], graph.sink, limit[i] - floor[i]);
        }
    }

    void read(FluidFlowGraph graph) {
        for (int i = 0; i < size; i++) amount[i] = floor[i] + graph.flow(edge[i]);
    }

    void balance(FluidFlowGraph graph, int rotation) {
        if (size < 2) return;
        for (int i = 0; i < size; i++) order[i] = i;
        int mark = graph.mark();
        int lo = 0, top = 0;
        partitions[top++] = size;
        while (top > 0) {
            int hi = partitions[--top];
            if (hi - lo > 1 && exchange(graph, lo, hi, rotation)) {
                // A bottleneck prevents equal shares. No further net transfer across this cut
                // is possible, so separately water-fill each side with its own available total.
                graph.findCut();
                int mid = lo;
                for (int j = lo; j < hi; j++) {
                    int i = order[j];
                    if (graph.sourceSide(vertex[i])) {
                        order[j] = order[mid];
                        order[mid++] = i;
                    }
                }
                partitions[top++] = hi;
                partitions[top++] = mid;
            } else {
                lo = hi;
            }
            graph.truncate(mark);
        }
    }

    private boolean exchange(FluidFlowGraph graph, int lo, int hi, int rotation) {
        long total = 0, maximum = 0;
        boolean full = true;
        for (int j = lo; j < hi; j++) {
            int i = order[j];
            total += amount[i];
            maximum = Math.max(maximum, limit[i]);
            if (amount[i] < limit[i]) full = false;
        }
        if (full || total == 0) return false;
        // Find the common integer level. Capped demands and reserved increments don't
        // compete for the remainder with consumers that can actually use another mB.
        long low = 0, high = Math.min(maximum, total);
        while (low < high) {
            long level = low + (high - low + 1) / 2;
            long remaining = total;
            for (int j = lo; j < hi && remaining >= 0; j++) remaining -= share(order[j], level);
            if (remaining >= 0) low = level;
            else high = level - 1;
        }
        long remainder = total;
        int eligible = 0;
        for (int j = lo; j < hi; j++) {
            int i = order[j];
            target[i] = share(i, low);
            remainder -= target[i];
            if (target[i] == low && low < limit[i]) eligible++;
        }
        int rank = remainder == 0 ? 0 : Math.floorMod(rotation, eligible);
        long requested = 0;
        for (int j = lo; j < hi; j++) {
            int i = order[j];
            if (target[i] == low && low < limit[i]) {
                if (rank < remainder) target[i]++;
                if (++rank == eligible) rank = 0;
            }
            long delta = amount[i] - target[i];
            if (delta == 0) continue;
            if (delta > 0) requested += delta;
            // Take from over-served outlets and push to under-served ones. For suppliers,
            // the exchange travels in the opposite direction.
            edge[i] = (delta > 0) != sources
                    ? graph.add(graph.source, vertex[i], Math.abs(delta))
                    : graph.add(vertex[i], graph.sink, Math.abs(delta));
        }
        if (requested == 0) return false;
        long moved = graph.augment();
        for (int j = lo; j < hi; j++) {
            int i = order[j];
            if (target[i] > amount[i]) amount[i] += graph.flow(edge[i]);
            else if (target[i] < amount[i]) amount[i] -= graph.flow(edge[i]);
        }
        return moved < requested;
    }

    private long share(int i, long level) {
        return Math.min(limit[i], Math.max(floor[i], level));
    }
}

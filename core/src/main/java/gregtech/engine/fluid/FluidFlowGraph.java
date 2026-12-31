package gregtech.engine.fluid;

import java.util.Arrays;

/**
 * Residual network for a single fluid. Every arc owns its reverse arc. After the original
 * max flow, terminal arcs can be detached and replaced with temporary exchanges without
 * disturbing the flow inside the pipes.
 */
final class FluidFlowGraph {
    final int source, sink;
    private final int[] head, next, to;
    private final long[] residual;
    private int size;
    private int split, segmentVertices;

    // FIFO push/relabel. Start with distant suppliers to gather a line in one sweep,
    // then advance competing fronts together instead of splitting off long detours.
    private final long[] excess;
    private final int[] height, current, queue, order;
    private int read, write;
    private boolean firstAugment, acyclic;

    FluidFlowGraph(int vertices, int arcs) {
        source = vertices;
        sink = vertices + 1;
        head = new int[vertices + 2];
        next = new int[2 * arcs];
        to = new int[2 * arcs];
        residual = new long[2 * arcs];
        excess = new long[head.length];
        height = new int[head.length];
        current = new int[head.length];
        queue = new int[head.length];
        order = new int[head.length];
    }

    void clear() {
        Arrays.fill(head, -1);
        size = 0;
        firstAugment = true;
    }

    int add(int a, int b, long limit) {
        int edge = size;
        link(a, b, limit);
        link(b, a, 0);
        return edge;
    }

    // Each segment has an even input and the following odd output. Their split
    // arcs are consecutive, so split + vertex addresses that vertex's half.
    void addSegments(int segments, long[] capacity) {
        split = size;
        segmentVertices = 2 * segments;
        for (int s = 0; s < segments; s++) add(2 * s, 2 * s + 1, capacity[s]);
    }

    private void link(int a, int b, long capacity) {
        to[size] = b;
        next[size] = head[a];
        head[a] = size;
        residual[size++] = capacity;
    }

    long flow(int edge) {
        return residual[edge ^ 1];
    }

    int mark() {
        return size;
    }

    void truncate(int mark) {
        while (size > mark) {
            size--;
            head[to[size ^ 1]] = next[size];
        }
    }

    private void consume(int edge, long amount) {
        residual[edge] += amount;
        residual[edge ^ 1] -= amount;
    }

    long augment() {
        Arrays.fill(excess, 0);
        // Saturate the source arcs, then push excess toward the sink or return it.
        for (int e = head[source]; e >= 0; e = next[e]) {
            long amount = residual[e];
            residual[e] = 0;
            residual[e ^ 1] += amount;
            excess[to[e]] += amount;
        }
        int work = relabel();
        // A single sweep only pushes downhill at fixed distances. Local relabels or
        // subsequent fairness exchanges can reverse that ordering and introduce cycles.
        acyclic = firstAugment && read == write;
        firstAugment = false;
        while (read != write) {
            int v = queue[read];
            if (++read == queue.length) read = 0;
            work += discharge(v, false);
            // Recompute exact distances after a full graph's worth of local searches.
            if (work > size && read != write) {
                work = relabel();
            }
        }
        return excess[sink];
    }

    private int discharge(int v, boolean downhill) {
        int work = 0;
        long remaining = excess[v];
        int e = current[v], h = height[v];
        while (remaining > 0) {
            if (e < 0) {
                if (downhill) {
                    enqueue(v);
                    break;
                }
                int best = Integer.MAX_VALUE;
                for (int a = head[v]; a >= 0; a = next[a]) {
                    // Test both without a separate branch for each saturated arc.
                    int neighbor = height[to[a]];
                    if ((residual[a] > 0) & (neighbor < best)) {
                        best = neighbor;
                        e = a;
                    }
                }
                h = best + 1;
                height[v] = h;
                continue;
            }
            work++;
            int w = to[e];
            if (residual[e] == 0 || h != height[w] + 1) {
                e = next[e];
                continue;
            }
            long amount = Math.min(remaining, residual[e]);
            residual[e] -= amount;
            residual[e ^ 1] += amount;
            remaining -= amount;
            if (!downhill && w < source && excess[w] == 0) enqueue(w);
            excess[w] += amount;
        }
        current[v] = e;
        excess[v] = remaining;
        return work;
    }

    // At most one entry per positive-excess vertex; source and sink are never queued.
    private void enqueue(int v) {
        queue[write] = v;
        if (++write == queue.length) write = 0;
    }

    private int relabel() {
        int work = 0;
        Arrays.fill(height, 2 * head.length);
        height[sink] = 0;
        height[source] = head.length;
        // Only excess that cannot reach the sink may return to the source.
        int count = distances(sink, 0);
        count = distances(source, count);
        read = write = 0;
        System.arraycopy(head, 0, current, 0, head.length);
        // With fixed heights every push goes to a vertex later in this sweep.
        // Only excess left at a bottleneck needs the FIFO and local relabelling.
        for (int i = count - 1; i >= 0; i--) {
            int v = order[i];
            if (v < source && excess[v] > 0) work += discharge(v, true);
        }
        return work;
    }

    private int distances(int start, int count) {
        int begin = count;
        order[count++] = start;
        for (int i = begin; i < count; i++) {
            int v = order[i];
            // An unused output has no flow to undo on any outgoing link. Its only
            // possible predecessor is its own input, at the tail of the adjacency list.
            int first = (v & 1) != 0 && v < segmentVertices && residual[split + v] == 0 ? split + v : head[v];
            for (int e = first; e >= 0; e = next[e]) {
                int w = to[e];
                if (height[w] == 2 * head.length && residual[e ^ 1] > 0) {
                    height[w] = height[v] + 1;
                    order[count++] = w;
                }
            }
        }
        return count;
    }

    /** Source side of a minimum cut following an unsuccessful exchange. */
    void findCut() {
        Arrays.fill(height, -1);
        int count = 1;
        order[0] = source;
        height[source] = 0;
        for (int i = 0; i < count; i++) {
            int v = order[i];
            for (int e = head[v]; e >= 0; e = next[e]) {
                int w = to[e];
                if (residual[e] > 0 && height[w] < 0) {
                    height[w] = 0;
                    order[count++] = w;
                }
            }
        }
    }

    boolean sourceSide(int v) {
        return height[v] >= 0;
    }

    /** Cancel circulations so every positive path terminates at a receiver. */
    void removeCycles() {
        if (acyclic) return;
        Arrays.fill(height, -1);
        // With the terminals detached, the only forward arc from an input is
        // its split. Visit each pair once, following links from its output.
        for (int root = 0; root < segmentVertices; root += 2) {
            if (flow(split + root) == 0 || height[root] != -1) continue;
            int top = 0;
            queue[0] = root;
            current[root] = head[root + 1];
            height[root] = top;
            while (top >= 0) {
                int v = queue[top];
                int e = current[v];
                if (e < 0) {
                    height[v] = -2;
                    top--;
                    continue;
                }
                int w = to[e];
                if ((e & 1) != 0 || flow(e) == 0 || height[w] == -2) {
                    current[v] = next[e];
                } else if (height[w] == -1) {
                    height[w] = ++top;
                    queue[top] = w;
                    current[w] = head[w + 1];
                } else {
                    int first = height[w];
                    // Each split carries at least the flow on its selected outgoing link.
                    long amount = flow(e);
                    for (int i = first; i < top; i++) amount = Math.min(amount, flow(current[queue[i]]));
                    for (int i = top; i >= first; i--) {
                        int arc = current[queue[i]];
                        consume(arc, amount);
                        consume(split + queue[i], amount);
                        if (flow(arc) == 0) {
                            while (top > i) height[queue[top--]] = -1;
                        }
                    }
                }
            }
        }
    }
}

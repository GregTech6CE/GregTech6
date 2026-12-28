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

    // Highest-label push/relabel. Moving excess from the farthest vertices first lets
    // thousands of small sources along a line be gathered in a single sweep.
    private final long[] excess;
    private final int[] height, current, queue, order, active;
    private int highest;
    private long[] saved;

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
        active = new int[2 * head.length];
    }

    void clear() {
        Arrays.fill(head, -1);
        size = 0;
    }

    int add(int a, int b, long limit) {
        int edge = size;
        link(a, b, limit);
        link(b, a, 0);
        return edge;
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

    // An indivisible offer either fits in its entirety or leaves the previous plan intact.
    boolean reserve(int vertex, int minimum) {
        if (saved == null) saved = new long[residual.length];
        System.arraycopy(residual, 0, saved, 0, size);
        int offer = add(vertex, sink, minimum);
        boolean accepted = augment() == minimum;
        truncate(offer);
        if (!accepted) System.arraycopy(saved, 0, residual, 0, size);
        return accepted;
    }

    void cutAfter(int vertex) {
        for (int e = head[vertex]; e >= 0; e = next[e]) {
            if ((e & 1) == 0) residual[e ^ 1] = 0;
        }
    }

    /** Restrict another solve to a subset of the last plan, e.g. after partial execution. */
    void restrictToFlow() {
        for (int e = 0; e < size; e += 2) {
            residual[e] = residual[e + 1];
            residual[e + 1] = 0;
        }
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
        relabel();
        int work = 0;
        while (highest >= 0) {
            int v = active[highest];
            if (v < 0) {
                highest--;
                continue;
            }
            active[highest] = queue[v];
            while (excess[v] > 0) {
                int e = current[v];
                if (e < 0) {
                    int best = Integer.MAX_VALUE;
                    for (int a = head[v]; a >= 0; a = next[a]) {
                        if (residual[a] > 0 && height[to[a]] < best) {
                            best = height[to[a]];
                            current[v] = a;
                        }
                    }
                    height[v] = best + 1;
                    continue;
                }
                work++;
                int w = to[e];
                if (residual[e] == 0 || height[v] != height[w] + 1) {
                    current[v] = next[e];
                    continue;
                }
                long amount = Math.min(excess[v], residual[e]);
                residual[e] -= amount;
                residual[e ^ 1] += amount;
                excess[v] -= amount;
                if (w < source && excess[w] == 0) enqueue(w);
                excess[w] += amount;
            }
            // Recompute exact distances after a full graph's worth of local searches.
            if (work > size) {
                relabel();
                work = 0;
            }
        }
        return excess[sink];
    }

    private void enqueue(int v) {
        int level = height[v];
        queue[v] = active[level];
        active[level] = v;
        highest = Math.max(highest, level);
    }

    private void relabel() {
        Arrays.fill(height, -1);
        height[sink] = 0;
        height[source] = head.length;
        // Only excess that cannot reach the sink may return to the source.
        int count = distances(sink, 0);
        count = distances(source, count);
        for (int i = 0; i < source; i++) if (height[i] == -1) height[i] = 2 * head.length;
        Arrays.fill(active, -1);
        highest = -1;
        for (int i = count - 1; i >= 0; i--) {
            int v = order[i];
            if (v < source && excess[v] > 0) enqueue(v);
        }
        System.arraycopy(head, 0, current, 0, head.length);
    }

    private int distances(int start, int count) {
        int begin = count;
        order[count++] = start;
        for (int i = begin; i < count; i++) {
            int v = order[i];
            for (int e = head[v]; e >= 0; e = next[e]) {
                int w = to[e];
                if (height[w] == -1 && residual[e ^ 1] > 0) {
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

    /**
     * Cancel circulations: they consume no stock but must not be reported as traffic or
     * feed a safety stop. Iterative DFS; the returned order visits upstream vertices first.
     */
    int[] removeCycles() {
        Arrays.fill(height, -1);
        System.arraycopy(head, 0, current, 0, head.length);
        int pos = source;
        for (int root = 0; root < source; root++) {
            if (height[root] != -1) continue;
            int top = 0;
            queue[0] = root;
            height[root] = top;
            while (top >= 0) {
                int v = queue[top];
                int e = current[v];
                if (e < 0) {
                    height[v] = -2;
                    order[--pos] = v;
                    top--;
                    continue;
                }
                int w = to[e];
                if ((e & 1) != 0 || flow(e) == 0 || height[w] == -2) {
                    current[v] = next[e];
                } else if (height[w] == -1) {
                    height[w] = ++top;
                    queue[top] = w;
                } else {
                    int first = height[w];
                    long amount = flow(e);
                    for (int i = first; i < top; i++) amount = Math.min(amount, flow(current[queue[i]]));
                    for (int i = top; i >= first; i--) {
                        int arc = current[queue[i]];
                        residual[arc] += amount;
                        residual[arc ^ 1] -= amount;
                        if (flow(arc) == 0) {
                            while (top > i) height[queue[top--]] = -1;
                        }
                    }
                }
            }
        }
        return order;
    }
}

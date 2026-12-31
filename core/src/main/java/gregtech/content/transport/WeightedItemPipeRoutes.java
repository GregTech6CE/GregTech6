package gregtech.content.transport;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Stable minimum-step routing, adapted from brokestar's iterative pipe scan.
 * Loaded-world, face and inventory checks are supplied by the platform adapter.
 * The bounded loaded-only traversal follows masson's network-discovery boundary.
 * Source hashes and original author/license evidence are in core/provenance.
 *
 * <p>A {@link Search} is a resumable Dijkstra from one source. Exits come out nearest first and
 * only as far as a delivery asks, so a source whose nearest exit takes its items explores only up
 * to that exit. Memory grows with the explored region, not with the network, and a search is
 * thrown away whole when the network's layout changes.</p>
 */
public final class WeightedItemPipeRoutes {
    public static final int MAX_VISITED_PIPES = 32_768;

    private WeightedItemPipeRoutes() {}

    /** A pipe network in local indices {@code 0 .. pipes() - 1}, fixed for a search's lifetime. */
    public interface Graph {
        int pipes();

        /** Routing cost of entering {@code pipe}; never negative. */
        long stepSize(int pipe);

        /** Pipes {@code pipe} may hand items to. */
        int[] links(int pipe);

        /** Exit ids beside {@code pipe}, in a fixed order. */
        int[] exits(int pipe);
    }

    /** One exit beside {@code pipe}, at the accumulated step cost of reaching that pipe. */
    public record Exit(int exit, int pipe, long cost) {}

    /** A fully evaluated search, with {@code -1} marking an absent predecessor or the source. */
    public record Routes(int source, List<Exit> exits, int[] previous) {}

    /** Evaluate all reachable exits; delivery callers should retain a lazy {@link Search} instead. */
    public static Routes scan(Graph graph, int source, int visitLimit) {
        Search search = new Search(graph, source, visitLimit);
        List<Exit> exits = new ArrayList<>();
        for (int i = 0; search.hasExit(i); i++) {
            exits.add(new Exit(search.exit(i), search.exitPipe(i), search.exitCost(i)));
        }
        int[] previous = new int[graph.pipes()];
        Arrays.fill(previous, -1);
        for (int i = 0; i < search.records; i++) previous[search.nodes[i]] = search.previousPipe(i);
        return new Routes(source, List.copyOf(exits), previous);
    }

    /**
     * Nearest-first exits from one source, discovered on demand. Equal costs keep discovery order;
     * exits beside one pipe keep the graph's order. At most {@code visitLimit} pipes are settled.
     * Not thread-safe; one per source.
     */
    public static final class Search {
        private static final int ABSENT = -1;

        private final Graph graph;
        private final int source;
        private final int visitLimit;

        // Explored pipes: open-addressed table of record index + 1, records in parallel arrays.
        private int[] table = new int[16];
        private int[] nodes = new int[8];
        private int[] parents = new int[8];
        private int records;

        // Each record enters the heap once, so its index is also the stable discovery order.
        private long[] heapCost = new long[8];
        private int[] heapRecord = new int[8];
        private int heapSize;

        private int[] exitIds = new int[4];
        private int[] exitRecords = new int[4];
        private long[] exitCosts = new long[4];
        private int exitCount;
        private int visited;
        private int pending = ABSENT;
        private long pendingCost;
        private boolean exhausted;

        public Search(Graph graph, int source, int visitLimit) {
            this.graph = Objects.requireNonNull(graph);
            this.source = source;
            this.visitLimit = visitLimit;
            if (source < 0 || source >= graph.pipes() || visitLimit <= 0) {
                exhausted = true;
                return;
            }
            discover(source, ABSENT, 0);
        }

        public int source() {
            return source;
        }

        /** Whether an {@code index}-th nearest exit exists, exploring further only if needed. */
        public boolean hasExit(int index) {
            if (index < 0) throw new IndexOutOfBoundsException(index);
            while (exitCount <= index && !exhausted) step();
            return index < exitCount;
        }

        public int exit(int index) {
            Objects.checkIndex(index, exitCount);
            return exitIds[index];
        }

        public int exitPipe(int index) {
            return nodes[exitRecord(index)];
        }

        public long exitCost(int index) {
            Objects.checkIndex(index, exitCount);
            return exitCosts[index];
        }

        /** The pipe before {@code pipe} on its shortest path; {@code -1} for the source. */
        public int previous(int pipe) {
            int record = table[slotFor(pipe)] - 1;
            return record < 0 ? ABSENT : previousPipe(record);
        }

        private int previousPipe(int record) {
            int parent = parents[record];
            return parent < 0 ? ABSENT : nodes[parent];
        }

        // Delivery walks the predecessor chain by record, without hashing each pipe on every stack.
        int exitRecord(int index) {
            Objects.checkIndex(index, exitCount);
            return exitRecords[index];
        }

        int pipeAt(int record) {
            return nodes[record];
        }

        int parentRecord(int record) {
            return parents[record];
        }

        /** Pipes recorded so far, including the unsettled frontier. */
        public int explored() {
            return records;
        }

        /**
         * Estimated retained bytes for cache budgeting, including allocated array capacity and a
         * conservative fixed allowance for object/array headers and alignment. Excludes the shared graph.
         */
        public long retainedBytes() {
            return 512L + 4L * table.length + 8L * nodes.length + 12L * heapRecord.length + 16L * exitIds.length;
        }

        private void step() {
            // Offer exits before expanding their pipe. A nearby accepting exit can stop the search here.
            if (pending >= 0) {
                for (int next : graph.links(nodes[pending])) discover(next, pending, pendingCost);
            }
            if (heapSize == 0) {
                exhausted = true;
                return;
            }
            pending = heapRecord[0];
            pendingCost = heapCost[0];
            pop();
            for (int exit : graph.exits(nodes[pending])) addExit(exit, pending, pendingCost);
            if (++visited == visitLimit) exhausted = true;
        }

        private void addExit(int exit, int record, long cost) {
            if (exitCount == exitIds.length) {
                exitIds = Arrays.copyOf(exitIds, exitCount * 2);
                exitRecords = Arrays.copyOf(exitRecords, exitCount * 2);
                exitCosts = Arrays.copyOf(exitCosts, exitCount * 2);
            }
            exitIds[exitCount] = exit;
            exitRecords[exitCount] = record;
            exitCosts[exitCount] = cost;
            exitCount++;
        }

        private int slotFor(int pipe) {
            int mask = table.length - 1;
            int slot = (pipe * 0x9E3779B9) >>> 7 & mask;
            while (table[slot] != 0 && nodes[table[slot] - 1] != pipe) slot = slot + 1 & mask;
            return slot;
        }

        private void discover(int pipe, int parent, long parentCost) {
            // All incoming links pay the same nonnegative stepSize(pipe). Later parents have
            // no smaller cost, so even saturated addition cannot improve the first path.
            int slot = slotFor(pipe);
            if (table[slot] != 0) return;
            long cost = addStep(parentCost, graph.stepSize(pipe));
            if (records == nodes.length) {
                nodes = Arrays.copyOf(nodes, records * 2);
                parents = Arrays.copyOf(parents, records * 2);
                table = new int[table.length * 2];
                for (int i = 0; i < records; i++) table[slotFor(nodes[i])] = i + 1;
                slot = slotFor(pipe);
            }
            int record = records++;
            nodes[record] = pipe;
            parents[record] = parent;
            table[slot] = record + 1;
            push(record, cost);
        }

        private static boolean before(long costA, int recordA, long costB, int recordB) {
            return costA < costB || costA == costB && recordA < recordB;
        }

        private void push(int record, long cost) {
            if (heapSize == heapRecord.length) {
                heapCost = Arrays.copyOf(heapCost, heapSize * 2);
                heapRecord = Arrays.copyOf(heapRecord, heapSize * 2);
            }
            int at = heapSize++;
            while (at > 0) {
                int parent = (at - 1) >>> 1;
                if (!before(cost, record, heapCost[parent], heapRecord[parent])) break;
                heapRecord[at] = heapRecord[parent];
                heapCost[at] = heapCost[parent];
                at = parent;
            }
            heapRecord[at] = record;
            heapCost[at] = cost;
        }

        private void pop() {
            if (--heapSize == 0) return;
            long cost = heapCost[heapSize];
            int record = heapRecord[heapSize];
            int at = 0;
            while (at < heapSize / 2) {
                int child = at * 2 + 1;
                int right = child + 1;
                if (right < heapSize
                        && before(heapCost[right], heapRecord[right], heapCost[child], heapRecord[child])) {
                    child = right;
                }
                if (!before(heapCost[child], heapRecord[child], cost, record)) break;
                heapRecord[at] = heapRecord[child];
                heapCost[at] = heapCost[child];
                at = child;
            }
            heapRecord[at] = record;
            heapCost[at] = cost;
        }
    }

    private static long addStep(long accumulated, long step) {
        if (step < 0) throw new IllegalArgumentException("Negative pipe routing step");
        return accumulated > Long.MAX_VALUE - step ? Long.MAX_VALUE : accumulated + step;
    }
}

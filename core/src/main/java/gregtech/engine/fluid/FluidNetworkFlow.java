package gregtech.engine.fluid;

import java.util.Arrays;

/**
 * Reusable workspace for one physical component, in mB. Each wave builds a directed forest
 * toward consumers. Where sources compete, the first downstream fork (or only outlet) also
 * grows an upstream tree. Its available supply is shared between all downstream consumers;
 * only the accepted amount is apportioned back to the sources. Trees never share a segment.
 * No per-path lists, recursion or work proportional to the number of mB. Saturated segments
 * drop out of subsequent waves, so cycles can supply an alternate route.
 */
public final class FluidNetworkFlow {
    private static final int SIDES = 6;
    private static final int LOCAL = 1 << SIDES;
    private static final int UNSEEN = -2;
    private static final int ROOT = -1;

    @FunctionalInterface
    public interface Delivery {
        /** Actual acceptance, never more than offered. A negative port means store at node ~port. */
        long deliver(int port, long offered);
    }

    private final int[] links;
    private final int[] neighbors;
    private final int[] outputs;
    private final int[] outlets;
    private final long[] budget;
    private final long[] supply;
    private final boolean[] stop;
    private final long[] used;
    private final long[] drawn;
    private final int[] request;
    private final int[] minimum;

    // Per-wave forest, in breadth-first order. Each branch is a face, or a pipe's own supply.
    private final int[] queue;
    private final int[] parent;
    private final int[] branches;
    private final int[] inputs;
    private final long[] wanted;
    private final int[] weight;
    private final int[] threshold;
    private final long[] granted;
    private final long[] paid;
    private final boolean[] buffered;
    private final int[] cursor;
    private final int[] supplyCursor;
    private final byte[] priority;
    private int firstRoot;
    private int sources;
    private int sinks;
    private boolean hasStops;

    /** Six ordered ports per node, opposite sides paired (0/1, 2/3, 4/5); -1 for non-pipe faces. */
    public FluidNetworkFlow(int[] links) {
        this.links = links;
        int count = links.length / SIDES;
        neighbors = new int[count];
        for (int port = 0; port < links.length; port++) {
            if (links[port] >= 0) neighbors[port / SIDES] |= 1 << (port % SIDES);
        }
        outputs = new int[count];
        outlets = new int[count];
        budget = new long[count];
        supply = new long[count];
        stop = new boolean[count];
        used = new long[count];
        drawn = new long[count];
        request = new int[links.length];
        minimum = new int[links.length];
        queue = new int[count];
        parent = new int[count];
        branches = new int[count];
        inputs = new int[count];
        wanted = new long[count];
        weight = new int[count];
        threshold = new int[count];
        granted = new long[count];
        paid = new long[count];
        buffered = new boolean[count];
        cursor = new int[count];
        supplyCursor = new int[count];
        priority = new byte[count];
    }

    /** Configure every pipe once per fluid. The arbitration cursors alone persist between passes. */
    public void reset() {
        Arrays.fill(used, 0);
        Arrays.fill(drawn, 0);
        Arrays.fill(outlets, 0);
        sources = sinks = 0;
        hasStops = false;
    }

    /** The caller checks both faces, including receiver channel and filter admission. */
    public void pipe(int node, long bandwidth, long available, int outputMask, boolean mustStore) {
        budget[node] = bandwidth;
        supply[node] = Math.min(available, bandwidth);
        if (supply[node] > 0) sources++;
        outputs[node] = outputMask;
        stop[node] = mustStore;
        hasStops |= mustStore;
    }

    public boolean open(int port) {
        return (outputs[port / SIDES] & (1 << (port % SIDES))) != 0;
    }

    public void request(int port, int amount) {
        request(port, amount, 1);
    }

    /** A discrete receiver such as a cauldron needs at least one whole increment. */
    public void request(int port, int amount, int minimumOffer) {
        if (amount < minimumOffer || !open(port)) return;
        int node = port / SIDES;
        if (outlets[node] == 0) sinks++;
        outlets[node] |= 1 << (port % SIDES);
        request[port] = amount;
        minimum[port] = minimumOffer;
    }

    public long used(int node) {
        return used[node];
    }

    public long drawn(int node) {
        return drawn[node];
    }

    public void dispatch(Delivery delivery) {
        boolean rotate = true;
        while (sinks > 0 && sources > 0) {
            // A safety stop must see incoming fluid in travel order, before any aggregation.
            boolean merge = sources > 1 && !hasStops;
            int count = grow(0, false);
            if (count == 0 || !collectDemand(count, merge)) break;
            if (rotate && count > 1 && parent[queue[1]] == ROOT) firstRoot = queue[1];
            rotate = false;
            if (merge) {
                int downstream = retainForks(count);
                int total = grow(downstream, true);
                if (!collectSupply(downstream, total)) break;
                distribute(downstream, delivery, true);
                apportion(downstream, total, delivery);
            } else {
                distribute(count, delivery, false);
            }
        }
    }

    private int seedSources() {
        Arrays.fill(parent, UNSEEN);
        int count = 0;
        for (int i = 0; i < supply.length; i++) {
            int node = firstRoot + i;
            if (node >= supply.length) node -= supply.length;
            if (budget[node] == 0 || supply[node] == 0) continue;
            parent[node] = ROOT;
            queue[count++] = node;
        }
        return count;
    }

    private int grow(int downstream, boolean reverse) {
        int count = reverse ? downstream : seedSources();
        int[] children = reverse ? inputs : branches;
        for (int i = 0; i < count; i++) {
            int node = queue[i];
            if (i < downstream && parent[node] != ROOT) continue;
            children[node] = reverse ? (supply[node] > 0 ? LOCAL : 0) : outlets[node];
            granted[node] = paid[node] = 0;
            buffered[node] = false;
            int reachable = reverse ? neighbors[node] : neighbors[node] & outputs[node];
            for (int mask = reachable; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                int next = links[node * SIDES + side];
                if (parent[next] != UNSEEN || budget[next] == 0) continue;
                if (reverse && (outputs[next] & (1 << (side ^ 1))) == 0) continue;
                parent[next] = node;
                children[node] |= 1 << side;
                queue[count++] = next;
            }
        }
        return count;
    }

    private boolean collectDemand(int count, boolean merge) {
        boolean reachable = false;
        for (int i = count - 1; i >= 0; i--) {
            int node = queue[i];
            long limit = budget[node];
            if (parent[node] == ROOT && !merge) limit = Math.min(limit, supply[node]);
            long total = 0;
            int leaves = 0;
            int min = Integer.MAX_VALUE;
            for (int mask = branches[node]; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                int step = branchMinimum(node, side);
                long need = branchAmount(node, side);
                if (need == 0 || step > limit) {
                    branches[node] &= ~(1 << side);
                    continue;
                }
                total += Math.min(limit - total, need);
                leaves += branchWeight(node, side);
                min = Math.min(min, step);
            }
            weight[node] = leaves;
            threshold[node] = min;
            wanted[node] = total;
            if (parent[node] != ROOT || total == 0) continue;
            granted[node] = total;
            reachable = true;
        }
        return reachable;
    }

    /** Release demand-free branches and the single path before each fork for reverse gathering. */
    private int retainForks(int count) {
        int downstream = 0;
        for (int i = 0; i < count; i++) {
            int node = queue[i];
            if (wanted[node] == 0 || parent[node] != ROOT && parent[parent[node]] == UNSEEN) {
                parent[node] = UNSEEN;
                continue;
            }
            int mask = branches[node];
            if (parent[node] == ROOT && Integer.bitCount(mask) == 1 && (mask & neighbors[node]) != 0) {
                int child = links[node * SIDES + Integer.numberOfTrailingZeros(mask)];
                parent[child] = ROOT;
                parent[node] = UNSEEN;
                continue;
            }
            queue[downstream++] = node;
        }
        return downstream;
    }

    private boolean collectSupply(int downstream, int count) {
        boolean reachable = false;
        for (int i = count - 1; i >= 0; i--) {
            int node = queue[i];
            if (i < downstream && parent[node] != ROOT) continue;
            long total = 0;
            int leaves = 0;
            for (int mask = inputs[node]; mask != 0; mask &= mask - 1) {
                int side = Integer.numberOfTrailingZeros(mask);
                long stock = branchAmount(node, side);
                if (stock == 0) {
                    inputs[node] &= ~(1 << side);
                    continue;
                }
                total += Math.min(budget[node] - total, stock);
                leaves += branchWeight(node, side);
            }
            if (i < downstream) {
                if (total < threshold[node]) continue;
                granted[node] = Math.min(total, wanted[node]);
                reachable = true;
            } else {
                weight[node] = leaves;
                threshold[node] = 1;
                wanted[node] = total;
            }
        }
        return reachable;
    }

    private void apportion(int downstream, int count, Delivery delivery) {
        for (int i = 0; i < count; i++) {
            int node = queue[i];
            if (i < downstream && parent[node] != ROOT) continue;
            long amount = i < downstream ? paid[node] : granted[node];
            if (amount == 0) continue;
            if (i >= downstream) charge(node, amount);
            split(node, inputs[node], amount, delivery, supplyCursor);
        }
    }

    private void distribute(int count, Delivery delivery, boolean merge) {
        for (int i = 0; i < count; i++) {
            int node = queue[i];
            long amount = granted[node];
            if (amount == 0) continue;
            buffered[node] = parent[node] != ROOT && buffered[parent[node]];
            if (!buffered[node] && stop[node] && parent[node] != ROOT) {
                // Reserve the outlet demand but don't bill or deliver beyond the first safety stop.
                paid[node] = delivery.deliver(~node, amount);
                buffered[node] = true;
                amount = paid[node];
            }
            if (amount > 0) split(node, branches[node], amount, delivery, cursor);
        }
        for (int i = count - 1; i >= 0; i--) {
            int node = queue[i];
            charge(node, paid[node]);
            if (parent[node] == ROOT) {
                if (!merge) draw(node, paid[node]);
            } else {
                paid[parent[node]] += paid[node];
                if (stop[node] && granted[node] > 0) budget[node] = 0;
            }
        }
    }

    private void draw(int node, long amount) {
        if (amount == 0) return;
        drawn[node] += amount;
        supply[node] -= amount;
        if (supply[node] == 0) sources--;
    }

    private void charge(int node, long amount) {
        used[node] += amount;
        budget[node] -= amount;
    }

    // A branch terminates at a consumer face, a subtree, or the node's own tank (reverse flow).
    private long branchAmount(int node, int side) {
        if (side == SIDES) return supply[node];
        int port = node * SIDES + side;
        return links[port] < 0 ? request[port] : wanted[links[port]];
    }

    private int branchMinimum(int node, int side) {
        if (side == SIDES) return 1;
        int port = node * SIDES + side;
        return links[port] < 0 ? minimum[port] : threshold[links[port]];
    }

    private int branchWeight(int node, int side) {
        if (side == SIDES) return 1;
        int next = links[node * SIDES + side];
        return next < 0 ? 1 : weight[next];
    }

    /** Water-fill by reachable leaves, honoring small requests and rotating indivisible units. */
    private void split(int node, int mask, long amount, Delivery delivery, int[] remainders) {
        while (mask != 0 && amount > 0) {
            // Most nodes are straight runs. No division or arbitration is needed here.
            if ((mask & (mask - 1)) == 0) {
                int side = Integer.numberOfTrailingZeros(mask);
                int step = branchMinimum(node, side);
                if (amount >= step) {
                    long need = branchAmount(node, side);
                    grant(node, side, Math.min(amount, need), delivery);
                }
                return;
            }
            int leaves = 0;
            boolean discrete = false;
            for (int bits = mask; bits != 0; bits &= bits - 1) {
                int side = Integer.numberOfTrailingZeros(bits);
                int step = branchMinimum(node, side);
                if (step > amount) {
                    mask &= ~(1 << side);
                    continue;
                }
                leaves += branchWeight(node, side);
                discrete |= step > 1;
            }
            if (mask == 0) return;
            int small = 0;
            for (int bits = mask; bits != 0; bits &= bits - 1) {
                int side = Integer.numberOfTrailingZeros(bits);
                long need = branchAmount(node, side);
                int units = branchWeight(node, side);
                if (need <= share(amount, units, leaves, 0)) small |= 1 << side;
            }
            if (small != 0) {
                for (int bits = small; bits != 0; bits &= bits - 1) {
                    int side = Integer.numberOfTrailingZeros(bits);
                    long need = branchAmount(node, side);
                    grant(node, side, need, delivery);
                    amount -= need;
                }
                mask &= ~small;
                continue;
            }
            // Rotate the rounding boundary over leaves, not faces. With 1 mB for six
            // serial outlets the first face wins once in six ticks, not once in two.
            int phase = remainders[node] % leaves;
            if (amount % leaves != 0) remainders[node] = (phase + 1) % leaves;
            int candidates = discrete ? mask & (-1 << priority[node]) : mask;
            int start = Integer.numberOfTrailingZeros(candidates == 0 ? mask : candidates);
            if (discrete) priority[node] = (byte) ((start + 1) % SIDES);
            long remaining = amount;
            int offset = 0;
            while (mask != 0 && remaining > 0) {
                int after = mask & (-1 << start);
                int side = Integer.numberOfTrailingZeros(after == 0 ? mask : after);
                mask &= ~(1 << side);
                int units = branchWeight(node, side);
                int step = branchMinimum(node, side);
                long quota = share(amount, offset + units, leaves, phase) - share(amount, offset, leaves, phase);
                offset += units;
                if (step > 1) quota = Math.max(step, quota);
                if (quota == 0 || remaining < step) continue;
                quota = Math.min(remaining, quota);
                grant(node, side, quota, delivery);
                remaining -= quota;
            }
            break;
        }
    }

    private static long share(long amount, int units, int leaves, int phase) {
        return amount / leaves * units + (amount % leaves * units + phase) / leaves;
    }

    private void grant(int node, int side, long amount, Delivery delivery) {
        if (side == SIDES) {
            draw(node, amount);
            return;
        }
        int port = node * SIDES + side;
        int child = links[port];
        if (child >= 0) {
            granted[child] = amount;
            return;
        }
        long accepted = buffered[node] ? amount : delivery.deliver(port, amount);
        if (!buffered[node]) paid[node] += accepted;
        request[port] -= (int) accepted;
        if (accepted < amount || request[port] < minimum[port]) {
            outlets[node] &= ~(1 << side);
            if (outlets[node] == 0) sinks--;
        }
    }
}

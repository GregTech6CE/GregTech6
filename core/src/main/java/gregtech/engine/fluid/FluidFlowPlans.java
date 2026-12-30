package gregtech.engine.fluid;

import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;

/**
 * Solutions for recurring continuous flows on one fixed topology. Different fluids can
 * use the same solution, but only with the same constraints. Never retain tanks, paths,
 * receipts or the per-channel loss: those belong to the current delivery.
 */
final class FluidFlowPlans {
    private static final Plan BLOCKED = new Plan(0, 0, null, null);
    private final LinkedHashMap<LongBuffer, Plan> plans = new LinkedHashMap<>(16, 0.75f, true);
    private final int budget, words;
    private int retained;
    private LongBuffer key;

    FluidFlowPlans(int pipes) {
        // Bound storage by pipe count and at most 2 MiB of estimated entries per network.
        budget = Math.min(pipes * 128, 262144);
        words = (pipes + 63) / 64;
    }

    Plan lookup(
            long[] bandwidth,
            int[] neighbors,
            int[] outputs,
            boolean[] transit,
            long[] supply,
            int[] ports,
            int[] request,
            int requests) {
        int size = 2 * words + 4 * bandwidth.length + 1 + 2 * requests;
        if (key == null || key.capacity() < size) key = LongBuffer.allocate(size);
        key.clear();
        // Two bitmaps describe chain grouping and unavailable channels. For the remaining
        // pipes store only changes of rate and restrictions on internal directions.
        long[] bits = key.array();
        Arrays.fill(bits, 0, 2 * words, 0L);
        key.position(2 * words);
        long rate = 0;
        for (int i = 0; i < bandwidth.length; i++) {
            if (transit[i]) bits[i >>> 6] |= 1L << i;
            if (bandwidth[i] == 0) {
                bits[words + (i >>> 6)] |= 1L << i;
                continue;
            }
            // Negative tags distinguish physical sources from direction/rate changes.
            if (supply[i] != 0) key.put(-2L - i).put(supply[i]);
            int allowed = outputs[i] & neighbors[i];
            if (bandwidth[i] == rate && allowed == neighbors[i]) continue;
            rate = bandwidth[i];
            key.put(((long) i << 6) | allowed).put(rate);
        }
        key.put(-1);
        for (int i = 0; i < requests; i++) key.put(ports[i]).put(request[ports[i]]);
        // LongBuffer compares every word, not just the hash. Only immutable copies enter the map.
        return plans.get(key.flip());
    }

    void rememberBlocked() {
        store(BLOCKED);
    }

    void remember(FluidFlowTerminals stocks, FluidFlowTerminals sinks, int[] ports, long[] flow, int edges) {
        int terminals = stocks.size + sinks.size;
        int[] ids = new int[terminals + edges];
        long[] amounts = new long[ids.length];
        System.arraycopy(stocks.id, 0, ids, 0, stocks.size);
        System.arraycopy(sinks.id, 0, ids, stocks.size, sinks.size);
        System.arraycopy(ports, 0, ids, terminals, edges);
        System.arraycopy(stocks.amount, 0, amounts, 0, stocks.size);
        System.arraycopy(sinks.amount, 0, amounts, stocks.size, sinks.size);
        System.arraycopy(flow, 0, amounts, terminals, edges);
        store(new Plan(stocks.size, sinks.size, ids, amounts));
    }

    private void store(Plan plan) {
        int weight = plan.weight(key);
        if (weight > budget) return;
        if (retained + weight > budget) {
            var oldest = plans.entrySet().iterator();
            do {
                var entry = oldest.next();
                retained -= entry.getValue().weight(entry.getKey());
                oldest.remove();
            } while (retained + weight > budget);
        }
        plans.put(LongBuffer.wrap(Arrays.copyOf(key.array(), key.limit())), plan);
        retained += weight;
    }

    /** Physical source nodes, receiving faces and active exits, in that order. No segment
     * indices survive a solve, so a hit need not reconstruct the previous grouping. */
    record Plan(int sources, int receivers, int[] ids, long[] amounts) {
        int weight(LongBuffer key) {
            return 24 + key.limit() + (this == BLOCKED ? 0 : amounts.length + (ids.length + 1) / 2);
        }

        int restore(FluidFlowTerminals stocks, FluidFlowTerminals sinks, int[] ports, long[] flow) {
            if (this == BLOCKED) return -1;
            stocks.size = sources;
            sinks.size = receivers;
            int terminals = sources + receivers;
            int edges = ids.length - terminals;
            System.arraycopy(ids, 0, stocks.id, 0, sources);
            System.arraycopy(ids, sources, sinks.id, 0, receivers);
            System.arraycopy(ids, terminals, ports, 0, edges);
            System.arraycopy(amounts, 0, stocks.amount, 0, sources);
            System.arraycopy(amounts, sources, sinks.amount, 0, receivers);
            System.arraycopy(amounts, terminals, flow, 0, edges);
            return edges;
        }
    }
}

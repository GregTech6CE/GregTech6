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
    private static final Plan BLOCKED = new Plan(null, null);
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
            FluidFlowTerminals stocks,
            FluidFlowTerminals sinks) {
        int size = 2 * words + 2 * bandwidth.length + 2 + 2 * (stocks.size + sinks.size);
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
            int allowed = outputs[i] & neighbors[i];
            if (bandwidth[i] == rate && allowed == neighbors[i]) continue;
            rate = bandwidth[i];
            key.put(((long) i << 6) | allowed).put(rate);
        }
        key.put(-1).put(stocks.size);
        append(stocks);
        append(sinks);
        // LongBuffer compares every word, not just the hash. Only immutable copies enter the map.
        return plans.get(key.flip());
    }

    private void append(FluidFlowTerminals terminals) {
        for (int i = 0; i < terminals.size; i++) key.put(terminals.id[i]).put(terminals.limit[i]);
    }

    void rememberBlocked() {
        store(BLOCKED);
    }

    void remember(FluidFlowTerminals stocks, FluidFlowTerminals sinks, long[] flow, int edges) {
        int count = 0;
        for (int i = 0; i < edges; i++) if (flow[i] > 0) count++;
        int[] arcs = new int[count];
        long[] amounts = new long[stocks.size + sinks.size + count];
        System.arraycopy(stocks.amount, 0, amounts, 0, stocks.size);
        System.arraycopy(sinks.amount, 0, amounts, stocks.size, sinks.size);
        int at = 0;
        for (int i = 0; i < edges; i++) {
            if (flow[i] == 0) continue;
            arcs[at] = i;
            amounts[stocks.size + sinks.size + at++] = flow[i];
        }
        store(new Plan(arcs, amounts));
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

    /** Boundary indices are stable for a given chain grouping. Keep only positive arcs,
     * not the full residual graph. The caller still peels paths in this turn's source order. */
    record Plan(int[] arcs, long[] amounts) {
        int weight(LongBuffer key) {
            return 24 + key.limit() + (this == BLOCKED ? 0 : amounts.length + (arcs.length + 1) / 2);
        }

        boolean restore(FluidFlowTerminals stocks, FluidFlowTerminals sinks, long[] flow) {
            if (this == BLOCKED) return false;
            System.arraycopy(amounts, 0, stocks.amount, 0, stocks.size);
            System.arraycopy(amounts, stocks.size, sinks.amount, 0, sinks.size);
            Arrays.fill(flow, 0);
            for (int i = 0; i < arcs.length; i++) flow[arcs[i]] = amounts[stocks.size + sinks.size + i];
            return true;
        }
    }
}

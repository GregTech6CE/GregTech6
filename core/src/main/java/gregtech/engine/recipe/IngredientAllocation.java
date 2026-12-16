package gregtech.engine.recipe;

import java.util.function.BiPredicate;

/** Allocates overlapping ingredients without expanding their Cartesian product into recipes. */
public final class IngredientAllocation {
    private IngredientAllocation() {}

    /**
     * Match each requirement to one distinct slot. Test each pair at most once, then allow a
     * narrower requirement to displace a broader one along an augmenting path.
     */
    public static boolean canAssignDistinct(int needs, int slots, BiPredicate<Integer, Integer> accepts) {
        if (needs == 0) return true;
        if (needs > slots) return false;
        if (slots == 1) return accepts.test(0, 0);
        var adjacency = new boolean[needs][slots];
        var owner = new int[slots];
        java.util.Arrays.fill(owner, -1);
        for (int need = 0; need < needs; need++) {
            for (int slot = 0; slot < slots; slot++) adjacency[need][slot] = accepts.test(need, slot);
            if (!augment(need, adjacency, owner, new boolean[slots])) return false;
        }
        return true;
    }

    private static boolean augment(int need, boolean[][] adjacency, int[] owner, boolean[] seen) {
        for (int slot = 0; slot < owner.length; slot++) {
            if (seen[slot] || !adjacency[need][slot]) continue;
            seen[slot] = true;
            if (owner[slot] < 0 || augment(owner[slot], adjacency, owner, seen)) {
                owner[slot] = need;
                return true;
            }
        }
        return false;
    }

    /**
     * Each homogeneous requirement chooses one identity, but may consume it from multiple slots.
     * Non-homogeneous requirements may mix any accepting slots. Once homogeneous identities are
     * chosen, {@link #planMixed} assigns all demands jointly so slot order or per-slot guards
     * cannot strand a later requirement.
     */
    public static int[][] plan(
            int[] available, long[] demand, boolean[][] accepts, int[] identities, boolean[] homogeneous) {
        int[] homogeneousInputs = new int[demand.length];
        int homogeneousCount = 0;
        boolean[][] effectiveAccepts = new boolean[demand.length][];
        for (int input = 0; input < demand.length; input++) {
            if (demand[input] > 0 && homogeneous[input]) {
                homogeneousInputs[homogeneousCount++] = input;
                effectiveAccepts[input] = new boolean[available.length];
            } else {
                effectiveAccepts[input] = accepts[input];
            }
        }
        return assign(0, homogeneousInputs, homogeneousCount, available, demand, accepts, identities, effectiveAccepts);
    }

    private static int[][] assign(
            int index,
            int[] homogeneousInputs,
            int homogeneousCount,
            int[] available,
            long[] demand,
            boolean[][] accepts,
            int[] identities,
            boolean[][] effectiveAccepts) {
        if (index == homogeneousCount) return planMixed(available, demand, effectiveAccepts);
        int input = homogeneousInputs[index];
        for (int choice = 0; choice < available.length; choice++) {
            if (available[choice] <= 0 || !accepts[input][choice]) continue;
            int id = identities[choice];
            boolean repeated = false;
            for (int previous = 0; previous < choice; previous++) {
                if (available[previous] > 0 && accepts[input][previous] && identities[previous] == id) {
                    repeated = true;
                    break;
                }
            }
            if (repeated) continue;
            long supply = 0;
            for (int slot = 0; slot < available.length; slot++) {
                boolean allowed = accepts[input][slot] && identities[slot] == id;
                effectiveAccepts[input][slot] = allowed;
                if (allowed && available[slot] > 0) supply += available[slot];
            }
            if (supply < demand[input]) continue;
            int[][] plan = assign(
                    index + 1,
                    homogeneousInputs,
                    homogeneousCount,
                    available,
                    demand,
                    accepts,
                    identities,
                    effectiveAccepts);
            if (plan != null) return plan;
        }
        return null;
    }

    /**
     * Feasible allocation when an input may draw from any accepting slot, regardless of identity.
     * A greedy first-match scan can strand an earlier broad requirement on the only slot a later
     * specific requirement accepts; this is the same bipartite assignment solved as a flow, so the
     * result depends on availability rather than on inventory order.
     *
     * @param available units currently present per slot
     * @param demand    units needed per input
     * @param accepts   whether an input can consume a slot at all
     * @return per-input per-slot amounts, or {@code null} when the demand cannot be met
     */
    public static int[][] planMixed(int[] available, long[] demand, boolean[][] accepts) {
        int inputs = demand.length;
        int slots = available.length;
        long total = 0;
        for (long need : demand) total += need;
        if (total == 0) return new int[inputs][slots];
        int source = 0;
        int firstInput = 1;
        int firstSlot = firstInput + inputs;
        int sink = firstSlot + slots;
        long[][] capacity = new long[sink + 1][sink + 1];
        for (int input = 0; input < inputs; input++) capacity[source][firstInput + input] = demand[input];
        for (int slot = 0; slot < slots; slot++) capacity[firstSlot + slot][sink] = Math.max(0, available[slot]);
        for (int input = 0; input < inputs; input++)
            for (int slot = 0; slot < slots; slot++)
                if (accepts[input][slot] && available[slot] > 0)
                    capacity[firstInput + input][firstSlot + slot] =
                            Math.min(demand[input], Math.max(0, available[slot]));
        long flow = 0;
        int[] parent = new int[sink + 1];
        while (true) {
            java.util.Arrays.fill(parent, -1);
            parent[source] = source;
            var queue = new java.util.ArrayDeque<Integer>();
            queue.add(source);
            while (!queue.isEmpty() && parent[sink] < 0) {
                int current = queue.poll();
                for (int next = 0; next <= sink; next++)
                    if (parent[next] < 0 && capacity[current][next] > 0) {
                        parent[next] = current;
                        queue.add(next);
                    }
            }
            if (parent[sink] < 0) break;
            long push = Long.MAX_VALUE;
            for (int node = sink; node != source; node = parent[node])
                push = Math.min(push, capacity[parent[node]][node]);
            for (int node = sink; node != source; node = parent[node]) {
                capacity[parent[node]][node] -= push;
                capacity[node][parent[node]] += push;
            }
            flow += push;
        }
        if (flow != total) return null;
        int[][] taken = new int[inputs][slots];
        for (int input = 0; input < inputs; input++)
            for (int slot = 0; slot < slots; slot++) {
                // The residual back edge carries exactly what the forward edge accepted.
                long used = capacity[firstSlot + slot][firstInput + input];
                if (used > 0) taken[input][slot] = (int) used;
            }
        return taken;
    }
}

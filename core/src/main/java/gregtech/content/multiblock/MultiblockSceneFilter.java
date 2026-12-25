package gregtech.content.multiblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Pure-Java Y-axis layer visibility filtering and material counting for 3D multiblock previews. */
public final class MultiblockSceneFilter {
    public enum LayerMode {
        SINGLE,
        CUMULATIVE
    }

    /**
     * One non-air block entry inside a multiblock preview.
     *
     * <p>A fixed cell carries a single {@code materialKey} (or {@code null} for non-buildable predicates) and empty
     * {@code optionalChoices}. A dynamic cell with buildable alternatives keeps {@code materialKey} null and lists
     * every accepted choice in {@code optionalChoices}.</p>
     */
    public record Cell(int y, @Nullable String materialKey, List<String> optionalChoices) {
        public Cell(int y, @Nullable String materialKey) {
            this(y, materialKey, List.of());
        }

        public Cell {
            optionalChoices = optionalChoices == null ? List.of() : List.copyOf(optionalChoices);
        }

        public static Cell optional(int y, List<String> choices) {
            return new Cell(y, null, choices);
        }

        public boolean isOptional() {
            return !optionalChoices.isEmpty();
        }
    }

    /** A group of dynamic cells sharing the same unordered candidate set, counted together. */
    public record OptionalGroup(List<String> choices, int count) {
        public OptionalGroup {
            choices = List.copyOf(choices);
            if (count <= 0) throw new IllegalArgumentException("Optional group count must be positive: " + count);
        }
    }

    /** Fixed material counts and dynamic optional slot groups for a full structure or visible slice. */
    public record MaterialSummary(Map<String, Integer> fixedMaterials, List<OptionalGroup> optionalGroups) {
        public MaterialSummary {
            fixedMaterials = Collections.unmodifiableMap(new LinkedHashMap<>(fixedMaterials));
            optionalGroups = List.copyOf(optionalGroups);
        }

        public boolean isEmpty() {
            return fixedMaterials.isEmpty() && optionalGroups.isEmpty();
        }
    }

    private final List<Cell> cells;
    private final Map<List<String>, List<String>> displayOrderByCanonicalKey;
    private final MaterialSummary allSummary;

    private MultiblockSceneFilter(List<Cell> cells) {
        this.cells = List.copyOf(cells);
        Map<List<String>, List<String>> order = new LinkedHashMap<>();
        for (Cell cell : this.cells) {
            if (!cell.isOptional()) continue;
            List<String> distinct = distinctChoices(cell.optionalChoices());
            if (distinct.isEmpty()) continue;
            order.putIfAbsent(canonicalKey(distinct), distinct);
        }
        this.displayOrderByCanonicalKey = Collections.unmodifiableMap(order);
        this.allSummary = summarize(null);
    }

    public static MultiblockSceneFilter of(List<Cell> cells) {
        return new MultiblockSceneFilter(cells);
    }

    /** Evaluates visibility for every cell under the active Y-axis layer mode. */
    public boolean[] visibility(LayerMode mode, int layerY) {
        boolean[] visible = new boolean[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            int y = cells.get(i).y();
            visible[i] = switch (mode) {
                case SINGLE -> y == layerY;
                case CUMULATIVE -> y <= layerY;
            };
        }
        return visible;
    }

    /** Fixed {@link Cell#materialKey()} counts across the full structure, sorted by count descending. */
    public Map<String, Integer> allMaterials() {
        return allSummary.fixedMaterials();
    }

    /** Fixed {@link Cell#materialKey()} counts for currently visible cells, sorted by count descending. */
    public Map<String, Integer> visibleMaterials(boolean[] visible) {
        return summarize(visible).fixedMaterials();
    }

    /** Dynamic optional slot groups across the full structure, sorted by slot count descending. */
    public List<OptionalGroup> allOptionalGroups() {
        return allSummary.optionalGroups();
    }

    /** Dynamic optional slot groups for currently visible cells, sorted by slot count descending. */
    public List<OptionalGroup> visibleOptionalGroups(boolean[] visible) {
        return summarize(visible).optionalGroups();
    }

    /** Fixed material counts and dynamic optional slot groups across the full structure. */
    public MaterialSummary allMaterialSummary() {
        return allSummary;
    }

    /** Fixed material counts and dynamic optional slot groups for currently visible cells. */
    public MaterialSummary visibleMaterialSummary(boolean[] visible) {
        return summarize(visible);
    }

    private MaterialSummary summarize(@Nullable boolean[] visible) {
        Map<String, Integer> fixedCounts = new LinkedHashMap<>();
        Map<List<String>, Integer> optionalCounts = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (visible != null && !visible[i]) continue;
            Cell cell = cells.get(i);
            if (cell.isOptional()) {
                List<String> distinct = distinctChoices(cell.optionalChoices());
                if (!distinct.isEmpty()) optionalCounts.merge(canonicalKey(distinct), 1, Integer::sum);
            } else {
                String key = cell.materialKey();
                if (key != null && !key.isEmpty()) fixedCounts.merge(key, 1, Integer::sum);
            }
        }
        return new MaterialSummary(sortFixed(fixedCounts), sortOptional(optionalCounts));
    }

    private Map<String, Integer> sortFixed(Map<String, Integer> counts) {
        if (counts.isEmpty()) return Map.of();
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                .reversed()
                .thenComparing(Map.Entry::getKey));
        Map<String, Integer> ordered = new LinkedHashMap<>(sorted.size());
        for (Map.Entry<String, Integer> entry : sorted) ordered.put(entry.getKey(), entry.getValue());
        return Collections.unmodifiableMap(ordered);
    }

    private List<OptionalGroup> sortOptional(Map<List<String>, Integer> counts) {
        if (counts.isEmpty()) return List.of();
        List<Map.Entry<List<String>, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.<Map.Entry<List<String>, Integer>>comparingInt(Map.Entry::getValue)
                .reversed()
                .thenComparing(Map.Entry::getKey, MultiblockSceneFilter::compareStringLists));
        List<OptionalGroup> groups = new ArrayList<>(sorted.size());
        for (Map.Entry<List<String>, Integer> entry : sorted) {
            List<String> display = displayOrderByCanonicalKey.getOrDefault(entry.getKey(), entry.getKey());
            groups.add(new OptionalGroup(display, entry.getValue()));
        }
        return List.copyOf(groups);
    }

    private static List<String> distinctChoices(List<String> raw) {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (String choice : raw) {
            if (choice != null && !choice.isBlank()) seen.add(choice);
        }
        return List.copyOf(seen);
    }

    private static List<String> canonicalKey(List<String> distinct) {
        List<String> sorted = new ArrayList<>(distinct);
        Collections.sort(sorted);
        return List.copyOf(sorted);
    }

    private static int compareStringLists(List<String> a, List<String> b) {
        int limit = Math.min(a.size(), b.size());
        for (int i = 0; i < limit; i++) {
            int cmp = a.get(i).compareTo(b.get(i));
            if (cmp != 0) return cmp;
        }
        return Integer.compare(a.size(), b.size());
    }
}

package gregtech.content.multiblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Pure-Java Y-axis layer visibility filtering and material counting for 3D multiblock previews. */
public final class MultiblockSceneFilter {
    public enum LayerMode {
        ALL,
        SINGLE,
        CUMULATIVE
    }

    /** One non-air block entry inside a multiblock preview; {@code materialKey} is null for non-buildable predicates. */
    public record Cell(int y, @Nullable String materialKey) {}

    private final List<Cell> cells;
    private final Map<String, Integer> allMaterials;

    private MultiblockSceneFilter(List<Cell> cells) {
        this.cells = List.copyOf(cells);
        this.allMaterials = countMaterials(null);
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
                case ALL -> true;
                case SINGLE -> y == layerY;
                case CUMULATIVE -> y <= layerY;
            };
        }
        return visible;
    }

    /** Non-empty {@link Cell#materialKey()} counts across the full structure, sorted by count descending. */
    public Map<String, Integer> allMaterials() {
        return allMaterials;
    }

    /** Non-empty {@link Cell#materialKey()} counts for currently visible cells, sorted by count descending. */
    public Map<String, Integer> visibleMaterials(boolean[] visible) {
        return countMaterials(visible);
    }

    private Map<String, Integer> countMaterials(@Nullable boolean[] visible) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (visible != null && !visible[i]) continue;
            String key = cells.get(i).materialKey();
            if (key != null && !key.isEmpty()) counts.merge(key, 1, Integer::sum);
        }
        if (counts.isEmpty()) return Map.of();
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                .reversed()
                .thenComparing(Map.Entry::getKey));
        Map<String, Integer> ordered = new LinkedHashMap<>(sorted.size());
        for (Map.Entry<String, Integer> entry : sorted) ordered.put(entry.getKey(), entry.getValue());
        return Collections.unmodifiableMap(ordered);
    }
}

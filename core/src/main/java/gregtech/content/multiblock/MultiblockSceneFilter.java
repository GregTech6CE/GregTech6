package gregtech.content.multiblock;

import gregtech.api.multiblock.StructureRole;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Pure-Java shell classification, cutaway masking, visibility filtering, and material counting for 3D previews. */
public final class MultiblockSceneFilter {
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    public enum LayerMode {
        ALL,
        SINGLE,
        CUMULATIVE
    }

    /** One non-air block entry inside a multiblock preview. */
    public record Cell(
            int x,
            int y,
            int z,
            boolean controller,
            StructureRole role,
            @Nullable String partKey,
            @Nullable String materialKey,
            boolean repeating) {}

    /** Active viewer filter state; {@code stageIndex < 0} selects all stages. */
    public record State(LayerMode layerMode, int layerY, int stageIndex, boolean cutaway) {}

    private final List<Cell> cells;
    private final boolean[] outerShell;
    private final boolean[] cutawayHidden;
    private final boolean hasCutaway;

    private MultiblockSceneFilter(List<Cell> cells, boolean[] outerShell, boolean[] cutawayHidden, boolean hasCutaway) {
        this.cells = cells;
        this.outerShell = outerShell;
        this.cutawayHidden = cutawayHidden;
        this.hasCutaway = hasCutaway;
    }

    /**
     * Flood-fills around the padded bounding box to separate outer shell from enclosed interior cells.
     *
     * <p>When at least one enclosed non-controller cell exists, cutaway hides the non-controller outer shell.
     * Otherwise, for hollow structures or structures spanning at least 3 blocks on every axis, cutaway hides the
     * three exterior faces facing GuideME's default {@code ISOMETRIC_NORTH_EAST} camera ({@code +X}, {@code +Y},
     * {@code -Z}), keeping the controller visible.</p>
     */
    public static MultiblockSceneFilter analyze(List<Cell> cells) {
        int count = cells.size();
        if (count == 0) return new MultiblockSceneFilter(List.of(), new boolean[0], new boolean[0], false);

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Cell cell : cells) {
            minX = Math.min(minX, cell.x());
            minY = Math.min(minY, cell.y());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxY = Math.max(maxY, cell.y());
            maxZ = Math.max(maxZ, cell.z());
        }

        int spanX = maxX - minX + 1;
        int spanY = maxY - minY + 1;
        int spanZ = maxZ - minZ + 1;
        int sx = spanX + 2;
        int sy = spanY + 2;
        int sz = spanZ + 2;
        int total = sx * sy * sz;
        boolean[] occupied = new boolean[total];
        for (Cell cell : cells) {
            // Exclude optional repeating extensions so they do not enclose base cap blocks as interior/core.
            if (cell.repeating()) continue;
            occupied[gridIndex(cell.x() - minX + 1, cell.y() - minY + 1, cell.z() - minZ + 1, sy, sz)] = true;
        }

        boolean[] outside = new boolean[total];
        int[] queue = new int[total];
        int head = 0;
        int tail = 0;
        outside[0] = true;
        queue[tail++] = 0;
        int outsideCount = 1;
        while (head < tail) {
            int current = queue[head++];
            int cz = current % sz;
            int rem = current / sz;
            int cy = rem % sy;
            int cx = rem / sy;
            for (int d = 0; d < 6; d++) {
                int nx = cx + DX[d];
                int ny = cy + DY[d];
                int nz = cz + DZ[d];
                if (nx < 0 || nx >= sx || ny < 0 || ny >= sy || nz < 0 || nz >= sz) continue;
                int next = gridIndex(nx, ny, nz, sy, sz);
                if (outside[next] || occupied[next]) continue;
                outside[next] = true;
                queue[tail++] = next;
                outsideCount++;
            }
        }

        int occupiedCount = 0;
        for (boolean flag : occupied) {
            if (flag) occupiedCount++;
        }
        boolean hollow = outsideCount + occupiedCount < total;

        boolean[] outerShell = new boolean[count];
        int nonControllerCount = 0;
        boolean hasInterior = false;
        for (int i = 0; i < count; i++) {
            Cell cell = cells.get(i);
            int gx = cell.x() - minX + 1;
            int gy = cell.y() - minY + 1;
            int gz = cell.z() - minZ + 1;
            boolean touchesOutside = false;
            for (int d = 0; d < 6; d++) {
                if (outside[gridIndex(gx + DX[d], gy + DY[d], gz + DZ[d], sy, sz)]) {
                    touchesOutside = true;
                    break;
                }
            }
            outerShell[i] = touchesOutside;
            if (!cell.controller()) {
                nonControllerCount++;
                if (!touchesOutside) hasInterior = true;
            }
        }

        boolean[] cutawayHidden = new boolean[count];
        int hiddenCount = 0;
        if (hasInterior) {
            for (int i = 0; i < count; i++) {
                if (!cells.get(i).controller() && outerShell[i]) {
                    cutawayHidden[i] = true;
                    hiddenCount++;
                }
            }
        } else if (hollow || (spanX >= 3 && spanY >= 3 && spanZ >= 3)) {
            for (int i = 0; i < count; i++) {
                Cell cell = cells.get(i);
                if (!cell.controller() && (cell.x() == maxX || cell.y() == maxY || cell.z() == minZ)) {
                    cutawayHidden[i] = true;
                    hiddenCount++;
                }
            }
        }

        boolean hasCutaway = hiddenCount > 0 && hiddenCount < nonControllerCount;
        if (!hasCutaway) cutawayHidden = new boolean[count];
        return new MultiblockSceneFilter(List.copyOf(cells), outerShell, cutawayHidden, hasCutaway);
    }

    public boolean[] outerShell() {
        return outerShell.clone();
    }

    public boolean hasCutaway() {
        return hasCutaway;
    }

    /** Evaluates visibility for every cell under the active layer, stage, and cutaway filters. */
    public boolean[] visibility(State state, int[] cellStage) {
        boolean[] visible = new boolean[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            boolean inLayer = switch (state.layerMode()) {
                case ALL -> true;
                case SINGLE -> cell.y() == state.layerY();
                case CUMULATIVE -> cell.y() <= state.layerY();
            };
            if (!inLayer) continue;
            if (state.stageIndex() >= 0 && cellStage[i] > state.stageIndex()) continue;
            if (state.cutaway() && hasCutaway && cutawayHidden[i]) continue;
            visible[i] = true;
        }
        return visible;
    }

    /** Aggregates non-empty {@link Cell#materialKey()} counts for currently visible cells, sorted by count descending. */
    public Map<String, Integer> visibleMaterials(boolean[] visible) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (!visible[i]) continue;
            String key = cells.get(i).materialKey();
            if (key != null && !key.isEmpty()) counts.merge(key, 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                .reversed()
                .thenComparing(Map.Entry::getKey));
        Map<String, Integer> ordered = new LinkedHashMap<>(sorted.size());
        for (Map.Entry<String, Integer> entry : sorted) ordered.put(entry.getKey(), entry.getValue());
        return ordered;
    }

    private static int gridIndex(int x, int y, int z, int sy, int sz) {
        return (x * sy + y) * sz + z;
    }
}

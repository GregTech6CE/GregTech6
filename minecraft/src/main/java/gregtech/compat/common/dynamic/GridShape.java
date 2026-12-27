package gregtech.compat.common.dynamic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Single source of truth for crafting grid geometry, 2x2/3x3 fit checks, and 9-slot alignment
 * across EMI and JEI adapters.
 */
public sealed interface GridShape permits GridShape.Shaped, GridShape.Shapeless {
    boolean shapeless();

    /** Returns whether this shape fits inside a crafting grid of size {@code width x height}. */
    boolean canFit(int width, int height);

    static Shaped shaped(int width, int height) {
        return new Shaped(width, height, false, false);
    }

    static Shaped shapedFullGrid() {
        return new Shaped(3, 3, false, true);
    }

    static Shapeless shapeless(int slotCount) {
        return new Shapeless(slotCount, false);
    }

    /**
     * Ordered crafting grid. {@link CraftingDisplaySpec#inputs()} always carries 9 row-major slots
     * for shaped specs; {@code width}/{@code height} record the compact bounding box, while
     * {@code forceFullGrid} pins position-sensitive patterns to a full 3x3 matrix.
     */
    record Shaped(int width, int height, boolean allowMirror, boolean forceFullGrid) implements GridShape {
        public Shaped {
            if (width < 1 || width > 3) {
                throw new IllegalArgumentException("Shaped width must be in [1, 3], got " + width);
            }
            if (height < 1 || height > 3) {
                throw new IllegalArgumentException("Shaped height must be in [1, 3], got " + height);
            }
        }

        public int effectiveWidth() {
            return forceFullGrid ? 3 : width;
        }

        public int effectiveHeight() {
            return forceFullGrid ? 3 : height;
        }

        @Override
        public boolean shapeless() {
            return false;
        }

        @Override
        public boolean canFit(int gridWidth, int gridHeight) {
            if (gridWidth < 1 || gridHeight < 1) {
                return false;
            }
            if (forceFullGrid) {
                return gridWidth >= 3 && gridHeight >= 3;
            }
            return width <= gridWidth && height <= gridHeight;
        }
    }

    /**
     * Unordered crafting grid. Fits in any grid whose total cell count is at least
     * {@code slotCount}, unless {@code force3x3} requires a 3x3 table.
     */
    record Shapeless(int slotCount, boolean force3x3) implements GridShape {
        public Shapeless {
            if (slotCount < 1 || slotCount > 9) {
                throw new IllegalArgumentException("Shapeless slotCount must be in [1, 9], got " + slotCount);
            }
        }

        @Override
        public boolean shapeless() {
            return true;
        }

        @Override
        public boolean canFit(int gridWidth, int gridHeight) {
            if (gridWidth < 1 || gridHeight < 1) {
                return false;
            }
            if (force3x3) {
                return gridWidth >= 3 && gridHeight >= 3;
            }
            return (long) gridWidth * (long) gridHeight >= slotCount;
        }
    }

    /**
     * Maps a compact {@code width * height} row-major list into a 9-element 3x3 row-major grid
     * anchored at top-left {@code (0, 0)}, filling unused cells with {@code empty}.
     */
    static <T> List<T> toNineGrid(int width, int height, List<T> compact, T empty) {
        if (width < 1 || width > 3) {
            throw new IllegalArgumentException("width must be in [1, 3], got " + width);
        }
        if (height < 1 || height > 3) {
            throw new IllegalArgumentException("height must be in [1, 3], got " + height);
        }
        Objects.requireNonNull(compact, "compact");
        Objects.requireNonNull(empty, "empty");
        int expected = width * height;
        if (compact.size() != expected) {
            throw new IllegalArgumentException(
                    "Expected " + expected + " compact slots for " + width + "x" + height + ", got " + compact.size());
        }
        var grid = new ArrayList<T>(Collections.nCopies(9, empty));
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                T cell = Objects.requireNonNull(compact.get(y * width + x), "compact cell");
                grid.set(y * 3 + x, cell);
            }
        }
        return List.copyOf(grid);
    }

    /** Pads a list of up to 9 elements with trailing {@code empty} values to a 9-slot list. */
    static <T> List<T> padToNineGrid(List<T> items, T empty) {
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(empty, "empty");
        if (items.size() > 9) {
            throw new IllegalArgumentException("Expected at most 9 slots, got " + items.size());
        }
        var grid = new ArrayList<T>(9);
        for (T item : items) {
            grid.add(Objects.requireNonNull(item, "slot item"));
        }
        while (grid.size() < 9) {
            grid.add(empty);
        }
        return List.copyOf(grid);
    }
}

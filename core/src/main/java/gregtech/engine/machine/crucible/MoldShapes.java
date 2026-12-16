package gregtech.engine.machine.crucible;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Original GT6 5x5 mold table, including rotations/mirrors and overwrite order.
 * Output Items/Blocks stay on each platform. Source: Gregorius Techneticies / GregTech 6 team, MultiTileEntityMold (LGPL).
 * Initialize after the shared material/prefix domain bootstrap.
 */
public final class MoldShapes {
    public static final int SHAPE_MASK = 0b11111_11111_11111_11111_11111;
    private static final int COL0_MASK = 0b00001_00001_00001_00001_00001;
    private static final int COL4_MASK = 0b10000_10000_10000_10000_10000;

    public record Recipe(MaterialPrefix itemPrefix, boolean blockSolid) {}

    public record Entry(Recipe recipe, int count) {
        public Entry {
            Objects.requireNonNull(recipe, "recipe");
            if (count <= 0) throw new IllegalArgumentException("count must be positive: " + count);
        }
    }

    public record CastingPlan(List<Entry> outputs, boolean nuggetFallback, long requiredMaterialUnits) {
        public static final CastingPlan EMPTY = new CastingPlan(List.of(), false, 0L);

        public CastingPlan {
            outputs = List.copyOf(outputs);
        }

        public boolean isEmpty() {
            return outputs.isEmpty();
        }
    }

    private record Non4Shape(int mask, int halo, Recipe recipe) {}

    private static final Comparator<Entry> ENTRY_ORDER = Comparator.comparingLong(
                    (Entry entry) -> recipeUnits(entry.recipe()))
            .reversed()
            .thenComparing(entry -> sourcePrefixName(entry.recipe()));

    private static final Map<Integer, Recipe> MOLD_RECIPES = new HashMap<>();
    private static final List<Non4Shape> NON4_SHAPES = new ArrayList<>();

    static {
        initMoldRecipes();
    }

    private MoldShapes() {}

    private static Recipe item(MaterialPrefix prefix) {
        return new Recipe(prefix, false);
    }

    public static Map<Integer, Recipe> recipes() {
        return Collections.unmodifiableMap(MOLD_RECIPES);
    }

    /** Original masked lookup; unknown nonzero cavity patterns cast nuggets. */
    public static Recipe recipe(int rawShape) {
        int key = rawShape & SHAPE_MASK;
        Recipe recipe = MOLD_RECIPES.get(key);
        if (recipe == null && rawShape != 0) return item(MaterialPrefix.nugget);
        return recipe;
    }

    /**
     * Resolve a 5x5 carved bitmask into one or more 4-separated shapes, preferring an exact
     * whole-grid match first. Unmatched isolated cells are added as nuggets alongside any matched
     * named shapes, or fall back entirely to bit-count nuggets when no named shape matches.
     */
    public static CastingPlan plan(int rawShape) {
        int key = rawShape & SHAPE_MASK;
        if (key == 0) return CastingPlan.EMPTY;

        Recipe exact = MOLD_RECIPES.get(key);
        if (exact != null) {
            return new CastingPlan(List.of(new Entry(exact, 1)), false, recipeUnits(exact));
        }

        Map<Recipe, Integer> counts = new HashMap<>();
        int remaining = key;
        int unmatched = 0;
        while (remaining != 0) {
            int component = extractComponent(remaining, Integer.lowestOneBit(remaining));
            remaining &= ~component;
            Recipe matched = MOLD_RECIPES.get(component);
            if (matched != null) {
                counts.merge(matched, 1, Integer::sum);
            } else {
                unmatched |= component;
            }
        }

        if (unmatched != 0) {
            List<Non4Shape> candidates = new ArrayList<>();
            for (Non4Shape shape : NON4_SHAPES) {
                if ((unmatched & shape.mask()) == shape.mask() && (shape.halo() & (unmatched & ~shape.mask())) == 0) {
                    candidates.add(shape);
                }
            }
            for (int i = 0; i < candidates.size(); i++) {
                Non4Shape candidate = candidates.get(i);
                boolean overlaps = false;
                for (int j = 0; j < candidates.size(); j++) {
                    if (i != j && (candidate.mask() & candidates.get(j).mask()) != 0) {
                        overlaps = true;
                        break;
                    }
                }
                if (!overlaps) {
                    counts.merge(candidate.recipe(), 1, Integer::sum);
                    unmatched &= ~candidate.mask();
                }
            }
        }

        if (counts.isEmpty()) {
            int nuggets = Integer.bitCount(key);
            return new CastingPlan(
                    List.of(new Entry(item(MaterialPrefix.nugget), nuggets)), true, (long) nuggets * GTValues.U9);
        }

        if (unmatched != 0) {
            counts.merge(item(MaterialPrefix.nugget), Integer.bitCount(unmatched), Integer::sum);
        }

        List<Entry> entries = new ArrayList<>(counts.size());
        long totalUnits = 0L;
        for (Map.Entry<Recipe, Integer> entry : counts.entrySet()) {
            entries.add(new Entry(entry.getKey(), entry.getValue()));
            totalUnits += recipeUnits(entry.getKey()) * entry.getValue();
        }
        entries.sort(ENTRY_ORDER);
        return new CastingPlan(entries, false, totalUnits);
    }

    public static boolean isNuggetFallback(int rawShape) {
        return plan(rawShape).nuggetFallback();
    }

    public static long requiredMaterialUnits(int rawShape) {
        return plan(rawShape).requiredMaterialUnits();
    }

    private static long recipeUnits(Recipe recipe) {
        // MaterialPrefixes.java defines the original storage block as 9U.
        return recipe.blockSolid() ? 9L * GTValues.U : recipe.itemPrefix().getMaterialWeight();
    }

    private static int orthNeighbors(int mask) {
        int left = (mask & ~COL0_MASK) >>> 1;
        int right = (mask & ~COL4_MASK) << 1;
        int up = mask >>> 5;
        int down = (mask << 5) & SHAPE_MASK;
        return left | right | up | down;
    }

    private static int orthHalo(int mask) {
        return mask | orthNeighbors(mask);
    }

    private static int extractComponent(int mask, int seed) {
        int component = seed;
        while (true) {
            int expanded = (component | orthNeighbors(component)) & mask;
            if (expanded == component) return component;
            component = expanded;
        }
    }

    /** OP category identity for the original prefix name localization. */
    public static String sourcePrefixName(Recipe recipe) {
        if (recipe.blockSolid()) return "blockSolid";
        return recipe.itemPrefix() == MaterialPrefix.itemCasing
                ? "casingSmall"
                : recipe.itemPrefix().getName();
    }

    /**
     * Populate the 5x5 mold lookup table from the 29 canonical GT6 shapes closed under
     * 5x5 bounded translations and D4 (rotations and mirrors), preserving declaration order.
     */
    private static void initMoldRecipes() {
        register(MaterialPrefix.toolHeadBuilderwand, ".#.#.", ".###.", "#####", "..#..");
        register(MaterialPrefix.billet, ".##.", "####", "####", ".##.");
        register(MaterialPrefix.toolHeadRawPlow, "####.", "####.", "#####", "####.", "####.");
        register(MaterialPrefix.stickLong, "....#", "...#.", "..#..", ".#...", "#....");
        register(MaterialPrefix.plate, "#####", "#####", "#####", "#####", "#####");
        register(MaterialPrefix.itemCasing, "###.#", "###.#", "###.#", "....#", "###..");
        register(MaterialPrefix.gearGt, "#.#.#", ".###.", "##.##", ".###.", "#.#.#");
        register(MaterialPrefix.gearGtSmall, ".#.#.", "#####", ".#.#.", "#####", ".#.#.");

        register(MaterialPrefix.ingot, "###", "###", "###", "###", "###");
        register(MaterialPrefix.toolHeadRawAxeDouble, "###", "##.", "##.", "##.", "###");
        register(MaterialPrefix.toolHeadHammer, "###", "###", "#.#", "###", "###");
        register(MaterialPrefix.stick, "#", "#", "#", "#", "#");
        register(MaterialPrefix.toolHeadRawChisel, "###", ".#.", ".#.", ".#.", ".#.");
        register(MaterialPrefix.toolHeadFile, "###", "###", "###", ".#.", ".#.");
        register(MaterialPrefix.toolHeadRawSword, ".#.", "###", "###", "###", "###");
        register(MaterialPrefix.toolHeadRawHoe, ".##", "###");
        register(MaterialPrefix.toolHeadRawArrow, ".#.", ".#.", "###");
        register(MaterialPrefix.toolHeadRawAxe, "###", "###", "#..");
        register(MaterialPrefix.chunkGt, "##", "##");
        register(MaterialPrefix.ring, "###", "#.#", "###");
        register(MaterialPrefix.plateTiny, "###", "###", "###");
        register(MaterialPrefix.bolt, "#", "#");
        register(MaterialPrefix.toolHeadRawShovel, ".#.", "###", "###", "###");
        register(MaterialPrefix.toolHeadRawSpade, "###", "###", "###", "#.#");
        register(MaterialPrefix.toolHeadRawUniversalSpade, ".#.", "###", "##.", "###");
        register(MaterialPrefix.toolHeadScrewdriver, "#", "#", "#", "#");

        register(MaterialPrefix.toolHeadRawPickaxe, ".#", "#.", "#.", "#.", ".#");
        register(MaterialPrefix.toolHeadRawSaw, "##", "##", "##", "##", "##");
        register(MaterialPrefix.toolHeadRawSense, "##", "##", "##", "##", ".#");

        // Record every non-4-connected shape (e.g. stickLong, toolHeadRawPickaxe) with its
        // orthogonal halo so plan() can extract unambiguous 4-separated non-4-connected cavities
        // without hardcoding shape names.
        for (Map.Entry<Integer, Recipe> entry : MOLD_RECIPES.entrySet()) {
            int mask = entry.getKey();
            if (mask != 0 && extractComponent(mask, Integer.lowestOneBit(mask)) != mask) {
                NON4_SHAPES.add(new Non4Shape(mask, orthHalo(mask), entry.getValue()));
            }
        }
    }

    private static void register(MaterialPrefix prefix, String... rows) {
        Recipe recipe = item(prefix);
        int oriented = parseShape(rows);
        for (int rot = 0; rot < 4; rot++) {
            putAllTranslations(oriented, recipe);
            putAllTranslations(mirrorCols(oriented), recipe);
            oriented = rotate90(oriented);
        }
    }

    private static int parseShape(String... rows) {
        int mask = 0;
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                if (row.charAt(c) == '#') {
                    mask |= 1 << (r * 5 + c);
                }
            }
        }
        return mask;
    }

    private static void putAllTranslations(int mask, Recipe recipe) {
        int minR = 5, maxR = -1, minC = 5, maxC = -1;
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
                if ((mask & (1 << (r * 5 + c))) != 0) {
                    if (r < minR) minR = r;
                    if (r > maxR) maxR = r;
                    if (c < minC) minC = c;
                    if (c > maxC) maxC = c;
                }
            }
        }
        int normalized = mask >>> (minR * 5 + minC);
        int maxDr = 4 - (maxR - minR);
        int maxDc = 4 - (maxC - minC);
        for (int dr = 0; dr <= maxDr; dr++) {
            for (int dc = 0; dc <= maxDc; dc++) {
                MOLD_RECIPES.put(normalized << (dr * 5 + dc), recipe);
            }
        }
    }

    private static int rotate90(int mask) {
        int out = 0;
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
                if ((mask & (1 << (r * 5 + c))) != 0) {
                    out |= 1 << (c * 5 + (4 - r));
                }
            }
        }
        return out;
    }

    private static int mirrorCols(int mask) {
        int out = 0;
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
                if ((mask & (1 << (r * 5 + c))) != 0) {
                    out |= 1 << (r * 5 + (4 - c));
                }
            }
        }
        return out;
    }
}

package gregtech.content.worldgen.dungeon;

import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.WorldgenHeights;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;

/**
 * The dungeon's gate and layout, ported from GT6's {@code WorldgenDungeonGT}
 * ({@code gregapi/worldgen/dungeon/WorldgenDungeonGT.java}, registered as
 * {@code new WorldgenDungeonGT("overworld.structure.dungeon.large", T, 100, 3, 7, 20, 20, 6, T, F, F, T, T, T, T, T,
 * GEN_OVERWORLD, …)} in {@code Loader_Worldgen}).
 *
 * <table>
 *   <caption>GT6's registration values, kept as constants here</caption>
 *   <tr><td>probability</td><td>100 — one anchor per 100 chunks</td></tr>
 *   <tr><td>min/max size</td><td>3..7 cells per side</td></tr>
 *   <tr><td>min/max Y</td><td>20..20 (the dungeon sits 20 blocks above bedrock)</td></tr>
 *   <tr><td>room chance</td><td>6</td></tr>
 *   <tr><td>important rooms</td><td>2 (one barracks, one entrance)</td></tr>
 * </table>
 *
 * <p><b>Port difference:</b> GT6's world generator called this once per chunk and let that single call write
 * the whole dungeon (up to 9×9 chunks) after force-loading the neighbours. Modern world generation
 * forbids writing outside the chunk being decorated, so the port instead generates the dungeon
 * <em>cell by cell</em>: every chunk of the grid rebuilds the same layout from a seed derived from the
 * grid anchor and builds only its own cell. The gate, the layout algorithm and the cell contents are
 * GT6's; only the random stream is split — GT6 shared one {@code Random} across the whole dungeon, the
 * port derives a stable per-cell stream from the anchor seed. {@link #plan} is the single place that
 * rebuilds the dungeon-wide values from the seed, so the structure that declares the dungeon
 * ({@code GTDungeonStructure}) and the generator that fills each cell cannot disagree.</p>
 */
public final class GTDungeonLayout {

    /** GT6's registration values ({@code Loader_Worldgen}). */
    public static final int PROBABILITY = DungeonLayoutRules.PROBABILITY;

    public static final int MIN_SIZE = DungeonLayoutRules.MIN_SIZE, MAX_SIZE = DungeonLayoutRules.MAX_SIZE;
    public static final int MIN_Y = DungeonLayoutRules.MIN_Y, MAX_Y = DungeonLayoutRules.MAX_Y;
    public static final int ROOM_CHANCE = DungeonLayoutRules.ROOM_CHANCE;
    /** GT6: {@code ROOM_ID_COUNT = 1}, {@code IMPORTANT_ROOM_COUNT = 2}. */
    public static final int ROOM_ID_COUNT = DungeonLayoutRules.ROOM_ID_COUNT,
            IMPORTANT_ROOM_COUNT = DungeonLayoutRules.IMPORTANT_ROOM_COUNT;
    /** GT6's grid period: {@code mMaxSize + 4}. */
    public static final int GRID_PERIOD = DungeonLayoutRules.GRID_PERIOD;
    /** GT6's anchor alignment: {@code (mMaxSize + 4) / 2}. */
    public static final int ANCHOR_OFFSET = DungeonLayoutRules.ANCHOR_OFFSET;
    /** GT6's spawn protection: {@code 256 + mMaxSize * 16}. */
    public static final int SPAWN_CLEARANCE = DungeonLayoutRules.SPAWN_CLEARANCE;
    /** The widest layout is {@code 2 + MAX_SIZE} cells, i.e. {@code MAX_LAYOUT_HALF} cells per side. */
    public static final int MAX_LAYOUT_HALF = DungeonLayoutRules.MAX_LAYOUT_HALF;

    /** GT6's layout markers. */
    public static final byte EMPTY = DungeonLayoutRules.EMPTY,
            CORRIDOR = DungeonLayoutRules.CORRIDOR,
            BARRACKS = DungeonLayoutRules.BARRACKS,
            ENTRANCE = DungeonLayoutRules.ENTRANCE;

    private GTDungeonLayout() {}

    /**
     * The anchor chunk of the dungeon grid that could contain this chunk, or null when no anchor is
     * close enough. GT6 generates the dungeon from the chunk that satisfies
     * {@code abs(chunkX) % 11 == 5} (and the same for Z); every other chunk of the grid is reached by
     * that one call. The port lets each cell rebuild the same dungeon, so this looks up the lattice
     * point whose grid may cover the given chunk.
     */
    public static DungeonLayoutRules.Settings settings() {
        return new DungeonLayoutRules.Settings(
                gregtech.GregTechConfig.Number.DUNGEON_MIN_SIZE.value(),
                gregtech.GregTechConfig.Number.DUNGEON_MAX_SIZE.value(),
                gregtech.GregTechConfig.Number.DUNGEON_MIN_Y.value(),
                gregtech.GregTechConfig.Number.DUNGEON_MAX_Y.value(),
                gregtech.GregTechConfig.Number.DUNGEON_ROOM_CHANCE.value());
    }

    public static ChunkPos anchorFor(int chunkX, int chunkZ) {
        int ax = nearestAnchor(chunkX), az = nearestAnchor(chunkZ);
        if (ax == Integer.MIN_VALUE || az == Integer.MIN_VALUE) return null;
        return new ChunkPos(ax, az);
    }

    /**
     * The lattice point of one axis, or {@link Integer#MIN_VALUE} when the given chunk is further than
     * half a layout away from it. The anchors are the coordinates whose absolute value is
     * {@code ANCHOR_OFFSET} modulo {@link #GRID_PERIOD}.
     */
    private static int nearestAnchor(int chunk) {
        return DungeonLayoutRules.nearestAnchor(chunk, settings());
    }

    /**
     * GT6's anchor test on one axis ({@code WorldgenDungeonGT}):
     * {@code Math.abs(chunk) % GRID_PERIOD == ANCHOR_OFFSET}, i.e. {@code 5, 16, 27, ...} and
     * {@code -5, -16, -27, ...}. This is the very rule {@link #anchorFor} snaps a chunk to; the structure
     * placement ({@code gregtech.content.worldgen.GTDungeonPlacement}) declares exactly these chunks
     * as its structure chunks, so {@code /locate structure gt6ce:gt_dungeon} answers with the same
     * anchors the feature builds a dungeon from. Public because it is that shared rule.
     */
    public static boolean isAnchor(int chunk) {
        return DungeonLayoutRules.isAnchor(chunk, settings());
    }

    /** The grid region of one axis, in vanilla's own {@code floorDiv} sense (region {@code 0} starts at 0). */
    public static int regionOf(int chunk) {
        return DungeonLayoutRules.regionOf(chunk, settings());
    }

    /**
     * The anchor {@link #isAnchor} accepts inside the given grid region. Chunk 0 lies on the border of
     * the regions {@code -1} and {@code 0}; the positive side keeps GT6's {@code ANCHOR_OFFSET} offset
     * (region {@code 0} holds 5, region {@code 1} holds 16) and the negative side its mirror
     * ({@code GRID_PERIOD - ANCHOR_OFFSET}, so region {@code -1} holds -5), which is what
     * {@code abs(chunk) % GRID_PERIOD} means.
     */
    public static int anchorOfRegion(int region) {
        return DungeonLayoutRules.anchorOfRegion(region, settings());
    }

    /** The seed the whole dungeon hangs off: the world seed plus the anchor position. */
    public static long seedFor(WorldGenLevel level, ChunkPos anchor) {
        return seedFor(level.getSeed(), anchor);
    }

    /**
     * The same seed from a raw world seed. The structure's side needs it without a level -
     * {@code Structure.GenerationContext} hands out the world seed, and
     * {@code GTDungeonStructure.findGenerationPoint} rolls GT6's one-in-a-hundred gate with it so the
     * structure exists exactly where the cell generator builds a dungeon.
     */
    public static long seedFor(long worldSeed, ChunkPos anchor) {
        return DungeonLayoutRules.seed(worldSeed, anchor.x, anchor.z);
    }

    /**
     * The one-in-a-hundred roll's bound. {@link #passesProbability} and {@link #plan} both read it, so
     * the structure gate and the generator's random stream cannot disagree about the roll.
     */
    public static int probability() {
        return gregtech.GregTechConfig.Number.DUNGEON_PROBABILITY.value();
    }

    /** GT6's {@code aRandom.nextInt(mProbability) != 0} gate, evaluated once per anchor. */
    public static boolean passesProbability(long dungeonSeed) {
        return RandomSource.create(dungeonSeed).nextInt(probability()) == 0;
    }

    /**
     * Every per-dungeon value the generator needs, rebuilt from the dungeon seed in GT6's own draw
     * order: the probability roll, Y offset, colour, the two rocks, then the layout. The structure
     * uses this to size its pieces; each cell piece uses it to rebuild the same values when it is
     * placed, so no dungeon-wide state has to travel through NBT.
     */
    public record Plan(int offsetY, int color, StoneType[] rocks, byte[][] cells) {}

    public static Plan plan(long dungeonSeed) {
        RandomSource random = RandomSource.create(dungeonSeed);
        random.nextInt(probability());
        int offsetY = offsetY(random);
        int color = random.nextInt(16);
        StoneType[] rocks = rocks(random);
        byte[][] cells = layout(random);
        return new Plan(offsetY, color, rocks, cells);
    }

    /** GT6's anchor-based spawn clearance ({@code WorldgenDungeonGT}). */
    public static boolean passesAnchorClearance(ChunkPos anchor) {
        int minX = anchor.getMinBlockX(), minZ = anchor.getMinBlockZ();
        return DungeonLayoutRules.clearance(minX, minZ, settings());
    }

    /** GT6's {@code mMinY + aRandom.nextInt(Math.max(1, mMaxY - mMinY))}. */
    public static int offsetY(RandomSource random) {
        return DungeonLayoutRules.offsetY(random::nextInt, settings());
    }

    /** The dungeon's Y level in the 1.18+ world (see {@code WorldgenHeights#legacyHeight}). */
    public static int y(WorldGenLevel level, int offsetY) {
        return y(
                level.getMinBuildHeight(),
                level.getMaxBuildHeight(),
                level.getLevel().dimension().location().toString(),
                offsetY);
    }

    public static int y(int minBuildHeight, int maxBuildHeight, String dimension, int offsetY) {
        return Math.max(
                minBuildHeight + 5, Math.min(maxBuildHeight - 32, WorldgenHeights.legacyHeight(dimension, offsetY)));
    }

    /** The two rock types GT6 rolls for the dungeon ({@code BlocksGT.stones[rnd]}). */
    public static StoneType[] rocks(RandomSource random) {
        StoneType[] all = StoneType.values();
        return new StoneType[] {all[random.nextInt(all.length)], all[random.nextInt(all.length)]};
    }

    /** The size of the layout in cells, exactly GT6's {@code 2 + mMinSize + rnd(1 + mMaxSize - mMinSize)}. */
    public static int size(RandomSource random) {
        return DungeonLayoutRules.size(random::nextInt, settings());
    }

    /**
     * GT6's layout algorithm ({@code WorldgenDungeonGT}): pick two "important" cells
     * ({@code -1} barracks, {@code -2} entrance), scatter up to {@link #ROOM_ID_COUNT} normal rooms,
     * carve a path from every occupied cell towards the centre, and then run GT6's two cleanup passes
     * that remove corridors which would not connect anything.
     *
     * <p>Values: {@code 0} = no dungeon, positive = a room (GT6's room id), {@link #CORRIDOR} = corridor,
     * {@link #BARRACKS} / {@link #ENTRANCE} = the important rooms. The returned array is indexed
     * {@code [i][j]} with {@code i} along X and {@code j} along Z.</p>
     */
    public static byte[][] layout(RandomSource random) {
        return DungeonLayoutRules.layout(random::nextInt, settings());
    }

    /** One of GT6's two cleanup passes over the corridor cells. */

    /** GT6's per-cell connection count: how many of the four horizontal neighbours are dungeon cells. */
    public static int connectionCount(byte[][] cells, int i, int j) {
        return DungeonLayoutRules.connectionCount(cells, i, j);
    }

    // Mob-farm outer platforms can occupy the layout's empty border cells. Outside the
    // layout is empty space, not a fifth neighbour or an index into another dungeon.

    /** Every cell of a layout, in GT6's own iteration order (row-major over i then j). */
    public static List<int[]> cells(byte[][] cells) {
        return DungeonLayoutRules.cells(cells);
    }

    /** Position-seeded stream matching GT6's {@code RNGSUS}, kept free of block static initializers. */
    public static RandomSource wandering(long seed, int x, int y, int z) {
        return RandomSource.create(
                seed ^ ((long) x * 341873128712L) ^ ((long) z * 132897987541L) ^ (long) y * 42317861L ^ 0x5DEECE66DL);
    }
}

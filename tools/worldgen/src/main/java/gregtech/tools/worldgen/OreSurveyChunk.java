package gregtech.tools.worldgen;

import static gregtech.tools.worldgen.WorldgenSampler.BOTTOM;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.BedrockDepositLayout;
import gregtech.content.worldgen.BedrockIndicatorPlanner;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.SmallOre;
import gregtech.content.worldgen.OrePlacementSink;
import gregtech.content.worldgen.OreVeinLayout.Body;
import gregtech.content.worldgen.RockPocketLayout;
import gregtech.content.worldgen.SpecialOreDeposits;
import gregtech.content.worldgen.SurfaceIndicatorSettings;
import gregtech.content.worldgen.VeinIndicatorPlanner;
import gregtech.content.worldgen.WorldgenRandom;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntUnaryOperator;

/** One synthetic Overworld column of vanilla stone/deepslate, reused for each chunk in the survey. */
final class OreSurveyChunk implements BedrockDepositLayout.VeinSink {
    static final String DIMENSION = OreVeinDeclaration.OVERWORLD;
    static final byte NORMAL = 1, POOR = 2, SEAM = 3, BEDROCK = 4, BEDROCK_SMALL = 5;
    static final byte ROCK_VANILLA = 0, ROCK_VEIN_ORE = 1, ROCK_VEIN_HALO = 2, ROCK_POCKET = 3;

    static final class MarkerTotals {
        long veinIndicators;
        long veinHostPebbles;
        long rockPocketPebbles;
        long bedrockFlowers;
        long bedrockRawPebbles;
    }

    static final class RockVolumeTotals {
        long vanillaBase;
        long veinOre;
        long veinHalo;
        long purePocket;
        final Map<String, long[]> byRock = new TreeMap<>();

        void record(byte kind, String rock) {
            switch (kind) {
                case ROCK_VANILLA -> vanillaBase++;
                case ROCK_VEIN_ORE -> {
                    veinOre++;
                    if (rock != null) byRock.computeIfAbsent(rock, k -> new long[3])[0]++;
                }
                case ROCK_VEIN_HALO -> {
                    veinHalo++;
                    if (rock != null) byRock.computeIfAbsent(rock, k -> new long[3])[1]++;
                }
                case ROCK_POCKET -> {
                    purePocket++;
                    if (rock != null) byRock.computeIfAbsent(rock, k -> new long[3])[2]++;
                }
                default -> throw new IllegalArgumentException("Unknown rock kind: " + kind);
            }
        }

        long total() {
            return vanillaBase + veinOre + veinHalo + purePocket;
        }
    }

    private final long seed;
    private final int top;
    private final int height;
    private final long bedrockSeed;
    private final SpecialOreDeposits.ColtanCenter coltan;
    private final SurfaceIndicatorSettings indicators;
    final GTMaterial[] minerals;
    final byte[] forms;
    private final byte[] rockKind;
    private final String[] rockName;
    private final long[] oreColumns = new long[4];
    private final long[] hostColumns = new long[4];
    private final long[] rockColumns = new long[4];
    private GTMaterial bedrockMaterial;

    OreSurveyChunk(long seed, int top) {
        this.seed = seed;
        this.top = top;
        indicators = SurfaceIndicatorSettings.DEFAULTS;
        height = top - BOTTOM + 1;
        minerals = new GTMaterial[256 * height];
        forms = new byte[minerals.length];
        rockKind = new byte[minerals.length];
        rockName = new String[minerals.length];
        bedrockSeed = BedrockDepositLayout.dimensionSeed(seed, DIMENSION);
        coltan = SpecialOreDeposits.coltanCenter(seed);
    }

    void generate(
            int chunkX,
            int chunkZ,
            List<Body> veins,
            List<RockPocketLayout.Body> pockets,
            List<SmallOre> smallOres,
            List<BedrockOre> bedrock,
            MarkerTotals markers,
            RockVolumeTotals volumes) {
        Arrays.fill(minerals, null);
        Arrays.fill(rockKind, ROCK_VANILLA);
        Arrays.fill(rockName, null);
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;

        for (var body : veins) {
            int placedFlags = vein(body, minX, minZ);
            boolean placedOre = (placedFlags & 1) != 0;
            boolean placedHost = (placedFlags & 2) != 0;
            if (!placedOre && !placedHost) continue;
            var planner = new VeinIndicatorPlanner(body, indicators);
            if (placedOre && indicators.effectiveVeinDensity() > 0) {
                int oreNeighborRadius = body.isLayer() ? 0 : 1;
                markers.veinIndicators += planner.placeInChunk(
                        chunkX,
                        chunkZ,
                        marker -> hasColumnNear(oreColumns, marker.x(), marker.z(), oreNeighborRadius)
                                && indicators.allowsVeinMarkerAt(
                                        top,
                                        body.minY(),
                                        body.maxY(),
                                        body.center().scale()));
            }
            if (placedHost && body.isIntrusive() && indicators.effectiveLayerDensity() > 0) {
                markers.veinHostPebbles += planner.placeHostPebblesInChunk(
                        chunkX,
                        chunkZ,
                        pebble -> hasColumnNear(hostColumns, pebble.x(), pebble.z(), 1)
                                && indicators.allowsLayerPebbleAt(top, body.haloMinY(), body.haloMaxY()));
            }
        }

        for (var pocket : pockets) {
            if (!pocket(pocket, minX, minZ)) continue;
            if (indicators.allowsLayerPebbleAt(top, pocket.minY(), pocket.maxY())) {
                for (var pebble : pocket.surfacePebbles(indicators)) {
                    if ((pebble.x() >> 4) == chunkX
                            && (pebble.z() >> 4) == chunkZ
                            && hasColumnNear(rockColumns, pebble.x(), pebble.z(), 1)) {
                        markers.rockPocketPebbles++;
                    }
                }
            }
        }

        // Record stone volume occupancy across [BOTTOM + 1 .. top] (above bedrock floor).
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int base = (dx * 16 + dz) * height;
                for (int y = BOTTOM + 1; y <= top; y++) {
                    int pos = base + (y - BOTTOM);
                    volumes.record(rockKind[pos], rockName[pos]);
                }
            }
        }

        var terrain = new HeightRange(BOTTOM + 1, top);
        OrePlacementSink sink = (x, y, z, material, small) -> scatter(x, y, z, material, small ? POOR : NORMAL);
        for (var ore : smallOres) ore.scatter(seed, DIMENSION, minX, minZ, terrain, sink);
        long fieldSeed = SpecialOreDeposits.coltanFieldSeed(seed, minX, minZ);
        if ((coltan.x() & ~15) == minX && (coltan.z() & ~15) == minZ)
            basalVein(
                    minX,
                    minZ,
                    OreMaterials.Coltan,
                    WorldgenRandom.of(SpecialOreDeposits.coltanCoreSeed(fieldSeed))::nextInt);
        SpecialOreDeposits.scatterColtan(fieldSeed, coltan, minX, minZ, terrain, sink);
        for (int cx = chunkX - 1; cx <= chunkX + 1; cx++) {
            for (int cz = chunkZ - 1; cz <= chunkZ + 1; cz++) {
                boolean local = cx == chunkX && cz == chunkZ;
                for (var ore : bedrock) {
                    if (!BedrockDepositLayout.hits(bedrockSeed, cx, cz, ore.name(), ore.chance(), 100)) continue;
                    long depositSeed = BedrockDepositLayout.depositSeed(bedrockSeed, cx, cz, ore.name());
                    if (local) {
                        basalVein(minX, minZ, ore.material(), WorldgenRandom.of(depositSeed)::nextInt);
                    }
                    boolean hasFlower = ore.flowerId() != null;
                    new BedrockIndicatorPlanner(cx, cz, BedrockDepositLayout.indicatorSeed(depositSeed), indicators)
                            .placeInChunk(chunkX, chunkZ, marker -> {
                                if (hasFlower && marker.preferFlower()) markers.bedrockFlowers++;
                                else markers.bedrockRawPebbles++;
                                return true;
                            });
                }
            }
        }
    }

    private int vein(Body body, int minX, int minZ) {
        Arrays.fill(oreColumns, 0L);
        Arrays.fill(hostColumns, 0L);
        boolean intrusive = body.isIntrusive();
        String host = intrusive ? body.intrusionHost() : null;
        int loY = Math.max(BOTTOM + 1, intrusive ? body.haloMinY() : body.minY());
        int hiY = Math.min(top, intrusive ? body.haloMaxY() : body.maxY());
        if (loY > hiY) return 0;
        int loX = Math.max(minX, body.minBlockX());
        int hiX = Math.min(minX + 15, body.maxBlockX());
        int loZ = Math.max(minZ, body.minBlockZ());
        int hiZ = Math.min(minZ + 15, body.maxBlockZ());
        boolean placedOre = false;
        boolean placedHost = false;
        for (int x = loX; x <= hiX; x++) {
            for (int z = loZ; z <= hiZ; z++) {
                var column = body.column(x, z);
                if (!intrusive && column == null) continue;
                int position = index(x, loY, z);
                for (int y = loY; y <= hiY; y++, position++) {
                    var ore = column != null ? column.sample(y) : null;
                    if (ore != null) {
                        var material = column.material(y, ore);
                        boolean existingSameOre = !body.isLayer()
                                && minerals[position] == material
                                && forms[position] != BEDROCK
                                && forms[position] != BEDROCK_SMALL
                                && (ore.small() || forms[position] != POOR);
                        if (existingSameOre) {
                            placedOre = true;
                            markColumn(oreColumns, x, z);
                            if (intrusive) {
                                placedHost = true;
                                markColumn(hostColumns, x, z);
                            }
                            continue;
                        }
                        boolean naturalTarget = rockKind[position] == ROCK_VANILLA;
                        boolean compatibleHost = !intrusive
                                || naturalTarget
                                || ((rockKind[position] == ROCK_VEIN_HALO || rockKind[position] == ROCK_VEIN_ORE)
                                        && host.equals(rockName[position]));
                        boolean allowedTarget = body.isLayer() ? naturalTarget : compatibleHost;
                        if (allowedTarget
                                && (minerals[position] == null
                                        || (!ore.small()
                                                && minerals[position] == material
                                                && forms[position] == POOR))) {
                            byte form = ore.small()
                                    ? POOR
                                    : SpecialOreDefinitions.overworldRockOreBlockId(material.getName()) != null
                                            ? SEAM
                                            : NORMAL;
                            put(position, material, form);
                            rockKind[position] = ROCK_VEIN_ORE;
                            rockName[position] = host;
                            placedOre = true;
                            markColumn(oreColumns, x, z);
                            if (intrusive) {
                                placedHost = true;
                                markColumn(hostColumns, x, z);
                            }
                        }
                        continue;
                    }
                    if (intrusive && body.containsIntrusion(x, y, z)) {
                        if (rockKind[position] == ROCK_VEIN_HALO && host.equals(rockName[position])) {
                            placedHost = true;
                            markColumn(hostColumns, x, z);
                        } else if (rockKind[position] == ROCK_VANILLA && minerals[position] == null) {
                            rockKind[position] = ROCK_VEIN_HALO;
                            rockName[position] = host;
                            placedHost = true;
                            markColumn(hostColumns, x, z);
                        }
                    }
                }
            }
        }
        return (placedOre ? 1 : 0) | (placedHost ? 2 : 0);
    }

    private boolean pocket(RockPocketLayout.Body body, int minX, int minZ) {
        Arrays.fill(rockColumns, 0L);
        var center = body.center();
        int loY = Math.max(BOTTOM + 1, body.minY());
        int hiY = Math.min(top, body.maxY());
        if (loY > hiY) return false;
        String stone = center.spec().materialName();
        int loX = Math.max(minX, body.minBlockX());
        int hiX = Math.min(minX + 15, body.maxBlockX());
        int loZ = Math.max(minZ, body.minBlockZ());
        int hiZ = Math.min(minZ + 15, body.maxBlockZ());
        boolean hasRock = false;
        for (int x = loX; x <= hiX; x++) {
            for (int z = loZ; z <= hiZ; z++) {
                int position = index(x, loY, z);
                for (int y = loY; y <= hiY; y++, position++) {
                    if (!body.contains(x, y, z)) continue;
                    // Pure rock pockets only replace untouched vanilla base rock — never veins or halos.
                    if ((rockKind[position] == ROCK_POCKET || rockKind[position] == ROCK_VEIN_HALO)
                            && stone.equals(rockName[position])) {
                        hasRock = true;
                        markColumn(rockColumns, x, z);
                    } else if (rockKind[position] == ROCK_VANILLA && minerals[position] == null) {
                        rockKind[position] = ROCK_POCKET;
                        rockName[position] = stone;
                        hasRock = true;
                        markColumn(rockColumns, x, z);
                    }
                }
            }
        }
        return hasRock;
    }

    private static void markColumn(long[] bits, int worldX, int worldZ) {
        int idx = ((worldX & 15) << 4) | (worldZ & 15);
        bits[idx >>> 6] |= 1L << (idx & 63);
    }

    private static boolean hasColumnNear(long[] bits, int worldX, int worldZ, int radius) {
        int lx = worldX & 15;
        int lz = worldZ & 15;
        if (hasColumn(bits, lx, lz)) return true;
        if (radius <= 0) return false;
        return (lx > 0 && hasColumn(bits, lx - 1, lz))
                || (lx < 15 && hasColumn(bits, lx + 1, lz))
                || (lz > 0 && hasColumn(bits, lx, lz - 1))
                || (lz < 15 && hasColumn(bits, lx, lz + 1));
    }

    private static boolean hasColumn(long[] bits, int localX, int localZ) {
        int idx = (localX << 4) | localZ;
        return (bits[idx >>> 6] & (1L << (idx & 63))) != 0L;
    }

    private void basalVein(int minX, int minZ, GTMaterial material, IntUnaryOperator random) {
        bedrockMaterial = material.resolve();
        BedrockDepositLayout.carve(minX, minZ, BOTTOM, Math.min(63, top + 1), true, random, this);
    }

    @Override
    public boolean isBedrockFloor(int x, int y, int z) {
        return y == BOTTOM;
    }

    @Override
    public void prepareDrillPad(int x, int y, int z) {}

    @Override
    public void prepareStone(int x, int y, int z) {}

    @Override
    public boolean bedrock(int x, int y, int z, boolean small) {
        int position = index(x, y, z);
        if (minerals[position] != null)
            return !small && minerals[position] == bedrockMaterial && forms[position] == BEDROCK;
        put(position, bedrockMaterial, small ? BEDROCK_SMALL : BEDROCK);
        return true;
    }

    @Override
    public boolean ore(int x, int y, int z, boolean small) {
        return y <= top && scatter(x, y, z, bedrockMaterial, small ? POOR : NORMAL);
    }

    private boolean scatter(int x, int y, int z, GTMaterial material, byte form) {
        int position = index(x, y, z);
        if (minerals[position] != null) return false;
        put(position, material, form);
        return true;
    }

    private void put(int position, GTMaterial material, byte form) {
        minerals[position] = material.resolve();
        forms[position] = form;
    }

    private int index(int x, int y, int z) {
        return ((x & 15) * 16 + (z & 15)) * height + y - BOTTOM;
    }
}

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
            vein(body, minX, minZ);
            var planner = new VeinIndicatorPlanner(body, indicators);
            markers.veinIndicators += planner.placeInChunk(
                    chunkX,
                    chunkZ,
                    marker -> indicators.allowsVeinMarkerAt(
                            top, body.minY(), body.maxY(), body.center().scale()));
            markers.veinHostPebbles += planner.placeHostPebblesInChunk(
                    chunkX, chunkZ, pebble -> indicators.allowsLayerPebbleAt(top, body.haloMinY(), body.haloMaxY()));
        }

        for (var pocket : pockets) {
            pocket(pocket, minX, minZ);
            if (indicators.allowsLayerPebbleAt(top, pocket.minY(), pocket.maxY())) {
                for (var pebble : pocket.surfacePebbles(indicators)) {
                    if ((pebble.x() >> 4) == chunkX && (pebble.z() >> 4) == chunkZ) {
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

    private boolean vein(Body body, int minX, int minZ) {
        boolean intrusive = body.isIntrusive();
        String host = intrusive ? body.intrusionHost() : null;
        int loY = Math.max(BOTTOM + 1, intrusive ? body.haloMinY() : body.minY());
        int hiY = Math.min(top, intrusive ? body.haloMaxY() : body.maxY());
        if (loY > hiY) return false;
        int loX = Math.max(minX, body.minBlockX());
        int hiX = Math.min(minX + 15, body.maxBlockX());
        int loZ = Math.max(minZ, body.minBlockZ());
        int hiZ = Math.min(minZ + 15, body.maxBlockZ());
        boolean placed = false;
        for (int x = loX; x <= hiX; x++) {
            for (int z = loZ; z <= hiZ; z++) {
                var column = body.column(x, z);
                if (!intrusive && column == null) continue;
                int position = index(x, loY, z);
                for (int y = loY; y <= hiY; y++, position++) {
                    var ore = column != null ? column.sample(y) : null;
                    if (ore != null) {
                        var material = column.material(y, ore);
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
                            placed = true;
                        }
                        continue;
                    }
                    if (intrusive
                            && rockKind[position] == ROCK_VANILLA
                            && minerals[position] == null
                            && body.containsIntrusion(x, y, z)) {
                        rockKind[position] = ROCK_VEIN_HALO;
                        rockName[position] = host;
                    }
                }
            }
        }
        return placed;
    }

    private boolean pocket(RockPocketLayout.Body body, int minX, int minZ) {
        var center = body.center();
        int loY = Math.max(BOTTOM + 1, body.minY());
        int hiY = Math.min(top, body.maxY());
        if (loY > hiY) return false;
        String stone = center.spec().materialName();
        int loX = Math.max(minX, body.minBlockX());
        int hiX = Math.min(minX + 15, body.maxBlockX());
        int loZ = Math.max(minZ, body.minBlockZ());
        int hiZ = Math.min(minZ + 15, body.maxBlockZ());
        boolean placed = false;
        for (int x = loX; x <= hiX; x++) {
            for (int z = loZ; z <= hiZ; z++) {
                int position = index(x, loY, z);
                for (int y = loY; y <= hiY; y++, position++) {
                    // Pure rock pockets only replace untouched vanilla base rock — never veins or halos.
                    if (rockKind[position] == ROCK_VANILLA && minerals[position] == null && body.contains(x, y, z)) {
                        rockKind[position] = ROCK_POCKET;
                        rockName[position] = stone;
                        placed = true;
                    }
                }
            }
        }
        return placed;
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

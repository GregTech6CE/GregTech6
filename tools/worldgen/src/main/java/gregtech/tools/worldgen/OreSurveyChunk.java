package gregtech.tools.worldgen;

import static gregtech.tools.worldgen.WorldgenSampler.BOTTOM;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.BedrockDepositLayout;
import gregtech.content.worldgen.BedrockIndicatorPlanner;
import gregtech.content.worldgen.BoundaryGemOres;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.SmallOre;
import gregtech.content.worldgen.OrePlacementSink;
import gregtech.content.worldgen.OreVeinLayout.Body;
import gregtech.content.worldgen.SpecialOreDeposits;
import gregtech.content.worldgen.StoneLayerField;
import gregtech.content.worldgen.StratumOreSampler;
import gregtech.content.worldgen.SurfaceIndicatorSettings;
import gregtech.content.worldgen.SurfaceRockColumn;
import gregtech.content.worldgen.VeinIndicatorPlanner;
import gregtech.content.worldgen.WorldgenRandom;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** One synthetic Overworld column of rock, reused for each chunk in the survey. */
final class OreSurveyChunk implements StratumOreSampler.OreSink, BedrockDepositLayout.VeinSink {
    static final String DIMENSION = OreVeinDeclaration.OVERWORLD;
    static final byte NORMAL = 1, POOR = 2, SEAM = 3, BEDROCK = 4, BEDROCK_SMALL = 5;

    static final class MarkerTotals {
        long stratumRocks;
        long stratumIndicators;
        long veinIndicators;
        long bedrockFlowers;
        long bedrockRawPebbles;
    }

    private final long seed;
    private final int top;
    private final int height;
    private final long bedrockSeed;
    private final SpecialOreDeposits.ColtanCenter coltan;
    private final StoneLayerField.Contacts contacts = new StoneLayerField.Contacts();
    private final SurfaceRockColumn surfaceColumn = new SurfaceRockColumn();
    private final GTMaterial[] seamMaterials;
    private final String[] surfaceMaterials;
    private final SurfaceIndicatorSettings indicators;
    final GTMaterial[] minerals;
    final byte[] forms;
    private int cursor;
    private int currentLayer;
    private GTMaterial bedrockMaterial;

    OreSurveyChunk(long seed, int top, GTMaterial[] seamMaterials) {
        this.seed = seed;
        this.top = top;
        this.seamMaterials = seamMaterials;
        var layers = StoneLayerField.layers();
        surfaceMaterials = new String[layers.size()];
        for (int i = 0; i < layers.size(); i++)
            surfaceMaterials[i] = layers.get(i).surfaceMaterial();
        indicators = SurfaceIndicatorSettings.DEFAULTS;
        height = top - BOTTOM + 1;
        minerals = new GTMaterial[256 * height];
        forms = new byte[minerals.length];
        bedrockSeed = BedrockDepositLayout.dimensionSeed(seed, DIMENSION);
        coltan = SpecialOreDeposits.coltanCenter(seed);
    }

    void generate(
            int chunkX,
            int chunkZ,
            StoneLayerField.Samples field,
            WorldgenSurvey.LayerVolumes layerVolumes,
            List<Body> veins,
            List<SmallOre> smallOres,
            List<BedrockOre> bedrock,
            MarkerTotals markers) {
        Arrays.fill(minerals, null);
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        strata(field, minX, minZ, layerVolumes, markers);
        for (var body : veins) {
            if (vein(body, minX, minZ)) {
                markers.veinIndicators += new VeinIndicatorPlanner(body, indicators)
                        .placeInChunk(
                                chunkX, chunkZ, marker -> indicators.allowsVeinMarkerAt(top, body.minY(), body.maxY()));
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

    private void strata(
            StoneLayerField.Samples field,
            int minX,
            int minZ,
            WorldgenSurvey.LayerVolumes volumes,
            MarkerTotals markers) {
        for (int dx = 0; dx < 16; dx++) {
            int x = minX + dx;
            for (int dz = 0; dz < 16; dz++) {
                int z = minZ + dz;
                long columnSeed = WorldgenRandom.at(seed, x, z);
                cursor = index(x, BOTTOM + 1, z);
                surfaceColumn.gap();
                for (int y = BOTTOM + 1; y <= top; y++, cursor++) {
                    int layer = field.layerIndex(x, y, z);
                    currentLayer = layer;
                    field.contacts(x, y, z, contacts);
                    int nearest = contacts.nearest();
                    volumes.record(layer, y, nearest);
                    long positionSeed = WorldgenRandom.atY(columnSeed, y);
                    var ore = StratumOreSampler.sample(layer, y, contacts, positionSeed, this);
                    if (ore != null) {
                        surfaceColumn.replaced(surfaceMaterials[layer]);
                        surfaceColumn.ore(ore.material().getName(), ore.indicators(), y);
                        continue;
                    }
                    surfaceColumn.replaced(surfaceMaterials[layer]);
                    GTMaterial seam = seamMaterials[layer];
                    if (seam != null) {
                        put(cursor, seam, SEAM);
                    } else if (nearest == 1) {
                        var gem = BoundaryGemOres.choose(positionSeed, BoundaryGemOres.CHANCE_DIVISOR);
                        if (gem != null) put(cursor, gem, POOR);
                    }
                }
                var pebble = surfaceColumn.trySample(
                        top + 1, WorldgenRandom.atY(columnSeed, top + 1), indicators, OreSurveyChunk::crushingMaterial);
                if (pebble != null) {
                    if (pebble.indicator()) markers.stratumIndicators++;
                    else markers.stratumRocks++;
                }
            }
        }
    }

    private static String crushingMaterial(String name) {
        var material = GTMaterialRegistry.get(name);
        return material.isValid() ? material.getTargetCrushingMaterial().getName() : name;
    }

    @Override
    public boolean place(StratumOreSampler.Ore ore, boolean small) {
        if (WorldgenSurvey.disabledVanillaOre(ore.blockId())) return false;
        if (ore.blockId().isEmpty()) {
            // Whole-rock ore seams are not natural stone hosts for contact or companion GT ores.
            if (seamMaterials[currentLayer] != null) return false;
            put(cursor, ore.material(), small ? POOR : NORMAL);
        }
        // Explicit non-ore decoration consumes its roll and remains available as stone.
        return true;
    }

    private boolean vein(Body body, int minX, int minZ) {
        var center = body.center();
        int radius = body.radius();
        boolean placed = false;
        for (int x = Math.max(minX, center.x() - radius); x <= Math.min(minX + 15, center.x() + radius); x++) {
            for (int z = Math.max(minZ, center.z() - radius); z <= Math.min(minZ + 15, center.z() + radius); z++) {
                var column = body.column(x, z);
                if (column == null) continue;
                int position = index(x, body.minY(), z);
                for (int y = body.minY(); y <= body.maxY(); y++, position++) {
                    var ore = column.sample(y);
                    if (ore == null) continue;
                    var material = ore.role().material(center.vein()).resolve();
                    if (minerals[position] == null
                            || !ore.small() && minerals[position] == material && forms[position] == POOR) {
                        put(position, material, ore.small() ? POOR : NORMAL);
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
    public void prepareDrillPad(int x, int y, int z) {
        // The synthetic bedrock occupies only the bottom layer.
    }

    @Override
    public void prepareStone(int x, int y, int z) {
        // Unoccupied positions above bedrock already provide a valid host.
    }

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

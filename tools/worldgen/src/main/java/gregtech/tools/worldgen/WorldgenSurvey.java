package gregtech.tools.worldgen;

import static gregtech.tools.worldgen.OreSurveyChunk.DIMENSION;
import static gregtech.tools.worldgen.WorldgenSampler.BOTTOM;
import static gregtech.tools.worldgen.WorldgenSampler.TOP;

import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.BedrockVeinMapping;
import gregtech.content.worldgen.GTOreVeins;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.OreVeinLayout;
import gregtech.content.worldgen.OreVeinLayout.Body;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import gregtech.content.worldgen.OreVeinSettings;
import gregtech.content.worldgen.RockPocketLayout;
import gregtech.content.worldgen.WorldgenDatapackConfig;
import gregtech.engine.material.GTMaterialRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Mineral, vein-envelope and rock-pocket statistics for a synthetic Overworld rock volume. */
public final class WorldgenSurvey {
    private static final OreSourceCatalog.Geology GEOLOGY = OreSourceCatalog.Geology.WITHOUT_VANILLA_ORES;

    private WorldgenSurvey() {}

    public static void main(String[] args) throws IOException {
        if (args.length < 5 || args.length > 6)
            throw new IllegalArgumentException(
                    "Expected: seed report-directory firstChunkX firstChunkZ side [surfaceY]");
        long seed = Long.parseLong(args[0]);
        var area = new Area(
                Integer.parseInt(args[2]),
                Integer.parseInt(args[3]),
                Integer.parseInt(args[4]),
                args.length == 6 ? Integer.parseInt(args[5]) : 143);
        Path directory = Files.createDirectories(Path.of(args[1]));
        survey(directory, seed, area);
    }

    private record Area(int x, int z, int side, int top) {
        private Area {
            if (side < 1 || side > 64 || top <= BOTTOM || top > TOP)
                throw new IllegalArgumentException("Side must be 1..64 chunks and surfaceY must be -63..319");
            Math.multiplyExact(Math.addExact(x, side), 16);
            Math.multiplyExact(Math.addExact(z, side), 16);
            Math.multiplyExact(x, 16);
            Math.multiplyExact(z, 16);
        }

        int size() {
            return side * side;
        }

        int chunkIndex(int dx, int dz) {
            return dx * side + dz;
        }

        int margin() {
            return side / 4;
        }
    }

    private static final class Mineral {
        long normal, poor, seams, bedrock;
        final BitSet mineable = new BitSet();
        final BitSet full = new BitSet();
        final BitSet basal = new BitSet();

        void add(int chunk, byte form) {
            switch (form) {
                case OreSurveyChunk.NORMAL -> normal++;
                case OreSurveyChunk.POOR -> poor++;
                case OreSurveyChunk.SEAM -> seams++;
                case OreSurveyChunk.BEDROCK, OreSurveyChunk.BEDROCK_SMALL -> {
                    bedrock++;
                    basal.set(chunk);
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown ore form: " + form);
            }
            mineable.set(chunk);
            if (form != OreSurveyChunk.POOR) full.set(chunk);
        }
    }

    private static void survey(Path directory, long seed, Area area) throws IOException {
        var catalog = WorldgenSampler.materialCatalog();
        var ores = GTMaterialRegistry.sortedMaterials().stream()
                .map(GTMaterial::resolve)
                .distinct()
                .filter(material -> !sources(catalog, material).isEmpty())
                .sorted(java.util.Comparator.comparing(GTMaterial::getName))
                .toList();
        Map<GTMaterial, Mineral> minerals = new HashMap<>();
        ores.forEach(material -> minerals.put(material, new Mineral()));
        var chunk = new OreSurveyChunk(seed, area.top());
        var smallOres = catalog.smallOres(DIMENSION);
        var datapack = WorldgenDatapackConfig.current();
        var bedrock =
                catalog.bedrockOres(DIMENSION, GEOLOGY, new HeightRange(BOTTOM, area.top()), source -> true).stream()
                        .map(ore -> {
                            int w = BedrockVeinMapping.weightPercent(ore, datapack);
                            if (w <= 0) return null;
                            int div = WorldgenDatapackConfig.scaleBedrockDivisor(ore.chance(), w);
                            return div == ore.chance() ? ore : ore.withChance(div);
                        })
                        .filter(java.util.Objects::nonNull)
                        .toList();
        var markers = new OreSurveyChunk.MarkerTotals();
        var volumes = new OreSurveyChunk.RockVolumeTotals();
        var veinHosts = new TreeMap<String, long[]>();
        long[] depthShallow = new long[3];
        long[] depthDeep = new long[3];
        long start = System.nanoTime();
        var bodies = veinBodies(catalog, seed, area, veinHosts);
        var pockets = rockPockets(seed, area);
        int height = area.top() - BOTTOM + 1;
        for (int dx = 0; dx < area.side(); dx++) {
            for (int dz = 0; dz < area.side(); dz++) {
                int index = area.chunkIndex(dx, dz);
                chunk.generate(
                        area.x() + dx,
                        area.z() + dz,
                        bodies.get(index),
                        pockets.get(index),
                        smallOres,
                        bedrock,
                        markers,
                        volumes);
                for (int block = 0; block < chunk.minerals.length; block++) {
                    var material = chunk.minerals[block];
                    if (material != null) {
                        byte form = chunk.forms[block];
                        minerals.get(material).add(index, form);
                        int y = BOTTOM + (block % height);
                        if (y > BOTTOM) {
                            long[] bucket = y < 0 ? depthDeep : depthShallow;
                            if (form == OreSurveyChunk.NORMAL) bucket[0]++;
                            else if (form == OreSurveyChunk.SEAM) bucket[1]++;
                            else if (form == OreSurveyChunk.POOR) bucket[2]++;
                        }
                    }
                }
            }
        }
        double ms = (System.nanoTime() - start) / 1_000_000.0;
        writeMinerals(directory, catalog, ores, minerals, area);
        writeRockVolumes(directory, volumes);
        writeDepthBands(directory, depthShallow, depthDeep, area);
        writeSurfaceMarkers(directory, markers, area);
        writeVeinHosts(directory, veinHosts);
        Files.writeString(
                directory.resolve("survey.properties"),
                String.format(
                        Locale.ROOT,
                        "source=synthetic_overworld%nseed=%d%norigin_x=%d%norigin_z=%d%nside=%d%n"
                                + "bottom_y=%d%nsurface_y=%d%ndistance_margin=%d%nchunks=%d%nsampling_ms=%.3f%nms_per_chunk=%.4f%n",
                        seed,
                        area.x(),
                        area.z(),
                        area.side(),
                        BOTTOM,
                        area.top(),
                        area.margin(),
                        area.size(),
                        ms,
                        ms / area.size()));
        System.out.printf(
                Locale.ROOT,
                "Simulated %,d chunks and %d minerals in %.0f ms (%.3f ms/chunk)%n",
                area.size(),
                minerals.size(),
                ms,
                ms / area.size());
    }

    private static List<String> sources(OreSourceCatalog catalog, GTMaterial material) {
        return catalog.sources(material).stream()
                .filter(source -> source.dimension().equals(DIMENSION)
                        && source.enabled(GEOLOGY)
                        && !source.blockId().startsWith("minecraft:infested_"))
                .map(source -> source.kind().name().toLowerCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
    }

    private static List<List<Body>> veinBodies(
            OreSourceCatalog catalog, long seed, Area area, Map<String, long[]> veinHosts) {
        var chunks = new ArrayList<List<Body>>(area.size());
        for (int i = 0; i < area.size(); i++) chunks.add(new ArrayList<>());
        var settings = OreVeinSettings.DEFAULTS;
        var terrain = new HeightRange(BOTTOM + 1, area.top());
        var rock = List.of(terrain);
        int minX = area.x() << 4;
        int minZ = area.z() << 4;
        int maxX = ((area.x() + area.side()) << 4) - 1;
        int maxZ = ((area.z() + area.side()) << 4) - 1;

        var fittedBodies = new ArrayList<Body>();
        for (var center : OreVeinLayout.overworldCentersInArea(
                seed, catalog.veins(DIMENSION), settings, minX, minZ, maxX, maxZ)) {
            var band = center.vein().heights(DIMENSION, settings).intersect(terrain);
            Body body = fitSyntheticVein(center, band, rock, terrain.max(), settings, false);
            if (body == null) {
                var reserve = GTOreVeins.reserveHeights(DIMENSION, center.vein().name(), terrain);
                if (reserve.isPresent()) {
                    body = fitSyntheticVein(center, reserve.get(), rock, terrain.max(), settings, true);
                }
            }
            if (body != null) {
                fittedBodies.add(body);
                long[] stats = veinHosts.computeIfAbsent(center.vein().name(), ignored -> new long[6]);
                stats[body.hostMatch().ordinal()]++;
                stats[3 + center.scale().ordinal()]++;
                addBody(chunks, area, body);
            }
        }
        // Count 3D bounding-ellipsoid intersections across fitted bodies.
        for (int i = 0; i < fittedBodies.size(); i++) {
            var a = fittedBodies.get(i);
            boolean overlapped = false;
            for (int j = 0; j < fittedBodies.size(); j++) {
                if (i == j) continue;
                var b = fittedBodies.get(j);
                if (a.maxY() >= b.minY() && b.maxY() >= a.minY()) {
                    long dx = a.center().x() - b.center().x();
                    long dz = a.center().z() - b.center().z();
                    long rSum = a.radius() + b.radius();
                    if (dx * dx + dz * dz <= rSum * rSum) {
                        overlapped = true;
                        break;
                    }
                }
            }
            if (overlapped) {
                veinHosts.get(a.center().vein().name())[2]++;
            }
        }
        return chunks;
    }

    private static Body fitSyntheticVein(
            OreVeinLayout.Center center,
            HeightRange range,
            List<HeightRange> rock,
            int surfaceY,
            OreVeinSettings settings,
            boolean reserve) {
        if (range.isEmpty()) return null;
        if (center.vein().isLayer()) {
            return center.fit(center.x(), center.z(), range, rock, surfaceY, reserve, HostMatch.UNRESTRICTED, null, 0);
        }
        String host = settings.hostMatchingEnabled() ? OreVeinLayout.chooseHostRock(center) : null;
        if (host == null || settings.intrusionHaloThickness() <= 0) {
            return center.fit(center.x(), center.z(), range, rock, surfaceY, reserve, HostMatch.UNRESTRICTED, null, 0);
        }
        return center.fit(
                center.x(),
                center.z(),
                range,
                rock,
                surfaceY,
                reserve,
                HostMatch.INTRUSION,
                host,
                settings.intrusionHaloThickness());
    }

    private static List<List<RockPocketLayout.Body>> rockPockets(long seed, Area area) {
        var chunks = new ArrayList<List<RockPocketLayout.Body>>(area.size());
        for (int i = 0; i < area.size(); i++) chunks.add(new ArrayList<>());
        var terrain = new HeightRange(BOTTOM + 1, area.top());
        int minX = area.x() << 4;
        int minZ = area.z() << 4;
        int maxX = ((area.x() + area.side()) << 4) - 1;
        int maxZ = ((area.z() + area.side()) << 4) - 1;
        for (var center : RockPocketLayout.centersInArea(seed, minX, minZ, maxX, maxZ)) {
            var body = RockPocketLayout.fit(center, terrain, area.top());
            if (body == null) continue;
            int cMinX = Math.max(0, (body.minBlockX() >> 4) - area.x());
            int cMaxX = Math.min(area.side() - 1, (body.maxBlockX() >> 4) - area.x());
            int cMinZ = Math.max(0, (body.minBlockZ() >> 4) - area.z());
            int cMaxZ = Math.min(area.side() - 1, (body.maxBlockZ() >> 4) - area.z());
            for (int x = cMinX; x <= cMaxX; x++) {
                int chunkMinX = (area.x() + x) << 4;
                for (int z = cMinZ; z <= cMaxZ; z++) {
                    int chunkMinZ = (area.z() + z) << 4;
                    if (body.intersectsArea(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15)) {
                        chunks.get(area.chunkIndex(x, z)).add(body);
                    }
                }
            }
        }
        return chunks;
    }

    private static void addBody(List<List<Body>> chunks, Area area, Body body) {
        int minX = Math.max(0, (body.minBlockX() >> 4) - area.x());
        int maxX = Math.min(area.side() - 1, (body.maxBlockX() >> 4) - area.x());
        int minZ = Math.max(0, (body.minBlockZ() >> 4) - area.z());
        int maxZ = Math.min(area.side() - 1, (body.maxBlockZ() >> 4) - area.z());
        for (int x = minX; x <= maxX; x++) {
            int chunkMinX = (area.x() + x) << 4;
            for (int z = minZ; z <= maxZ; z++) {
                int chunkMinZ = (area.z() + z) << 4;
                if (body.intersectsArea(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15)) {
                    chunks.get(area.chunkIndex(x, z)).add(body);
                }
            }
        }
    }

    private static void writeRockVolumes(Path directory, OreSurveyChunk.RockVolumeTotals volumes) throws IOException {
        long total = Math.max(1, volumes.total());
        try (var out = Files.newBufferedWriter(directory.resolve("rock-volume.csv"))) {
            out.write("category,blocks,percent\n");
            out.write(String.format(
                    Locale.ROOT, "vanilla_base,%d,%.4f%n", volumes.vanillaBase, 100.0 * volumes.vanillaBase / total));
            out.write(
                    String.format(Locale.ROOT, "vein_ore,%d,%.4f%n", volumes.veinOre, 100.0 * volumes.veinOre / total));
            out.write(String.format(
                    Locale.ROOT, "vein_halo,%d,%.4f%n", volumes.veinHalo, 100.0 * volumes.veinHalo / total));
            out.write(String.format(
                    Locale.ROOT, "pure_pocket,%d,%.4f%n", volumes.purePocket, 100.0 * volumes.purePocket / total));
        }
        try (var out = Files.newBufferedWriter(directory.resolve("rock-by-stone.csv"))) {
            out.write("stone,vein_ore_blocks,vein_halo_blocks,pure_pocket_blocks,total_blocks,halo_share_percent\n");
            for (var entry : volumes.byRock.entrySet()) {
                long[] c = entry.getValue();
                long sum = c[0] + c[1] + c[2];
                long wallTotal = c[1] + c[2];
                out.write(String.format(
                        Locale.ROOT,
                        "%s,%d,%d,%d,%d,%.2f%n",
                        entry.getKey(),
                        c[0],
                        c[1],
                        c[2],
                        sum,
                        wallTotal == 0 ? 0.0 : 100.0 * c[1] / wallTotal));
            }
        }
    }

    private static void writeSurfaceMarkers(Path directory, OreSurveyChunk.MarkerTotals markers, Area area)
            throws IOException {
        double chunks = area.size();
        try (var out = Files.newBufferedWriter(directory.resolve("surface-markers.csv"))) {
            out.write("source,total_markers,markers_per_chunk\n");
            out.write(String.format(
                    Locale.ROOT, "vein_indicator,%d,%.4f%n", markers.veinIndicators, markers.veinIndicators / chunks));
            out.write(String.format(
                    Locale.ROOT,
                    "vein_host_pebble,%d,%.4f%n",
                    markers.veinHostPebbles,
                    markers.veinHostPebbles / chunks));
            out.write(String.format(
                    Locale.ROOT,
                    "rock_pocket_pebble,%d,%.4f%n",
                    markers.rockPocketPebbles,
                    markers.rockPocketPebbles / chunks));
            out.write(String.format(
                    Locale.ROOT, "bedrock_flower,%d,%.4f%n", markers.bedrockFlowers, markers.bedrockFlowers / chunks));
            out.write(String.format(
                    Locale.ROOT,
                    "bedrock_raw_pebble,%d,%.4f%n",
                    markers.bedrockRawPebbles,
                    markers.bedrockRawPebbles / chunks));
        }
    }

    static long shallowBandLayers(int topY) {
        return Math.max(0L, topY + 1L);
    }

    static long deepBandLayers(int topY) {
        return Math.max(0L, Math.min(-1L, topY) - (BOTTOM + 1L) + 1L);
    }

    private static void writeDepthBands(Path directory, long[] shallow, long[] deep, Area area) throws IOException {
        double chunks = area.size();
        long shallowLayers = shallowBandLayers(area.top());
        long deepLayers = deepBandLayers(area.top());
        try (var out = Files.newBufferedWriter(directory.resolve("depth-bands.csv"))) {
            out.write(
                    "band,layers,normal_per_chunk,seam_per_chunk,poor_per_chunk,full_per_chunk,full_volume_percent\n");
            writeDepthRow(out, "shallow_y>=0", shallowLayers, shallow, chunks);
            writeDepthRow(out, "deep_y<0", deepLayers, deep, chunks);
        }
    }

    private static void writeDepthRow(java.io.Writer out, String band, long layers, long[] counts, double chunks)
            throws IOException {
        double normal = counts[0] / chunks;
        double seam = counts[1] / chunks;
        double poor = counts[2] / chunks;
        double full = normal + seam;
        double volPct = layers <= 0 ? 0.0 : 100.0 * full / (256.0 * layers);
        out.write(String.format(
                Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%.3f,%.4f%n", band, layers, normal, seam, poor, full, volPct));
    }

    private static void writeVeinHosts(Path directory, Map<String, long[]> veinHosts) throws IOException {
        try (var out = Files.newBufferedWriter(directory.resolve("vein-hosts.csv"))) {
            out.write("vein,unrestricted,intrusion,overlapped_3d,large,medium,small\n");
            for (var entry : veinHosts.entrySet()) {
                long[] s = entry.getValue();
                out.write(String.format(
                        Locale.ROOT, "%s,%d,%d,%d,%d,%d,%d%n", entry.getKey(), s[0], s[1], s[2], s[3], s[4], s[5]));
            }
        }
    }

    private static void writeMinerals(
            Path directory,
            OreSourceCatalog catalog,
            List<GTMaterial> ores,
            Map<GTMaterial, Mineral> minerals,
            Area area)
            throws IOException {
        try (var out = Files.newBufferedWriter(directory.resolve("mineral-distribution.csv"))) {
            out.write("material,sources,normal_blocks,poor_blocks,seam_blocks,bedrock_blocks,total_blocks,"
                    + "blocks_per_chunk,mineable_chunks,full_chunks,bedrock_chunks,mineable_chunk_percent");
            for (String kind : List.of("mineable", "full", "bedrock")) {
                for (String statistic : List.of("mean", "p95", "p99", "max", "edge_sensitive"))
                    out.write("," + kind + "_" + statistic);
            }
            out.newLine();
            for (var material : ores) {
                var ore = minerals.get(material);
                long total = ore.normal + ore.poor + ore.seams + ore.bedrock;
                out.write(String.format(
                        Locale.ROOT,
                        "%s,%s,%d,%d,%d,%d,%d,%.4f,%d,%d,%d,%.4f",
                        material.getName(),
                        String.join("|", sources(catalog, material)),
                        ore.normal,
                        ore.poor,
                        ore.seams,
                        ore.bedrock,
                        total,
                        total / (double) area.size(),
                        ore.mineable.cardinality(),
                        ore.full.cardinality(),
                        ore.basal.cardinality(),
                        100.0 * ore.mineable.cardinality() / area.size()));
                for (BitSet targets : List.of(ore.mineable, ore.full, ore.basal)) {
                    out.write(WorldgenComparison.distanceFields(
                            WorldgenComparison.distances(targets, area.side(), area.margin())));
                }
                out.newLine();
            }
        }
    }
}

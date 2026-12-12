package gregtech.tools.worldgen;

import gregtech.api.mod.ModData;
import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.RockPocketLayout;
import gregtech.engine.material.GTMaterialRegistry;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;

/** Plots Overworld pure rock pockets and large ore veins (or historical legacy strata) in three planes. */
public final class WorldgenSampler {
    static final int BOTTOM = -64;
    static final int TOP = 319;

    record Layer(String material, boolean noDeep, boolean hasOre) {}

    record Area(int centerX, int centerZ, int width, int sliceY) {
        int minX() {
            return centerX - width / 2;
        }

        int minZ() {
            return centerZ - width / 2;
        }

        int maxX() {
            return minX() + width - 1;
        }

        int maxZ() {
            return minZ() + width - 1;
        }
    }

    enum Axis {
        X("vertical"),
        Z("vertical-zy");

        final String file;

        Axis(String file) {
            this.file = file;
        }

        int x(Area area, int offset) {
            return this == X ? area.minX() + offset : area.centerX();
        }

        int z(Area area, int offset) {
            return this == Z ? area.minZ() + offset : area.centerZ();
        }
    }

    private WorldgenSampler() {}

    private static final class MaterialCatalog {
        private static final OreSourceCatalog CATALOG = load();

        private static OreSourceCatalog load() {
            ModData.bindPresence(id -> false);
            gregtech.content.data.MaterialPrefixes.bootstrap();
            GTMaterialRegistry.init();
            return OreSourceCatalog.current();
        }
    }

    static OreSourceCatalog materialCatalog() {
        return MaterialCatalog.CATALOG;
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 6 || args.length > 8) {
            throw new IllegalArgumentException(
                    "Expected: seed output centerX centerZ width sliceY [--legacy [--heights=heights.csv]|--mineral=name]");
        }
        String option = args.length > 6 ? args[6] : "";
        boolean legacy = option.equals("--legacy");
        String mineral = option.startsWith("--mineral=") ? option.substring("--mineral=".length()) : "";
        if (!option.isEmpty() && !legacy && mineral.isBlank())
            throw new IllegalArgumentException("Unknown option " + option);
        if (args.length == 8 && (!legacy || !args[7].startsWith("--heights="))) {
            throw new IllegalArgumentException("The legacy height map must be supplied as --heights=path");
        }
        long seed = Long.parseLong(args[0]);
        Path output = Path.of(args[1]);
        var area = new Area(
                Integer.parseInt(args[2]),
                Integer.parseInt(args[3]),
                Integer.parseInt(args[4]),
                Integer.parseInt(args[5]));
        int width = area.width();
        int sliceY = area.sliceY();
        if (width < 1 || width > 4096 || sliceY < BOTTOM || sliceY > TOP) {
            throw new IllegalArgumentException("Width must be 1..4096 and sliceY must be -64..319");
        }

        if (!legacy) materialCatalog();
        var oldField = legacy ? new LegacyStrata(seed, args.length == 8 ? Path.of(args[7].substring(10)) : null) : null;
        var layers = legacy
                ? oldField.layers()
                : PocketIndex.STONES.stream()
                        .map(stone -> new Layer(stone.material().getName(), false, false))
                        .toList();
        int[] palette = new int[layers.size() + 1];
        palette[0] = color("Host");
        for (int i = 0; i < layers.size(); i++)
            palette[i + 1] = color(layers.get(i).material());

        var pockets = legacy ? List.<RockPocketLayout.Body>of() : fitPockets(seed, area);
        long start = System.nanoTime();
        Files.createDirectories(output);
        var horizontal = legacy ? horizontalLegacy(area, oldField, palette) : horizontalPockets(area, pockets, palette);
        var xy = legacy
                ? verticalLegacy(area, Axis.X, oldField, palette)
                : verticalPockets(area, Axis.X, pockets, palette);
        var zy = legacy
                ? verticalLegacy(area, Axis.Z, oldField, palette)
                : verticalPockets(area, Axis.Z, pockets, palette);
        writeLayers(output, layers, List.of(horizontal, xy, zy));
        System.out.printf(
                Locale.ROOT,
                "Seed %d, Y=%d, %,d sample points in %.0f ms%n",
                seed,
                sliceY,
                horizontal.size() + xy.size() + zy.size(),
                (System.nanoTime() - start) / 1_000_000.0);
        if (!legacy) {
            OreWorldgenReport.write(output, seed, area, horizontal.image, xy.image, zy.image, mineral);
        }
    }

    static List<RockPocketLayout.Body> fitPockets(long seed, Area area) {
        var terrain = new HeightRange(BOTTOM + 1, 72);
        var fitted = new ArrayList<RockPocketLayout.Body>();
        for (var center : RockPocketLayout.centersInArea(seed, area.minX(), area.minZ(), area.maxX(), area.maxZ())) {
            var body = RockPocketLayout.fit(center, terrain, 72);
            if (body != null) fitted.add(body);
        }
        return fitted;
    }

    private static final class PocketIndex {
        private static final List<StoneType> STONES = List.of(StoneType.values());
        private static final Map<StoneType, Integer> BY_STONE = build();

        private static Map<StoneType, Integer> build() {
            var map = new EnumMap<StoneType, Integer>(StoneType.class);
            for (int i = 0; i < STONES.size(); i++) {
                map.put(STONES.get(i), i);
            }
            return Map.copyOf(map);
        }
    }

    static int specLayerIndex(StoneType stone) {
        return PocketIndex.BY_STONE.getOrDefault(stone, -1);
    }

    private static LayerImage horizontalLegacy(Area area, LegacyStrata oldField, int[] palette) {
        int width = area.width();
        int sliceY = area.sliceY();
        var horizontal = new LayerImage("horizontal", width, width, palette);
        for (int dx = 0; dx < width; dx++) {
            int x = area.minX() + dx;
            for (int dz = 0; dz < width; dz++) {
                horizontal.put(dx, dz, oldField.index(x, sliceY, area.minZ() + dz));
            }
        }
        return horizontal;
    }

    static LayerImage horizontalPockets(Area area, List<RockPocketLayout.Body> pockets, int[] palette) {
        int width = area.width();
        int sliceY = area.sliceY();
        var horizontal = new LayerImage("horizontal", width, width, palette);
        horizontal.fillHost();
        var claimed = new boolean[width * width];
        for (var body : pockets) {
            if (sliceY < body.minY() || sliceY > body.maxY()) continue;
            var center = body.center();
            int layer = specLayerIndex(center.spec().stone());
            int minX = Math.max(area.minX(), body.minBlockX());
            int maxX = Math.min(area.maxX(), body.maxBlockX());
            int minZ = Math.max(area.minZ(), body.minBlockZ());
            int maxZ = Math.min(area.maxZ(), body.maxBlockZ());
            for (int x = minX; x <= maxX; x++) {
                int dx = x - area.minX();
                for (int z = minZ; z <= maxZ; z++) {
                    int dz = z - area.minZ();
                    int idx = dx + dz * width;
                    if (!claimed[idx] && body.contains(x, sliceY, z)) {
                        claimed[idx] = true;
                        horizontal.claim(dx, dz, layer);
                    }
                }
            }
        }
        return horizontal;
    }

    private static LayerImage verticalLegacy(Area area, Axis axis, LegacyStrata oldField, int[] palette) {
        int width = area.width();
        var section = new LayerImage(axis.file, width, TOP - BOTTOM + 1, palette);
        for (int offset = 0; offset < width; offset++) {
            int x = axis.x(area, offset);
            int z = axis.z(area, offset);
            for (int y = BOTTOM; y <= TOP; y++) {
                section.put(offset, TOP - y, oldField.index(x, y, z));
            }
        }
        return section;
    }

    static LayerImage verticalPockets(Area area, Axis axis, List<RockPocketLayout.Body> pockets, int[] palette) {
        int width = area.width();
        int height = TOP - BOTTOM + 1;
        var section = new LayerImage(axis.file, width, height, palette);
        section.fillHost();
        var claimed = new boolean[width * height];
        for (var body : pockets) {
            var center = body.center();
            if (axis == Axis.X) {
                if (area.centerZ() < body.minBlockZ() || area.centerZ() > body.maxBlockZ()) continue;
            } else {
                if (area.centerX() < body.minBlockX() || area.centerX() > body.maxBlockX()) continue;
            }
            int layer = specLayerIndex(center.spec().stone());
            int minOffset =
                    Math.max(0, axis == Axis.X ? body.minBlockX() - area.minX() : body.minBlockZ() - area.minZ());
            int maxOffset = Math.min(
                    width - 1, axis == Axis.X ? body.maxBlockX() - area.minX() : body.maxBlockZ() - area.minZ());
            int minY = Math.max(BOTTOM, body.minY());
            int maxY = Math.min(TOP, body.maxY());
            for (int offset = minOffset; offset <= maxOffset; offset++) {
                int x = axis.x(area, offset);
                int z = axis.z(area, offset);
                for (int y = minY; y <= maxY; y++) {
                    int imgY = TOP - y;
                    int idx = offset + imgY * width;
                    if (!claimed[idx] && body.contains(x, y, z)) {
                        claimed[idx] = true;
                        section.claim(offset, imgY, layer);
                    }
                }
            }
        }
        return section;
    }

    private static void writeLayers(Path output, List<Layer> layers, List<LayerImage> images) throws IOException {
        Map<String, int[]> counts = new TreeMap<>();
        var summary = new StringBuilder("slice,catalog_empty_blocks,total_blocks\n");
        var csv = new StringBuilder("material,rgb");
        for (int plane = 0; plane < images.size(); plane++) {
            var image = images.get(plane);
            ImageIO.write(
                    image.image, "png", output.resolve(image.name + ".png").toFile());
            csv.append(',')
                    .append(image.name.replace('-', '_'))
                    .append("_blocks,")
                    .append(image.name.replace('-', '_'))
                    .append("_fraction");
            int barren = image.counts[0];
            for (int i = 0; i < image.counts.length; i++) {
                int count = image.counts[i];
                if (count == 0) continue;
                String material = i == 0 ? "Host" : layers.get(i - 1).material();
                counts.computeIfAbsent(material, ignored -> new int[images.size()])[plane] += count;
                if (i > 0 && !layers.get(i - 1).hasOre()) barren += count;
            }
            summary.append(image.name)
                    .append(',')
                    .append(barren)
                    .append(',')
                    .append(image.size())
                    .append('\n');
        }
        csv.append('\n');
        counts.forEach((material, count) -> {
            csv.append(String.format(Locale.ROOT, "%s,%06X", material, color(material)));
            for (int plane = 0; plane < images.size(); plane++) {
                csv.append(String.format(
                        Locale.ROOT,
                        ",%d,%.6f",
                        count[plane],
                        count[plane] / (double) images.get(plane).size()));
            }
            csv.append('\n');
        });
        Files.writeString(output.resolve("layers.csv"), csv);
        Files.writeString(output.resolve("layer-summary.csv"), summary);
    }

    static final class LayerImage {
        final String name;
        final BufferedImage image;
        final int[] counts;
        final int[] palette;

        LayerImage(String name, int width, int height, int[] palette) {
            this.name = name;
            this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            this.counts = new int[palette.length];
            this.palette = palette;
        }

        void fillHost() {
            int width = image.getWidth();
            int height = image.getHeight();
            int[] row = new int[width];
            Arrays.fill(row, palette[0]);
            for (int y = 0; y < height; y++) {
                image.setRGB(0, y, width, 1, row, 0, width);
            }
            counts[0] = size();
        }

        void put(int x, int y, int layer) {
            int index = layer + 1;
            image.setRGB(x, y, palette[index]);
            counts[index]++;
        }

        void claim(int x, int y, int layer) {
            int index = layer + 1;
            if (index == 0) return;
            image.setRGB(x, y, palette[index]);
            counts[0]--;
            counts[index]++;
        }

        int size() {
            return image.getWidth() * image.getHeight();
        }
    }

    static int color(String material) {
        return switch (material) {
            case "Host", "Stone" -> 0x818181;
            case "Deepslate" -> 0x44434C;
            case "GraniteBlack" -> 0x30292E;
            case "Basalt" -> 0x53495A;
            case "Tuff" -> 0x666652;
            case "GraniteRed", "Granite" -> 0x9E5E54;
            case "Slate" -> 0x3C5974;
            case "Shale" -> 0x665950;
            case "Marble" -> 0xDFDAD8;
            case "Limestone" -> 0xBEB490;
            case "Andesite" -> 0x87817D;
            case "Diorite" -> 0xACAAAF;
            default ->
                Color.HSBtoRGB(Integer.toUnsignedLong(material.hashCode()) % 359 / 359f, 0.40f, 0.78f) & 0xFFFFFF;
        };
    }
}

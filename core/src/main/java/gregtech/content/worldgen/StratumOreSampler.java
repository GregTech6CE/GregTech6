package gregtech.content.worldgen;

import static gregtech.content.worldgen.StoneLayerField.CONTACT_DEPTH;
import static gregtech.content.worldgen.StoneLayerField.CORE_DEPTH;

import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.StoneLayerField.Contacts;
import gregtech.content.worldgen.StoneLayerField.Face;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** Ordered companion and contact ore sampler shared by generation, prospecting and offline surveys. */
public final class StratumOreSampler {
    private static final Face[] FACES = Face.values();
    private static final WorldgenRandom.Domain CONTACT_DOMAIN = WorldgenRandom.domain("stratum.contact");
    private static final WorldgenRandom.Domain LAYER_DOMAIN = WorldgenRandom.domain("stratum.layer");

    public record Ore(GTMaterial material, boolean indicators, int chanceDiv, int minY, int maxY, String blockId) {
        private boolean contains(int y) {
            return y >= minY && y <= maxY;
        }
    }

    @FunctionalInterface
    public interface OreSink {
        boolean place(Ore ore, boolean small);
    }

    private record Contact(String first, String second) {}

    private record ContactOres(List<Ore> vertical, List<Ore> lateral) {}

    private record ContactTable(ContactOres[] pairs, HeightRange[] heights) {
        boolean occursAt(int rock, int y) {
            HeightRange range = heights[rock];
            return range != null && y >= range.min() && y <= range.max();
        }
    }

    static final class Table {
        private final List<List<Ore>> layers = StoneLayerField.layers().stream()
                .map(layer -> resolve(layer.ores()))
                .toList();
        private final ContactTable contacts = resolveContacts();
    }

    private StratumOreSampler() {}

    public static List<Ore> layerOres(int rock) {
        return OreSourceCatalog.current().strata.layers.get(rock);
    }

    public static boolean canProvide(int layer, GTMaterial material) {
        var table = OreSourceCatalog.current().strata;
        if (table.layers.get(layer).stream().anyMatch(ore -> ore.material() == material)) return true;
        var pairs = table.contacts.pairs();
        int count = table.layers.size();
        for (int other = 0; other < count; other++) {
            var above = pairs[other * count + layer];
            var below = pairs[layer * count + other];
            if (containsMaterial(above, material) || containsMaterial(below, material)) return true;
        }
        return false;
    }

    private static boolean containsMaterial(ContactOres contact, GTMaterial material) {
        return contact != null && contact.vertical().stream().anyMatch(ore -> ore.material() == material);
    }

    public static Ore sample(int rock, int y, Contacts contacts, long positionSeed, OreSink sink) {
        var table = OreSourceCatalog.current().strata;
        if (table.contacts.occursAt(rock, y) && contacts.nearest() <= CONTACT_DEPTH) {
            Ore contact = sampleContact(table, rock, y, contacts, CONTACT_DOMAIN.seed(positionSeed), sink);
            if (contact != null) return contact;
        }
        return sampleOres(table.layers.get(rock), y, contacts, 0, LAYER_DOMAIN.seed(positionSeed), sink);
    }

    private static Ore sampleContact(Table table, int rock, int y, Contacts contacts, long seed, OreSink sink) {
        int closest = CONTACT_DEPTH + 1;
        List<Ore> selected = List.of();
        int count = table.layers.size();
        for (Face face : FACES) {
            int distance = contacts.distance(face);
            if (distance == 0 || distance >= closest) continue;
            int other = contacts.opposingLayer(face);
            int first = face == Face.ABOVE ? other : rock;
            int second = face == Face.ABOVE ? rock : other;
            ContactOres entry = table.contacts.pairs()[first * count + second];
            if (entry == null) continue;
            var candidates = face.vertical() ? entry.vertical() : entry.lateral();
            if (!occursAt(candidates, y)) continue;
            selected = candidates;
            closest = distance;
            if (closest == 1) break;
        }
        return sampleOres(selected, y, contacts, closest, seed, sink);
    }

    private static boolean occursAt(List<Ore> ores, int y) {
        for (int i = 0, n = ores.size(); i < n; i++) if (ores.get(i).contains(y)) return true;
        return false;
    }

    private static Ore sampleOres(
            List<Ore> ores, int y, Contacts contacts, int contactDistance, long seed, OreSink sink) {
        SplittableRandom rng = null;
        for (int i = 0, n = ores.size(); i < n; i++) {
            Ore ore = ores.get(i);
            if (!ore.contains(y)) continue;
            if (rng == null) rng = WorldgenRandom.of(seed);
            if (rng.nextInt(ore.chanceDiv()) != 0) continue;
            boolean poor = ore.blockId().isEmpty()
                    && (contactDistance == 0
                            ? contacts.nearest() <= CORE_DEPTH
                            : contactDistance > 1 || y == ore.minY() || y == ore.maxY());
            if (sink.place(ore, poor)) return ore;
        }
        return null;
    }

    private static ContactTable resolveContacts() {
        Map<Contact, List<Ore>> vertical = new HashMap<>();
        Map<Contact, List<Ore>> lateral = new HashMap<>();
        Map<String, HeightRange> heights = new HashMap<>();
        for (var def : GTStoneLayersGen.CONTACTS) {
            var ores = resolve(def.ores());
            if (ores.isEmpty()) continue;
            for (Ore ore : ores) {
                var range = new HeightRange(ore.minY(), ore.maxY());
                heights.merge(def.materialA(), range, StratumOreSampler::enclosing);
                heights.merge(def.materialB(), range, StratumOreSampler::enclosing);
            }
            var forward = new Contact(def.materialA(), def.materialB());
            vertical.computeIfAbsent(forward, ignored -> new ArrayList<>()).addAll(ores);
            if (!def.bothSides()) continue;
            var reverse = new Contact(def.materialB(), def.materialA());
            vertical.computeIfAbsent(reverse, ignored -> new ArrayList<>()).addAll(ores);
            lateral.computeIfAbsent(forward, ignored -> new ArrayList<>()).addAll(ores);
            lateral.computeIfAbsent(reverse, ignored -> new ArrayList<>()).addAll(ores);
        }
        var layers = StoneLayerField.layers();
        int count = layers.size();
        var table = new ContactOres[count * count];
        for (int first = 0; first < count; first++) {
            for (int second = 0; second < count; second++) {
                var key = new Contact(
                        layers.get(first).material(), layers.get(second).material());
                var upDown = vertical.getOrDefault(key, List.of());
                var side = lateral.getOrDefault(key, List.of());
                if (!upDown.isEmpty() || !side.isEmpty()) table[first * count + second] = new ContactOres(upDown, side);
            }
        }
        return new ContactTable(
                table,
                layers.stream().map(layer -> heights.get(layer.material())).toArray(HeightRange[]::new));
    }

    private static HeightRange enclosing(HeightRange a, HeightRange b) {
        return new HeightRange(Math.min(a.min(), b.min()), Math.max(a.max(), b.max()));
    }

    private static List<Ore> resolve(List<GTStoneLayersGen.OreDef> defs) {
        var ores = new ArrayList<Ore>(defs.size());
        for (var def : defs) {
            var material = GTMaterialRegistry.get(def.material()).resolve();
            if (def.providesOre() && !material.isValid()) continue;
            ores.add(new Ore(
                    material,
                    def.indicators(),
                    Math.max(1, def.chanceDiv()),
                    WorldgenHeights.stratumOreMinY(def),
                    WorldgenHeights.stratumOreMaxY(def),
                    def.blockId()));
        }
        return List.copyOf(ores);
    }
}

package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.AddonWorldgenContributor;
import gregtech.api.addon.worldgen.BedrockOreDeclaration;
import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.addon.worldgen.SmallOreDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.GTOreVeins.SmallOre;
import gregtech.engine.addon.EarlyAddonContributors;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Addon large veins, small ores and bedrock deposits, appended after the built-in tables. */
public final class AddonOreVeins {
    public record Submission(
            String addonId,
            List<OreVeinDeclaration> veins,
            List<SmallOreDeclaration> smallOres,
            List<BedrockOreDeclaration> bedrockOres) {
        public Submission(String addonId, List<OreVeinDeclaration> veins, List<SmallOreDeclaration> smallOres) {
            this(addonId, veins, smallOres, List.of());
        }
    }

    private record Key(String dimension, String kind, String name) {}

    private final List<Submission> submissions = new ArrayList<>();

    public AddonOreVeins(EarlyAddonContributors services) {
        services.discover(
                AddonWorldgenContributor.class,
                AddonWorldgenContributor::addonId,
                (id, provider) -> submissions.add(new Submission(
                        id,
                        List.copyOf(provider.oreVeins()),
                        List.copyOf(provider.smallOres()),
                        List.copyOf(provider.bedrockOres()))));
    }

    public void publish(Function<String, GTMaterial> lookup, Set<GTMaterial> declaredOreForms) {
        publish(submissions, lookup, declaredOreForms);
    }

    public static void publish(
            List<Submission> submissions, Function<String, GTMaterial> lookup, Set<GTMaterial> declaredOreForms) {
        var builtins = OreSourceCatalog.installBuiltins();
        var materials = new OreMaterials(lookup, declaredOreForms, builtins);
        var taken = new HashMap<Key, String>();
        claimBuiltIn(taken, builtins);
        var veinBuckets = new LinkedHashMap<String, List<OreVein>>();
        var smallBuckets = new LinkedHashMap<String, List<SmallOre>>();
        var bedrockBuckets = new LinkedHashMap<String, List<BedrockOre>>();
        for (Submission submission : submissions) {
            for (OreVeinDeclaration vein : submission.veins) {
                claim(taken, submission.addonId, vein.dimension(), "large", vein.name());
                OreVein resolved = new OreVein(
                        vein.name(),
                        vein.minY(),
                        vein.maxY(),
                        vein.weight(),
                        vein.density(),
                        vein.size(),
                        materials.resolve(submission.addonId, "ore vein", vein.name(), vein.top()),
                        materials.resolve(submission.addonId, "ore vein", vein.name(), vein.bottom()),
                        materials.resolve(submission.addonId, "ore vein", vein.name(), vein.between()),
                        materials.resolve(submission.addonId, "ore vein", vein.name(), vein.spread()),
                        vein.coordinates(),
                        vein.hostRocks());
                veinBuckets
                        .computeIfAbsent(vein.dimension(), key -> new ArrayList<>())
                        .add(resolved);
            }
            for (SmallOreDeclaration ore : submission.smallOres) {
                claim(taken, submission.addonId, ore.dimension(), "small", ore.name());
                SmallOre resolved = new SmallOre(
                        ore.name(),
                        ore.minY(),
                        ore.maxY(),
                        ore.amount(),
                        materials.resolve(submission.addonId, "small ore", ore.name(), ore.material()),
                        ore.coordinates() == HeightCoordinates.LEGACY
                                ? GTOreVeins.Distribution.LEGACY
                                : GTOreVeins.Distribution.UNIFORM);
                smallBuckets
                        .computeIfAbsent(ore.dimension(), key -> new ArrayList<>())
                        .add(resolved);
            }
            for (BedrockOreDeclaration ore : submission.bedrockOres) {
                claim(taken, submission.addonId, ore.dimension(), "bedrock", ore.name());
                BedrockOre resolved = new BedrockOre(
                        ore.name(),
                        materials.resolve(submission.addonId, "bedrock ore", ore.name(), ore.material()),
                        ore.chanceDivisor(),
                        ore.indicatorFlower());
                bedrockBuckets
                        .computeIfAbsent(ore.dimension(), key -> new ArrayList<>())
                        .add(resolved);
            }
        }
        for (var entry : veinBuckets.entrySet()) {
            fit(entry.getKey(), entry.getValue(), builtins);
        }
        OreSourceCatalog.publish(builtins, veinBuckets, smallBuckets, bedrockBuckets);
    }

    private static void claimBuiltIn(Map<Key, String> taken, OreSourceCatalog builtins) {
        for (String dimension : builtins.veinDimensions()) {
            for (OreVein vein : builtins.veins(dimension)) {
                taken.put(new Key(dimension, "large", vein.name()), "a built-in vein");
            }
        }
        var defaults = WorldgenDatapackConfig.defaults();
        defaults.layersByDimension()
                .forEach((dimension, layers) -> layers.keySet()
                        .forEach(name -> taken.putIfAbsent(new Key(dimension, "large", name), "a built-in vein")));
        defaults.veinSpecsByDimension()
                .forEach((dimension, veins) -> veins.keySet()
                        .forEach(name -> taken.putIfAbsent(new Key(dimension, "large", name), "a built-in vein")));
        for (String dimension : builtins.smallOreDimensions()) {
            for (SmallOre ore : builtins.smallOres(dimension)) {
                taken.put(new Key(dimension, "small", ore.name()), "a built-in vein");
            }
        }
        defaults.smallOresByDimension()
                .forEach((dimension, ores) -> ores.keySet()
                        .forEach(name -> taken.putIfAbsent(new Key(dimension, "small", name), "a built-in vein")));
        for (String dimension : builtins.bedrockDimensions()) {
            for (BedrockOre ore : builtins.bedrockOres(dimension, OreSourceCatalog.Geology.DISABLED)) {
                taken.put(new Key(dimension, "bedrock", ore.name()), "a built-in bedrock ore");
            }
        }
    }

    private static void claim(Map<Key, String> taken, String addonId, String dimension, String kind, String name) {
        String previous = taken.putIfAbsent(new Key(dimension, kind, name), "addon '" + addonId + "'");
        if (previous == null) return;
        String label = switch (kind) {
            case "large" -> "ore vein";
            case "bedrock" -> "bedrock ore";
            default -> "small ore";
        };
        throw new IllegalStateException(
                "Addon '" + addonId + "' " + label + " '" + name + "' for " + dimension + " is already " + previous);
    }

    private static void fit(String dimension, List<OreVein> added, OreSourceCatalog builtins) {
        long sum = GTOreVeins.selectionWeight(dimension, builtins.veins(dimension));
        for (OreVein vein : added) sum += vein.weight();
        if (sum > Integer.MAX_VALUE) throw new IllegalStateException("Ore vein weights do not fit in an int");
    }

    private record OreMaterials(
            Function<String, GTMaterial> lookup, Set<GTMaterial> declaredOreForms, OreSourceCatalog builtins) {
        private GTMaterial resolve(String addonId, String label, String entryName, String name) {
            GTMaterial found = lookup.apply(name);
            if (!found.isValid())
                throw new IllegalStateException("Addon '" + addonId + "' " + label + " '" + entryName
                        + "' uses unknown material '" + name + "'");
            GTMaterial material = found.resolve();
            if (material.has(MaterialProperty.HIDDEN))
                throw new IllegalStateException("Addon '" + addonId + "' " + label + " '" + entryName
                        + "' cannot use hidden material '" + material.getName() + "'");
            if (declaredOreForms.contains(material)
                    || MaterialForms.has(material, "ORES")
                    || builtins.hasOreForm(material)) return material;
            throw new IllegalStateException("Addon '" + addonId + "' " + label + " '" + entryName + "' material '"
                    + material.getName() + "' has no ore");
        }
    }
}

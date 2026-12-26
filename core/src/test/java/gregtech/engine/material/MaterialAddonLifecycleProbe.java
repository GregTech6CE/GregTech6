package gregtech.engine.material;

import gregtech.api.addon.material.*;
import gregtech.api.addon.recipe.AddonCrucibleContributor;
import gregtech.api.addon.recipe.CrucibleReactionDeclaration;
import gregtech.api.addon.recipe.CrucibleReactionRemoval;
import gregtech.api.addon.worldgen.AddonWorldgenContributor;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.addon.worldgen.SmallOreDeclaration;
import gregtech.api.material.DataKey;
import gregtech.api.material.GTValues;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.MaterialDecompositionRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.PropertyKey;
import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.MaterialDefinitions;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** Isolated JVM fixture exercising actual addon discovery and publication. */
public final class MaterialAddonLifecycleProbe {
    private static final List<String> callbacks = new java.util.ArrayList<>();

    private static final String ORE_DIMENSION = "alpha_addon:probe";
    private static final MaterialProcessKey<String> PROCESS =
            MaterialProcessKey.single(new DataKey("alpha_addon", "probe"), String.class);
    private static final MaterialProcessKey<SpecialProcessValue> SPECIAL =
            MaterialProcessKey.multiple(new DataKey("alpha_addon", "special"), SpecialProcessValue.class);
    private static final DataKey FLAG = new DataKey("alpha_addon", "probe_flag");
    private static final DataKey TAG = new DataKey("alpha_addon", "probe_tag");
    private static final MaterialGroupKey GROUP = new MaterialGroupKey(new DataKey("alpha_addon", "probe_group"));
    private static final PropertyKey<String> PROPERTY =
            new PropertyKey<>(new DataKey("alpha_addon", "probe_value"), String.class);

    public static final class Alpha implements AddonMaterialContributor, AddonWorldgenContributor {
        private boolean identified;
        private MaterialRegistrar retained;

        public String addonId() {
            if (identified) throw new AssertionError("Material contributor ID read twice");
            identified = true;
            return switch (System.getProperty("probe.scenario")) {
                case "bad_id" -> "!";
                case "reserved" -> "gt6ce";
                case "throw_id" -> throw new IllegalArgumentException("owner unavailable");
                case "duplicate" -> "beta_addon";
                default -> "alpha_addon";
            };
        }

        public List<MaterialDeclaration> materials() {
            if (!identified) throw new AssertionError("Material declarations read before addon ID");
            callbacks.add("alpha");
            return List.of(
                    MaterialDeclaration.builder("SharedMaterial")
                            .density(2)
                            .dust()
                            .build(),
                    MaterialDeclaration.builder("ProbeAlloy").dust().build(),
                    MaterialDeclaration.builder("ProbeRemoved").dust().build(),
                    MaterialDeclaration.builder("ProbeOre").ores().build(),
                    MaterialDeclaration.builder("BlueDiamond").dust().build(),
                    MaterialDeclaration.builder("GreenDiamond").dust().build(),
                    MaterialDeclaration.builder("RedDiamond").dust().build(),
                    MaterialDeclaration.builder("YellowDiamond").dust().build(),
                    MaterialDeclaration.builder("ManaDiamond").dust().build());
        }

        @Override
        public List<PrefixDeclaration> prefixes() {
            var materials = List.of("SharedMaterial");
            return List.of(
                    new PrefixDeclaration("probeDust", "", " Dust", GTValues.U, "dust", materials, Set.of()),
                    PrefixDeclaration.block("probeBlock", "", " Block", GTValues.U, "block", "blocks", materials));
        }

        @Override
        public List<OreVeinDeclaration> oreVeins() {
            callbacks.add("worldgen");
            return List.of(new OreVeinDeclaration(
                    "probe_vein", ORE_DIMENSION, 8, 64, 2, 1, 3, "ProbeOre", "Fe", "JasperRainforest", "Fe"));
        }

        @Override
        public List<SmallOreDeclaration> smallOres() {
            String material = switch (System.getProperty("probe.scenario")) {
                case "no_ore" -> "SharedMaterial";
                case "unknown_ore" -> "UnknownProbeMaterial";
                default -> "ProbeOre";
            };
            return List.of(new SmallOreDeclaration("probe_small", ORE_DIMENSION, 8, 64, 1, material));
        }

        @Override
        public void link() {
            if (!callbacks.equals(List.of("alloy", "alpha", "worldgen", "beta")))
                throw new AssertionError("Unexpected early callback order: " + callbacks);
            try {
                retained.registerForm("Iron", "dust");
                throw new AssertionError("Registrar remained open during link");
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().contains("closed")) throw expected;
            }
            if (!GregTechMaterials.resolve("Fe").orElseThrow().equals(new MaterialKey("Iron")))
                throw new AssertionError("Built-in aliases must resolve during addon linking");
            if (!GregTechMaterials.resolve("SharedMaterial").orElseThrow().equals(new MaterialKey("SharedMaterial")))
                throw new AssertionError("Addon materials must resolve during addon linking");
            if (GregTechMaterials.resolve("AnyIron").isPresent()
                    || GregTechMaterials.resolve("UnknownProbeMaterial").isPresent())
                throw new AssertionError("Link lookup must filter groups and unknown names");
            try {
                GregTechMaterials.catalog();
                throw new AssertionError("The catalog must stay unavailable during addon linking");
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().contains("LINKS")) throw expected;
            }
        }

        public void materialInfo(MaterialRegistrar registrar) {
            retained = registrar;
            for (String name : List.of("ProbeAlloy", "ProbeRemoved")) {
                var key = new MaterialKey(name);
                registrar.registerComposition(
                        key,
                        new MaterialComposition(
                                key,
                                2,
                                List.of(
                                        new MaterialComposition.Part("ProbeOre", GTValues.U),
                                        new MaterialComposition.Part("Copper", GTValues.U)),
                                true));
            }
            if ("bad_form".equals(System.getProperty("probe.scenario"))) registrar.registerForm("Iron", "Bad_prefix");
            registrar.registerProcess(
                    new MaterialKey("SharedMaterial"), PROCESS, MaterialProcessRule.anyForm("published"));
            if ("foreign_host".equals(System.getProperty("probe.scenario"))) {
                var iron = new MaterialKey("Iron");
                registrar.registerTagDeclaration(new MaterialTagDeclaration(TAG, Set.of()));
                registrar.registerTag(iron, TAG);
                registrar.registerGroup(new MaterialGroupDeclaration(GROUP, "Probe group", Set.of(iron), Set.of()));
                registrar.registerMetadata(new MaterialMetadataDeclaration(
                        "Iron",
                        MaterialMetadata.builder()
                                .flag(FLAG)
                                .property(PROPERTY, "published")
                                .build()));
                registrar.registerForm("Fe", "dust");
                registrar.registerForm(iron, new FormKey("dust"));
                registrar.registerComposition(
                        new MaterialKey("Iron"),
                        new MaterialComposition(
                                "Iron",
                                1,
                                List.of(new MaterialComposition.Part("Copper", gregtech.api.material.GTValues.U)),
                                false));
                registrar.registerProcess(
                        new MaterialKey("Iron"),
                        MaterialProcessKeys.DECOMPOSITION,
                        MaterialProcessRule.anyForm(new MaterialDecompositionRule(
                                java.util.Set.of(MaterialDecompositionRule.Route.CENTRIFUGE), List.of(), false)));
            }
            if (List.of("unknown", "foreign_host", "foreign_output").contains(System.getProperty("probe.scenario"))) {
                registrar.registerSpecialProcess(new SpecialProcessMethod(SPECIAL, "gt.recipe.bath", "probe.special"));
                var dust = new FormKey("dust");
                var output = new SpecialProcessValue.ItemOutput(
                        new MaterialKey(
                                "unknown".equals(System.getProperty("probe.scenario"))
                                        ? "UnknownOutput"
                                        : "foreign_host".equals(System.getProperty("probe.scenario"))
                                                ? "SharedMaterial"
                                                : "Iron"),
                        List.of(new SpecialProcessValue.FormCount(dust, 1)),
                        10000);
                var target =
                        new SpecialProcessValue.Target(java.util.Map.of(dust, 1), List.of(output), List.of(), 1, 20, 0);
                registrar.registerProcess(
                        new MaterialKey(
                                "foreign_host".equals(System.getProperty("probe.scenario"))
                                        ? "Iron"
                                        : "SharedMaterial"),
                        SPECIAL,
                        target.rule());
            }
        }
    }

    public static final class AlloyOnly implements AddonCrucibleContributor {
        public String addonId() {
            return "alloy_only";
        }

        public List<CrucibleReactionRemoval> crucibleRemovals() {
            return List.of(new CrucibleReactionRemoval("ProbeRemoved", List.of()));
        }

        public List<CrucibleReactionDeclaration> crucibleReactions() {
            callbacks.add("alloy");
            return List.of(new CrucibleReactionDeclaration(
                    "SharedMaterial",
                    2,
                    List.of(
                            new CrucibleReactionDeclaration.Part("Iron", 1),
                            new CrucibleReactionDeclaration.Part("Copper", 1))));
        }
    }

    public static final class Beta implements AddonMaterialContributor {
        public String addonId() {
            return "beta_addon";
        }

        public List<MaterialDeclaration> materials() {
            callbacks.add("beta");
            return List.of(MaterialDeclaration.builder("SharedMaterial")
                    .density(Boolean.getBoolean("probe.conflict") ? 3 : 2)
                    .dust()
                    .build());
        }
    }

    private static void expectUnpublished(Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("Operation requiring prefixes succeeded before DATA");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("DATA")) throw expected;
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("probe.scenario", args[0]);
        System.setProperty("probe.conflict", args[0]);
        ModData.bindPresence(id -> false);
        expectUnpublished(GTMaterialRegistry::init);
        expectUnpublished(() -> PrefixRegistry.byName("dust"));
        expectUnpublished(() -> BlockPrefixRegistry.byName("blockIngot"));
        var dustPrefix = MaterialPrefix.dust;
        var ingotBlock = MaterialPrefixes.blockIngot.getBlockDelegate();
        expectUnpublished(PrefixRegistry::addonPrefixes);
        expectUnpublished(BlockPrefixRegistry::all);
        expectUnpublished(MaterialPrefixes::all);
        expectUnpublished(() -> MaterialPrefix.defineAddon(
                "dust", "Dust", "", " Dust", GTValues.U, "alpha_addon", "dust", material -> true));
        expectUnpublished(() -> BlockMaterialPrefix.defineAddon(
                "blockIngot", "Block", "", " Block", GTValues.U, "alpha_addon", "block", "blocks", material -> true));
        MaterialPrefixes.bootstrap();
        if (args[0].equals("missing_catalog_file") || args[0].equals("invalid_catalog_file")) {
            expectCatalogFailure(
                    args[0].equals("missing_catalog_file")
                            ? "elements/probe.json: missing resource"
                            : "elements/probe.json (Probe): id");
            return;
        }
        if (args[0].equals("false")) {
            MaterialDefinitions.declarations();
            if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.DEFINITIONS
                    || GTMaterialRegistry.get("Iron").isValid())
                throw new AssertionError("Reading the directory installed materials before bootstrap");
        }
        if (PrefixRegistry.byName("dust") != dustPrefix
                || BlockPrefixRegistry.byName("blockIngot") != ingotBlock
                || PrefixRegistry.byName("casingSmall") != MaterialPrefix.itemCasing)
            throw new AssertionError("DATA must publish the declared item and block prefixes and their aliases");
        var directory = Files.createTempDirectory("gt6ce-addon-probe");
        var service = directory.resolve("META-INF/services/" + AddonMaterialContributor.class.getName());
        Files.createDirectories(service.getParent());
        Files.writeString(service.resolveSibling(AddonWorldgenContributor.class.getName()), Alpha.class.getName());
        Files.writeString(service.resolveSibling(AddonCrucibleContributor.class.getName()), AlloyOnly.class.getName());
        Files.writeString(service, Beta.class.getName() + "\n" + Alpha.class.getName() + "\n");
        try (var loader = new java.net.URLClassLoader(
                new java.net.URL[] {directory.toUri().toURL()}, MaterialAddonLifecycleProbe.class.getClassLoader())) {
            run(args, loader);
        }
    }

    private static void expectCatalogFailure(String message) {
        try {
            GTMaterialRegistry.init();
            throw new AssertionError("Invalid bundled catalog was accepted");
        } catch (ExceptionInInitializerError error) {
            if (!(error.getCause() instanceof IllegalArgumentException cause)
                    || !cause.getMessage().contains(message)
                    || !(cause.getCause() instanceof IllegalArgumentException)) throw error;
        }
        if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.FAILED)
            throw new AssertionError("Catalog failure did not close registration");
        for (Runnable retry : List.<Runnable>of(GTMaterialRegistry::init, () -> GTMaterialRegistry.get("Iron"))) {
            try {
                retry.run();
                throw new AssertionError("Failed catalog accepted a retry or lookup");
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().contains("previously failed")) throw expected;
            }
        }
    }

    private static void run(String[] args, ClassLoader loader) {
        String expectedFailure = switch (args[0]) {
            case "bad_id", "reserved", "throw_id", "bad_form", "duplicate" -> Alpha.class.getName();
            case "true" -> "density";
            case "unknown" -> "Unknown special process output";
            case "no_ore" -> "material 'SharedMaterial' has no ore";
            case "unknown_ore" -> "uses unknown material 'UnknownProbeMaterial'";
            default -> null;
        };
        if (expectedFailure != null) {
            try {
                GTMaterialRegistry.init(loader);
                throw new AssertionError("invalid addon declarations were accepted");
            } catch (RuntimeException expected) {
                if (!expected.getMessage().contains(expectedFailure)) throw expected;
                if (expectedFailure.equals(Alpha.class.getName())) {
                    if (!expected.getMessage().contains(AddonMaterialContributor.class.getName())) throw expected;
                    if (!args[0].equals("duplicate") && !(expected.getCause() instanceof IllegalArgumentException))
                        throw expected;
                    if (!args[0].equals("bad_form") && !callbacks.isEmpty())
                        throw new AssertionError("Invalid owner triggered declarations");
                }
            }
            if ((args[0].equals("no_ore") || args[0].equals("unknown_ore"))
                    && (!OreSourceCatalog.current().veins(ORE_DIMENSION).isEmpty()
                            || !OreSourceCatalog.current()
                                    .smallOres(ORE_DIMENSION)
                                    .isEmpty()))
                throw new AssertionError("A rejected small ore must not publish the preceding vein");
            if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.FAILED)
                throw new AssertionError("failed material initialization became visible");
            try {
                MaterialViews.catalog();
                throw new AssertionError("failed catalog was exposed");
            } catch (IllegalStateException expected) {
            }
            return;
        }
        GTMaterialRegistry.init(loader);
        var items = PrefixRegistry.all();
        var blocks = BlockPrefixRegistry.all();
        if (items.get(items.size() - 1) != PrefixRegistry.byName("probeDust")
                || blocks.get(blocks.size() - 1) != BlockPrefixRegistry.byName("probeBlock"))
            throw new AssertionError("Addon prefixes must follow the built-in item and block prefixes");
        if (CrucibleReactions.allRecipes().stream()
                .noneMatch(row -> row.output() == GTMaterialRegistry.get("SharedMaterial") && row.yield() == 2))
            throw new AssertionError("A recipe-only service must resolve another addon's material");
        var outputs = CrucibleReactions.allRecipes().stream()
                .map(row -> row.output().getName())
                .toList();
        if (outputs.indexOf("ProbeAlloy") <= outputs.indexOf("SharedMaterial") || outputs.contains("ProbeRemoved"))
            throw new AssertionError("Crucible rows must apply explicit declarations, derived rows, then removals");
        var ore = GTMaterialRegistry.get("ProbeOre");
        var veins = OreSourceCatalog.current().veins(ORE_DIMENSION);
        var smallOres = OreSourceCatalog.current().smallOres(ORE_DIMENSION);
        if (veins.size() != 1
                || veins.get(0).top() != ore
                || veins.get(0).bottom() != GTMaterialRegistry.get("Iron")
                || veins.get(0).between() != GTMaterialRegistry.get("RainforestJasper")
                || smallOres.size() != 1
                || smallOres.get(0).material() != ore)
            throw new AssertionError("Ore publication must resolve addon ore forms and built-in aliases");
        if (!GregTechMaterials.resolve("Fe").equals(GregTechMaterials.catalog().resolve("Fe")))
            throw new AssertionError("The ready lookup must agree with the published catalog");
        var material = GTMaterialRegistry.get("SharedMaterial");
        var dust = MaterialItemDefinitions.all().stream()
                .filter(item -> item.material() == material && item.prefix() == MaterialPrefix.dust)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Addon dust declaration did not generate a dust item"));
        if (!dust.namespace().equals("alpha_addon") || !dust.itemId().equals("dust_sharedmaterial"))
            throw new AssertionError("Addon dust declaration changed the item's registry ID");
        if (AddonMaterials.owners(material).equals(List.of("alpha_addon", "beta_addon")) == false)
            throw new AssertionError("shared material owners were not merged");
        var retiredDiamondNames = Set.of("BlueDiamond", "GreenDiamond", "RedDiamond", "YellowDiamond", "ManaDiamond");
        for (String diamond : retiredDiamondNames) {
            var addonDiamond = GTMaterialRegistry.get(diamond);
            if (!addonDiamond.isValid())
                throw new AssertionError("Addon diamond material did not register: " + diamond);
            boolean hijacked = gregtech.content.recipe.ImplosionRecipeRows.GEMS.stream()
                    .anyMatch(row -> GTMaterialRegistry.get(row.input()) == addonDiamond);
            if (hijacked) throw new AssertionError("ImplosionRecipeRows hijacked addon material: " + diamond);
        }
        if (gregtech.content.recipe.ImplosionRecipeRows.GEMS.stream()
                .noneMatch(row -> GTMaterialRegistry.get(row.input()) == GTMaterialRegistry.get("PinkDiamond")))
            throw new AssertionError("ImplosionRecipeRows must retain built-in PinkDiamond");
        var rules = GregTechMaterials.find("SharedMaterial").orElseThrow().processes(PROCESS);
        if (rules.size() != 1 || !rules.get(0).value().equals("published"))
            throw new AssertionError("addon process was not published");
        if (args[0].equals("foreign_host") || args[0].equals("foreign_output")) {
            var host = new MaterialKey(args[0].equals("foreign_host") ? "Iron" : "SharedMaterial");
            if (GregTechMaterials.find(host).orElseThrow().processes(SPECIAL).size() != 1)
                throw new AssertionError("special process was not published for " + host);
        }
        if (args[0].equals("foreign_host")) {
            var iron = GregTechMaterials.find("Fe").orElseThrow();
            if (GregTechMaterials.find(new MaterialKey("Iron")).orElseThrow() != iron
                    || !iron.name().equals("Iron")
                    || iron.color() != iron.info().color())
                throw new AssertionError("alias and key did not resolve to the same material");
            if (!iron.flags().contains(FLAG)
                    || !iron.property(PROPERTY).orElseThrow().equals("published"))
                throw new AssertionError("metadata on existing material was not published");
            var catalog = GregTechMaterials.catalog();
            if (!iron.hasTag(TAG)
                    || !catalog.members(TAG).contains(iron.key())
                    || !catalog.group(GROUP).orElseThrow().members().equals(Set.of(iron.key())))
                throw new AssertionError("typed tag and group were not published");
            if (iron.processes(MaterialProcessKeys.DECOMPOSITION).size() != 1)
                throw new AssertionError("decomposition on existing material was not published");
            if (!AddonMaterials.accepts(iron.key(), new FormKey("dust"))
                    || AddonMaterials.acceptedForms().size() != 1)
                throw new AssertionError("form on existing material was not accepted");
            if (GregTechMaterials.composition(new MaterialKey("Iron")).isEmpty())
                throw new AssertionError("composition on existing material was not published");
        }
    }
}

package gregtech.api.contracts;

import gregtech.api.addon.AddonLimits;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.addon.machine.BehaviorMachine;
import gregtech.api.addon.machine.CompressedGasTankDeclaration;
import gregtech.api.addon.machine.LayoutPart;
import gregtech.api.addon.material.MaterialDeclaration;
import gregtech.api.addon.material.PrefixDeclaration;
import gregtech.api.addon.material.SmeltingTargetDeclaration;
import gregtech.api.addon.pipe.FluidPipeDeclaration;
import gregtech.api.addon.pipe.ItemPipeDeclaration;
import gregtech.api.addon.recipe.CrucibleContent;
import gregtech.api.addon.recipe.MachineRecipeDocumentType;
import gregtech.api.addon.recipe.MachineRecipeDocumentTypes;
import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.addon.recipe.MachineRecipeType;
import gregtech.api.addon.recipe.RecipeMachine;
import gregtech.api.addon.recipe.RecipeTable;
import gregtech.api.addon.worldgen.BedrockOreDeclaration;
import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.addon.worldgen.SmallOreDeclaration;
import gregtech.api.energy.EnergyInput;
import gregtech.api.energy.EnergyType;
import gregtech.api.energy.GTVoltageTiers;
import gregtech.api.internal.InstalledService;
import gregtech.api.machine.BlockFace;
import gregtech.api.machine.MachineCasing;
import gregtech.api.machine.MachineFace;
import gregtech.api.machine.MachineFaceMasks;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialSentinels;
import gregtech.api.material.MaterialTextureSet;
import gregtech.api.material.MaterialToolHelper;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.material.process.OreProcessingRule;
import gregtech.api.mod.ModData;
import gregtech.api.multiblock.CellMatch;
import gregtech.api.multiblock.LayoutRepeat;
import gregtech.api.multiblock.StructureLayout;
import gregtech.api.multiblock.StructureRole;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.jar.JarFile;
import java.util.spi.ToolProvider;

/** Dependency-free consumer of the packaged API; deliberately has no host implementation. */
public final class ApiContracts {
    public static void main(String[] args) throws Exception {
        checkJarClosure();
        checkEnergyContracts();
        checkSharedValueContracts();
        checkInstalledServiceContracts();
        checkMachineTemplateContracts();
        checkUnifiedValidationContracts();
        checkMaterialContracts();
        MaterialViewContracts.check();
        checkMachineFaceMaskContracts();
        checkStructureLayoutContracts();
        StructurePatternContracts.check();
        checkWorldgenContracts();
        checkModDataContracts();
        checkMachineRecipeContracts();
        checkLocaleContracts();
        try {
            GregTechMaterials.resolve("Iron");
            throw new AssertionError("Host queries must fail before the runtime is bound");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("not installed"), "Missing host diagnostic");
        }
        System.out.println("Standalone API JAR and energy contracts passed");
    }

    private static void checkMachineRecipeContracts() {
        check(MachineRecipeType.ADDITION.equals("gt6ce:machine"), "Addition type id");
        check(MachineRecipeType.REMOVAL.equals("gt6ce:machine_removal"), "Removal type id");

        var addition = MachineRecipeDocuments.addition(Map.<String, Object>of(
                "map", "gt.recipe.crusher",
                "item_inputs", List.<Object>of(Map.<String, Object>of(
                        "material", "Steel", "form", "ingot", "count", 2L)),
                "item_outputs", List.<Object>of(Map.<String, Object>of(
                        "tag", "forge:gravel", "chance", 5000L)),
                "fluid_outputs", List.<Object>of(Map.<String, Object>of(
                        "tag", "forge:steam", "amount", 100L)),
                "eu_per_tick", 16L,
                "duration", 20L));
        check("Steel".equals(addition.itemInputs().get(0).material()), "Material form input");
        check("forge:gravel".equals(addition.itemOutputs().get(0).tag()), "Tag item output");
        check("forge:steam".equals(addition.fluidOutputs().get(0).tag()), "Tag fluid output");
        var canonical = MachineRecipeDocuments.canonical(addition);
        check(canonical.contains("\"material\":\"Steel\",\"form\":\"ingot\""), "Material form written");
        check(canonical.contains("\"tag\":\"forge:gravel\""), "Tag output written");

        var removal = MachineRecipeDocuments.removal(Map.<String, Object>of(
                "map", "gt.recipe.crusher",
                "item_outputs", List.<Object>of(Map.<String, Object>of("tag", "forge:gravel"))));
        check("forge:gravel".equals(removal.itemOutputs().get(0).tag()), "Removal tag output");
        check(MachineRecipeDocuments.canonical(removal).contains("\"tag\":\"forge:gravel\""),
                "Removal tag written");

        for (String id : List.of("gt6ce:machine", "gt6ce:custom", "gregtech6:custom", "minecraft:custom")) {
            reject(() -> MachineRecipeDocumentTypes.register(() -> id));
            check(MachineRecipeDocumentTypes.find(id) == null, "Reserved document type registered: " + id);
        }
        MachineRecipeDocumentType custom = () -> "test.addon-a:custom";
        MachineRecipeDocumentTypes.register(custom);
        check(MachineRecipeDocumentTypes.find(custom.id()) == custom, "Dotted and hyphenated namespace");

        MachineRecipeDocumentType documentType = () -> "test:contract";
        MachineRecipeDocumentTypes.register(documentType);
        check(MachineRecipeDocumentTypes.find("test:contract") == documentType, "Registered document type");
        check(MachineRecipeDocumentTypes.find("test:missing") == null, "Unknown document type");
        GregTechAddons.register(new GregTechAddon() {
            @Override
            public String id() {
                return "test_addon";
            }

            @Override
            public void onRecipesReady(Context context) {
                checkLateDocumentTypeRejected("test:during_dispatch");
            }
        });
        GregTechAddons.dispatchRecipesReady(new GregTechAddon.Context("forge", "1.20.1"));
        checkLateDocumentTypeRejected("test:after_dispatch");
        check(MachineRecipeDocumentTypes.find("test:contract") == documentType, "Dispatch preserves document types");
        check(Arrays.stream(MachineRecipeDocumentTypes.class.getMethods())
                        .noneMatch(method -> method.getName().equals("close") || method.getName().equals("resetForTesting")),
                "Registration is controlled by the host lifecycle");
    }

    private static void checkLateDocumentTypeRejected(String id) {
        try {
            MachineRecipeDocumentTypes.register(() -> id);
            throw new AssertionError("Late document type registration must fail");
        } catch (IllegalStateException expected) {
            // expected
        }
    }

    private static void checkJarClosure() throws Exception {
        Path artifact = Path.of(GTMaterial.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        check(artifact.toString().endsWith(".jar"), "Consumer must use the JAR, not main class directories");
        int classes = 0;
        try (var jar = new JarFile(artifact.toFile())) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.endsWith(".class")) continue;
                check(name.startsWith("gregtech/api/"), "Implementation leaked into API JAR: " + name);
                if (name.endsWith("package-info.class")) continue;
                Class<?> type = Class.forName(
                        name.substring(0, name.length() - 6).replace('/', '.'),
                        false,
                        ApiContracts.class.getClassLoader());
                // Resolve every signature against only the packaged library and the JDK.
                type.getDeclaredConstructors();
                type.getDeclaredMethods();
                type.getDeclaredFields();
                if (!name.startsWith("gregtech/api/internal/") && exposed(type.getModifiers()))
                    checkPublicSignatures(type);
                classes++;
            }
        }
        check(classes > 0, "API JAR has no classes");
        check(AddonLimits.class.getField("MAX_TIER").getInt(null) == 255, "Keep the legacy tier limit for compiled addons");
        checkMaterialDependencies(artifact);
    }

    /** Also inspect private state, supertypes and code references invisible to public signature checks. */
    static void checkMaterialDependencies(Path artifact) {
        var jdeps = ToolProvider.findFirst("jdeps").orElseThrow(() -> new IllegalStateException("JDK jdeps required"));
        var output = new StringWriter();
        var errors = new StringWriter();
        int status = jdeps.run(new PrintWriter(output), new PrintWriter(errors),
                "-verbose:class", "-filter:none", artifact.toString());
        check(status == 0, "jdeps failed: " + errors + output);
        boolean modelSeen = false;
        boolean declarationsSeen = false;
        for (String line : output.toString().lines().toList()) {
            String[] parts = line.strip().split("\\s+", 4);
            if (parts.length < 3 || !parts[1].equals("->")) continue;
            if (parts[0].startsWith("gregtech.api.material.")) {
                modelSeen = true;
                check(!parts[2].startsWith("gregtech.api.addon."), "Material model depends on addon SPI: " + line);
            } else if (parts[0].startsWith("gregtech.api.addon.material.")) {
                declarationsSeen = true;
                check(!parts[2].startsWith("gregtech.api.addon.recipe.")
                        && !parts[2].startsWith("gregtech.api.addon.worldgen."), "Mixed early services: " + line);
            }
        }
        check(modelSeen && declarationsSeen, "Missing material packages in jdeps output");
    }

    private static boolean exposed(int modifiers) {
        return Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers);
    }

    static void checkPublicSignatures(Class<?> type) {
        checkSignature(type, type.toGenericString());
        var parent = type.getGenericSuperclass();
        if (parent != null) checkSignature(type, parent.getTypeName());
        for (var contract : type.getGenericInterfaces()) checkSignature(type, contract.getTypeName());
        for (var method : type.getDeclaredMethods())
            if (exposed(method.getModifiers())) checkSignature(type, method.toGenericString());
        for (var constructor : type.getDeclaredConstructors())
            if (exposed(constructor.getModifiers())) checkSignature(type, constructor.toGenericString());
        for (var field : type.getDeclaredFields())
            if (exposed(field.getModifiers())) checkSignature(type, field.toGenericString());
    }

    private static void checkSignature(Class<?> owner, String signature) {
        check(!signature.contains("gregtech.api.internal."), "Host binding exposed by " + owner.getName() + ": " + signature);
        if (owner.getPackageName().startsWith("gregtech.api.material")) {
            check(!signature.contains("gregtech.api.addon."), "Material model depends on addon SPI: " + signature);
        } else if (owner.getPackageName().startsWith("gregtech.api.addon.material")) {
            check(!signature.contains("gregtech.api.addon.recipe.")
                    && !signature.contains("gregtech.api.addon.worldgen."), "Mixed early services: " + signature);
        }
    }

    private static void checkEnergyContracts() {
        check(EnergyType.of("Custom").name().equals("Custom"), "Extensible energy names must remain supported");
        check(EnergyType.of("*").equals(EnergyType.ANY), "Dynamic behavior energy must remain supported");
        check(EnergyType.known("steam") == EnergyType.STEAM, "Known names canonicalize");
        check(EnergyType.of("ordo") == EnergyType.ORDO, "Aspect names are known constants");
        for (String type : new String[] {null, "", "*", "Custom", " EU", "SU"})
            reject(() -> EnergyType.known(type));
        check(GTVoltageTiers.tierCount() == 16, "Sixteen voltage tiers");
        check(GTVoltageTiers.tierVoltage(1) == 32 && GTVoltageTiers.tierName(1).equals("LV"), "Tier 1 is LV at 32 V");
    }

    private static void checkInstalledServiceContracts() {
        InstalledService<String> service = new InstalledService<>();
        service.bind("first", "missing service", "already installed");
        check(service.get("missing service").equals("first"), "Bound service must be readable");
        try {
            service.bind("second", "missing service", "already installed");
            throw new AssertionError("A second bind must fail");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("first bound by"), "Duplicate bind must name the first binder");
            check(expected.getCause() != null, "Duplicate bind must carry the first binder stack");
        }
    }

    private static void checkSharedValueContracts() {
        EnergyInput input = EnergyInput.builder(EnergyType.EU, 32).build();
        check(
                input.withFaces(List.of(MachineFace.FRONT, MachineFace.TOP))
                                .faces()
                                .size()
                        == 2,
                "Resolved faces must be kept");
        reject(() -> input.withFaces(List.of(MachineFace.FRONT, MachineFace.FRONT)));
        EnergyInput zeroCapacity = EnergyInput.builder(EnergyType.EU, 32)
                .capacity(0)
                .faces(MachineFace.FRONT)
                .build();
        check(!zeroCapacity.capacitySpecified(), "Zero capacity is stored as unspecified");
        check(
                zeroCapacity.equals(zeroCapacity.withFaces(zeroCapacity.faces())),
                "withFaces must not change equality for a zero-capacity input");
        check(
                EnergyInput.builder(EnergyType.EU, 32).range(1, 4).build().rangeSpecified(),
                "A declared range is reported as specified");
        EnergyInput dynamic = EnergyInput.builder(EnergyType.EU, 32).anyType().build();
        check(dynamic.dynamic() && dynamic.type().wildcard(), "A dynamic input must use the wildcard type");
        reject(() -> EnergyInput.builder(EnergyType.ANY, 32).build());
        reject(() -> new EnergyInput(EnergyType.EU, 32, 0, 0, false, List.of(), 0, false, true, true));
        check(
                EnergyInput.builder(EnergyType.EU, 32)
                        .faces(MachineFace.FRONT, MachineFace.TOP)
                        .build()
                        .equals(EnergyInput.builder(EnergyType.EU, 32)
                                .faces(MachineFace.TOP, MachineFace.FRONT)
                                .build()),
                "Energy input faces must compare without order");

        MachineCasing casing = MachineCasing.builder("addon/casing", "iron").build();
        check(
                casing.resolve("addon_machine", true, 1).machineType().equals("addon_machine"),
                "Resolved machine type must be kept");
        reject(() -> casing.resolve("Bad Type!", true, -5));
    }

    private static void checkMachineTemplateContracts() {
        MachineCasing plain = MachineCasing.builder("addon_recipe", "iron").build();
        RecipeMachine valid = RecipeMachine.builder(plain)
                .energy(EnergyInput.builder(EnergyType.EU, 32).build())
                .recipeMap("test_map")
                .build();
        check(valid.casing().machineType().equals("addon_recipe"), "Recipe machine keeps the id as machine type");
        RecipeMachine zeroCapacity = RecipeMachine.builder(plain)
                .energy(EnergyInput.builder(EnergyType.EU, 32).capacity(0).build())
                .recipeMap("test_map")
                .build();
        check(
                zeroCapacity.casing().machineType().equals("addon_recipe"),
                "A zero capacity is unset for a recipe machine");

        MachineCasing tiered =
                MachineCasing.builder("addon_tiered", "iron").tier(0).build();
        reject(() -> RecipeMachine.builder(tiered)
                .energy(EnergyInput.builder(EnergyType.EU, 32).build())
                .recipeMap("test_map")
                .build());
        reject(() -> RecipeMachine.builder(plain)
                .energy(EnergyInput.builder(EnergyType.EU, 0).build())
                .recipeMap("test_map")
                .build());
        reject(() -> RecipeMachine.builder(plain)
                .energy(EnergyInput.builder(EnergyType.EU, AddonLimits.MAX_PER_TICK + 1)
                        .build())
                .recipeMap("test_map")
                .build());
        reject(() -> RecipeMachine.builder(plain)
                .energy(EnergyInput.builder(EnergyType.EU, 32).range(64, 128).build())
                .recipeMap("test_map")
                .build());

        try {
            RecipeMachine.builder(MachineCasing.builder("addon/slash", "iron").build())
                    .energy(EnergyInput.builder(EnergyType.EU, 32).build())
                    .recipeMap("test_map")
                    .build();
            throw new AssertionError("A slash id must fail without an explicit machine type");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("machineType("), "Slash ids should point at machineType(...)");
        }

        try {
            BehaviorMachine.builder(MachineCasing.builder("addon/slash_behavior", "iron")
                            .build())
                    .energy(EnergyInput.builder(EnergyType.EU, 32).build())
                    .gui("gt6ce:textures/gui/test.png")
                    .build();
            throw new AssertionError("A behavior slash id must fail without an explicit machine type");
        } catch (IllegalArgumentException expected) {
            check(
                    expected.getMessage().contains("machineType("),
                    "Behavior slash ids should point at machineType(...)");
        }
    }

    private static void checkUnifiedValidationContracts() {
        for (String bad : new String[] {"iron ingot", "gt:iron", ""}) {
            reject(() -> MachineCasing.builder("addon_machine", bad).build());
            reject(() -> LayoutPart.builder("part", bad).hardness(1).build());
            reject(() -> new ItemPipeDeclaration("fast", bad, 4, 1));
            reject(() -> new FluidPipeDeclaration("fast", bad, 1, true, true, true, true, 0, 0));
            reject(() -> new CompressedGasTankDeclaration("tank", bad, 1, true, true, true));
        }

        reject(() ->
                RecipeTable.machine("test_map").title("Test").gui("test.png").build());
        reject(() -> RecipeTable.machine("test_map").title("Test").gui(null).build());
        reject(() -> BehaviorMachine.builder(
                        MachineCasing.builder("addon_behavior", "iron").build())
                .energy(EnergyInput.builder(EnergyType.EU, 32).build())
                .gui("test.png")
                .build());

        reject(() -> new SmeltingTargetDeclaration("Iron", "Steel", 1));
        reject(() -> new SmeltingTargetDeclaration(null, "Steel", GTValues.U));
        check(
                new SmeltingTargetDeclaration("Iron", "Steel", GTValues.U4).amount() == GTValues.U4,
                "Smelting targets may use fractions down to U72");

        reject(() -> new PrefixDeclaration(
                "ingot", null, " Ingot", GTValues.U, "material/ingot", List.of("Iron"), Set.of()));
        reject(() -> new PrefixDeclaration("ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("Iron"), null));
        reject(() -> new PrefixDeclaration(
                "ingot", "", " Ingot", GTValues.U, "material/ingot", List.of("Iron"), Set.of(), null));
        reject(() -> new MaterialDeclaration(new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, null, Set.of(), List.of()));
        reject(() -> new MaterialDeclaration(new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, "", Set.of(), null));
        reject(() ->
                LayoutPart.builder("part", "Iron").hardness(1).texture(null).build());
        reject(() -> new MaterialKey(" Iron"));
        reject(() -> new CrucibleContent(null, 0, 0));
        reject(() -> new GregTechMaterials.StackComposition(null, List.of()));
        reject(() -> new GregTechMaterials.StackComposition("", null));
        reject(() -> GregTechMaterials.StackComposition.of(null, List.of()));
        reject(() -> new GTMaterial(1, "Test", "Test", 0xFFFFFF).setTooltipChemical(null));
        reject(() -> RecipeMachine.builder(
                        MachineCasing.builder("addon_recipe", "iron").build())
                .structureKeys(null));
        reject(() -> EnergyInput.builder(EnergyType.EU, 32).faces((List<MachineFace>) null));
    }

    private static void checkMaterialContracts() {
        MaterialDeclaration declared = MaterialDeclaration.builder("TestMaterial")
                .dust()
                .metal()
                .oreByproducts("Iron", "Nickel")
                .build();
        check(declared.has(MaterialDeclaration.Feature.DUST), "A declared feature must be stored");
        check(declared.features().contains(MaterialDeclaration.Feature.ORES), "Ore byproducts must imply ORES");
        check(
                MaterialDeclaration.builder("TestMaterial").build().features().isEmpty(),
                "A material with no forms is valid");
        reject(() -> new MaterialDeclaration(new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, "", null, List.of()));
        reject(() ->
                new MaterialDeclaration(new MaterialKey("TestMaterial"), "Test", 0xFFFFFF, 0, 0, 1, "", Set.of(), List.of(new MaterialKey("Iron"))));
        reject(() -> MaterialDeclaration.builder("TestMaterial").gas().liquid().build());
        reject(() -> new MaterialDeclaration(new MaterialKey("TestMaterial"),
                "Test",
                0xFFFFFF,
                0,
                0,
                1,
                "",
                Set.of(MaterialDeclaration.Feature.GAS, MaterialDeclaration.Feature.LIQUID),
                List.of()));

        GTMaterial material = new GTMaterial(1, "Test", "Test", 0xFFFFFF);
        check(
                material.tool().equals(new gregtech.api.material.MaterialToolProfile(0, 1F, 0, 0)),
                "A material exposes a read-only default tool profile");
        check(GregTechMaterials.tool(new MaterialKey("Test")).isEmpty(), "An unavailable tool index must be empty");
        check(
                MaterialToolHelper.profile(new MaterialKey("Test")).isEmpty(),
                "Unknown or unavailable material tool queries must be empty");
        var ore = new OreProcessingRule(List.of(), 1, Byte.MAX_VALUE);
        check(ore.oreMultiplier() == 1 && ore.processingMultiplier() == Byte.MAX_VALUE,
                "Ore processing supports both bounds");
        for (int multiplier : new int[] {0, 200, 256, Integer.MAX_VALUE}) {
            reject(() -> new OreProcessingRule(List.of(), multiplier, 1));
            reject(() -> new OreProcessingRule(List.of(), 1, multiplier));
        }

        GTMaterial alias = new GTMaterial(2, "Alias", "Alias", 0xFFFFFF);
        GTMaterial canonical = new GTMaterial(3, "Canonical", "Canonical", 0xFFFFFF);
        gregtech.api.material.MaterialInfoTestHost.reset(material, alias, canonical);
        gregtech.api.material.MaterialInfoTestHost.setProcess(
                material, MaterialProcessKeys.CRUSHING, new MaterialTarget(new MaterialKey("Alias"), GTValues.U));
        alias.setRegistration(canonical);
        check(
                material.getTargetCrushingMaterial() == canonical,
                "Material links must resolve after a later registration");
        reject(() -> material.setStats(-1, 1000, 1));
        reject(() -> material.setStats(300, 1000, Float.NaN));

        check(
                new MaterialComposition.Part("Iron", GTValues.U9).amount() == GTValues.U9,
                "Composition parts may use fractions down to U72");
        reject(() -> new MaterialComposition.Part("Iron", GTValues.U72 - 1));
        check(
                new MaterialComposition(
                                        "TestMaterial",
                                        1,
                                        List.of(new MaterialComposition.Part("Iron", GTValues.U4)),
                                        false)
                                .parts()
                                .get(0)
                                .amount()
                        == GTValues.U4,
                "Non-crucible compositions may use fractional parts");
        reject(() -> new MaterialComposition(
                "TestMaterial", 1, List.of(new MaterialComposition.Part("Iron", GTValues.U4)), true));

        check(
                new PrefixDeclaration(
                                        "dustTinyAddon",
                                        "Tiny ",
                                        " Dust",
                                        GTValues.U9,
                                        "dust_tiny",
                                        List.of("Iron"),
                                        Set.of())
                                .amount()
                        == GTValues.U9,
                "Prefix amounts may use fractions down to U72");
        reject(() -> new PrefixDeclaration(
                "dustTinyAddon", "Tiny ", " Dust", GTValues.U72 - 1, "dust_tiny", List.of("Iron"), Set.of()));

        try {
            MaterialSentinels.INVALID.setStats(1, 2, 3);
            throw new AssertionError("Frozen sentinels must reject mutation");
        } catch (IllegalStateException expected) {
            // Expected.
        }
    }

    private static void checkMachineFaceMaskContracts() {
        MachineFaceMasks masks = MachineFaceMasks.builder()
                .itemIn(MachineFace.TOP)
                .itemOut(MachineFace.BOTTOM)
                .itemAutoIn(null)
                .build();
        check(masks.itemInputs().contains(MachineFace.TOP), "Faces must be stored");
        check(masks.itemAutoInput() == null, "An automatic face may be absent");
        check(MachineFaceMasks.ALL_SIDES.energyInputs().size() == 6, "All sides enable every energy face");
        for (int index = 0; index < 6; index++) {
            check(BlockFace.of(index).index() == index, "Block faces keep the Direction ordinal");
        }
        reject(() -> BlockFace.of(-1));
        reject(() -> BlockFace.of(6));
        reject(() -> MachineFaceMasks.builder().itemIn((MachineFace) null));
    }

    private static void checkStructureLayoutContracts() {
        CellMatch casing = CellMatch.part("casing");
        LayoutRepeat tower = LayoutRepeat.builder("tower", 0, 1, -1)
                .cell(1, 0, 0, casing, StructureRole.CASING)
                .build();

        StructureLayout capped = StructureLayout.builder("test_tower")
                .cell(1, 3, 0, casing, StructureRole.CASING)
                .repeat(tower)
                .build();
        check(capped.repeats().size() == 1, "An unbounded repeat may sit below a fixed cap");

        reject(() -> StructureLayout.builder("test_tower")
                .cell(1, 0, 0, casing, StructureRole.CASING)
                .repeat(tower)
                .build());

        LayoutRepeat minimumThree = LayoutRepeat.builder("tower", 0, 3, -1)
                .cell(1, 0, 0, casing, StructureRole.CASING)
                .build();
        reject(() -> StructureLayout.builder("test_tower_min")
                .cell(1, 1, 0, casing, StructureRole.CASING)
                .repeat(minimumThree)
                .build());

        LayoutRepeat bounded = LayoutRepeat.builder("tower", 0, 1, 3)
                .cell(1, 0, 0, casing, StructureRole.CASING)
                .build();
        reject(() -> StructureLayout.builder("test_bounded")
                .cell(1, 2, 0, casing, StructureRole.CASING)
                .repeat(bounded)
                .build());
    }

    private static void checkWorldgenContracts() {
        var vein = new OreVeinDeclaration(
                "test_vein", "example:custom_dimension", 1, 64, 1, 1, 1, "Iron", "Iron", "Iron", "Iron");
        check(vein.dimension().equals("example:custom_dimension"), "Custom vein dimensions are accepted");
        reject(() -> new OreVeinDeclaration("test_vein", "example", 1, 64, 1, 1, 1, "Iron", "Iron", "Iron", "Iron"));
        reject(() -> new OreVeinDeclaration(
                "test_vein", "example:custom_dimension", -1, 64, 1, 1, 1, "Iron", "Iron", "Iron", "Iron"));

        var ore = new SmallOreDeclaration("test_small", "example:custom_dimension", 1, 64, 1, "Iron");
        check(ore.dimension().equals("example:custom_dimension"), "Custom small-ore dimensions are accepted");
        reject(() -> new SmallOreDeclaration("test_small", "Bad Dimension!", 1, 64, 1, "Iron"));
        check(vein.coordinates() == HeightCoordinates.LEGACY && ore.coordinates() == HeightCoordinates.LEGACY,
                "Existing declarations keep legacy height coordinates");
        var single = new OreVeinDeclaration("single", vein.dimension(), -38, -38, 1, 1, 1,
                "Iron", "Iron", "Iron", "Iron", HeightCoordinates.ABSOLUTE);
        check(single.minY() == -38 && single.maxY() == -38, "Absolute veins accept a single negative Y");
        check(vein.hostRocks().isEmpty() && single.hostRocks().isEmpty(), "Legacy and 12-arg veins default to unrestricted hosts");
        var hosted = single.withHostRocks("Basalt", "Komatiite", "Basalt");
        check(hosted.hostRocks().equals(List.of("Basalt", "Komatiite")), "Host rocks preserve first-entry order and deduplicate");
        reject(() -> single.withHostRocks("bad host!"));
        reject(() -> new OreVeinDeclaration("bad_hosts", vein.dimension(), -38, -38, 1, 1, 1,
                "Iron", "Iron", "Iron", "Iron", HeightCoordinates.ABSOLUTE, List.of("")));
        var small = new SmallOreDeclaration("single", ore.dimension(), -38, -38, 1, "Iron", HeightCoordinates.ABSOLUTE);
        check(small.minY() == -38 && small.maxY() == -38, "Absolute small ores accept a single negative Y");
        reject(() -> new SmallOreDeclaration("inverted", ore.dimension(), -37, -38, 1, "Iron", HeightCoordinates.ABSOLUTE));

        var bedrock = new BedrockOreDeclaration("adamantine", "planets:mars", "Adamantine", 8000);
        check(bedrock.dimension().equals("planets:mars") && bedrock.indicatorFlower() == null,
                "Bedrock ore declarations accept custom dimensions and optional indicator flowers");
        var bareFlower = new BedrockOreDeclaration("mars_copper", "planets:mars", "Copper", 4000, "flower_orechid");
        check("gt6ce:flower_orechid".equals(bareFlower.indicatorFlower()),
                "Bare indicator flowers normalize to the gt6ce namespace");
        var customFlower = new BedrockOreDeclaration("mars_gold", "planets:mars", "Gold", 16000, "planets:mars_flower");
        check("planets:mars_flower".equals(customFlower.indicatorFlower()),
                "Full resource-location indicator flowers are preserved");
        reject(() -> new BedrockOreDeclaration("zero", "planets:mars", "Iron", 0));
        reject(() -> new BedrockOreDeclaration("bad_flower", "planets:mars", "Iron", 1000, "Not A Flower!"));
    }

    private static void checkModDataContracts() throws InterruptedException {
        ModData.bindPresence(id -> true);
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            ModData mod = new ModData("IronMod", "Iron Mod");
            check(ModData.MODS.get("ironmod") == mod, "Lowercase mod keys must not depend on the default locale");
            check(ModData.MODS.get("IronMod") == mod, "Mixed-case lookups must resolve to the same mod");
            check(
                    ModData.MODS.values().stream().filter(value -> value == mod).count() == 1,
                    "A mixed-case mod must occupy exactly one registry entry");
            check(
                    ModData.MODS.values().stream().distinct().count() == ModData.MODS.size(),
                    "MODS must not expose duplicate mods");
            try {
                new ModData("ironmod", "Iron Mod Duplicate");
                throw new AssertionError("Case-insensitive duplicate mod ids must be rejected");
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("already registered"), "Missing duplicate-id diagnostic");
            }
            check(ModData.of("ironmod", "Ignored Name") == mod, "of() must return the declared mod ignoring case");
            check(ModData.of("IronMod", "Ignored Name") == mod, "Repeated of() calls must return the same mod");
        } finally {
            Locale.setDefault(previous);
        }
        ModData referenced = ModData.of("ReferencedMod", "Referenced Mod");
        check(ModData.of("referencedmod", "Other Name") == referenced, "of() must create one entry per id");
        check(referenced.name.equals("Referenced Mod"), "of() must keep the first registered name");
        try {
            new ModData("referencedmod", "Referenced Mod Duplicate");
            throw new AssertionError("Declaring an id registered by of() must fail");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("already registered"), "Missing of() duplicate-id diagnostic");
        }
        int threadCount = 4;
        ModData[] shared = new ModData[threadCount];
        CountDownLatch start = new CountDownLatch(1);
        Thread[] ofWorkers = new Thread[threadCount];
        for (int t = 0; t < threadCount; t++) {
            int slot = t;
            ofWorkers[t] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
                shared[slot] = ModData.of("SharedMod", "Shared Mod");
            });
        }
        for (Thread worker : ofWorkers) worker.start();
        start.countDown();
        for (Thread worker : ofWorkers) worker.join();
        for (ModData value : shared) {
            check(value != null && value == shared[0], "Concurrent of() calls must return one mod");
        }
        int before = ModData.MODS.size();
        int threads = 4;
        int perThread = 250;
        Thread[] workers = new Thread[threads];
        for (int t = 0; t < threads; t++) {
            int base = t * perThread;
            workers[t] = new Thread(() -> {
                for (int i = 0; i < perThread; i++) new ModData("mod" + (base + i), "Mod " + (base + i));
            });
        }
        for (Thread worker : workers) worker.start();
        for (Thread worker : workers) worker.join();
        check(ModData.MODS.size() == before + threads * perThread, "Concurrent mod construction must not lose entries");
        try {
            ModData.MODS.clear();
            throw new AssertionError("MODS must be read-only");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }
        try {
            ModData.bindPresence(id -> true);
            throw new AssertionError("Rebinding mod presence must fail");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("already bound"), "Missing rebind diagnostic");
            check(expected.getMessage().contains("first bound by"), "Rebind must name the first binder");
            check(expected.getCause() != null, "Rebind must carry the first binder's stack");
        }
    }

    private static void checkLocaleContracts() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            check(
                    MaterialTextureSet.FIERY.folder().equals("fiery"),
                    "Texture folders must not depend on the default locale");
            check(
                    MaterialTextureSet.LIGNITE.folder().equals("lignite"),
                    "Texture folders must not depend on the default locale");
            check(
                    new GTMaterial(1, "Iron", "Iron", 0xFFFFFF)
                            .getTranslationKey()
                            .equals("material.gt6ce.iron"),
                    "Translation keys must not depend on the default locale");
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static void reject(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Invalid input was accepted");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

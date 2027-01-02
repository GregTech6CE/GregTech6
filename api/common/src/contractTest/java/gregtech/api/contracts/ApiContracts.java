package gregtech.api.contracts;

import gregtech.api.addon.AddonLimits;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.addon.material.AddonMaterialContributor;
import gregtech.api.addon.material.MaterialDeclaration;
import gregtech.api.addon.material.MaterialGroupDeclaration;
import gregtech.api.addon.material.MaterialMetadataDeclaration;
import gregtech.api.addon.material.MaterialProcessDeclaration;
import gregtech.api.addon.material.MaterialRegistrar;
import gregtech.api.addon.material.MaterialTagDeclaration;
import gregtech.api.addon.recipe.MachineRecipeDocumentType;
import gregtech.api.addon.recipe.MachineRecipeDocumentTypes;
import gregtech.api.internal.AddonRuntime;
import gregtech.api.internal.InstalledService;
import gregtech.api.material.DataKey;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialToolHelper;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.group.MaterialGroup;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.MaterialProperties;
import gregtech.api.mod.ModData;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.spi.ToolProvider;

/**
 * Dependency-free external consumer of the packaged {@code gt6ce-api.jar}.
 *
 * <p>Runs in an isolated JVM with only the delivered API JAR and the JDK on the classpath to
 * verify JAR closure, public signature boundaries, {@code jdeps} package dependencies, cold-start
 * unbound host diagnostics, and addon SPI lifecycle registration.
 */
public final class ApiContracts {
    public interface LeakedParent extends AddonRuntime.Services {}

    public static class LeakedField {
        protected List<InstalledService<?>> bindings;
    }

    public static class HiddenField {
        private InstalledService<?> binding;
    }

    public static void main(String[] args) throws Exception {
        checkPublicSignatureGuard();
        checkJarClosure();
        checkUnboundHostContracts();
        checkPackagedMaterialSpiConsumer();
        checkAddonLifecycleContracts();
        System.out.println("Standalone API JAR consumer contracts passed");
    }

    private static void checkPublicSignatureGuard() {
        expectAssertionError(() -> checkPublicSignatures(LeakedParent.class), "Leaked internal superinterface");
        expectAssertionError(() -> checkPublicSignatures(LeakedField.class), "Leaked protected internal field");
        checkPublicSignatures(HiddenField.class);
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
                if (!name.startsWith("gregtech/api/internal/") && exposed(type.getModifiers())) {
                    checkPublicSignatures(type);
                }
                classes++;
            }
        }
        check(classes > 0, "API JAR has no classes");
        check(
                AddonLimits.class.getField("MAX_TIER").getInt(null) == 255,
                "Keep the legacy tier limit for compiled addons");
        checkMaterialDependencies(artifact);
    }

    /** Also inspect private state, supertypes and code references invisible to public signature checks. */
    static void checkMaterialDependencies(Path artifact) {
        var jdeps = ToolProvider.findFirst("jdeps")
                .orElseThrow(() -> new IllegalStateException("JDK jdeps required"));
        var output = new StringWriter();
        var errors = new StringWriter();
        int status = jdeps.run(
                new PrintWriter(output),
                new PrintWriter(errors),
                "-verbose:class",
                "-filter:none",
                artifact.toString());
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
                check(
                        !parts[2].startsWith("gregtech.api.addon.recipe.")
                                && !parts[2].startsWith("gregtech.api.addon.worldgen."),
                        "Mixed early services: " + line);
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
        for (var method : type.getDeclaredMethods()) {
            if (exposed(method.getModifiers())) checkSignature(type, method.toGenericString());
        }
        for (var constructor : type.getDeclaredConstructors()) {
            if (exposed(constructor.getModifiers())) checkSignature(type, constructor.toGenericString());
        }
        for (var field : type.getDeclaredFields()) {
            if (exposed(field.getModifiers())) checkSignature(type, field.toGenericString());
        }
    }

    private static void checkSignature(Class<?> owner, String signature) {
        check(
                !signature.contains("gregtech.api.internal."),
                "Host binding exposed by " + owner.getName() + ": " + signature);
        if (owner.getPackageName().startsWith("gregtech.api.material")) {
            check(!signature.contains("gregtech.api.addon."), "Material model depends on addon SPI: " + signature);
        } else if (owner.getPackageName().startsWith("gregtech.api.addon.material")) {
            check(
                    !signature.contains("gregtech.api.addon.recipe.")
                            && !signature.contains("gregtech.api.addon.worldgen."),
                    "Mixed early services: " + signature);
        }
    }

    private static void checkUnboundHostContracts() {
        expectIllegalState(() -> GregTechMaterials.resolve("Iron"), "not installed", "Unbound resolve diagnostic");
        expectIllegalState(GregTechMaterials::catalog, "not installed", "Unbound catalog diagnostic");
        expectIllegalState(
                () -> new ModData("unbound_mod", "Unbound Mod"),
                "not been bound",
                "Unbound mod presence diagnostic");
        check(GregTechMaterials.tool(new MaterialKey("Test")).isEmpty(), "An unavailable tool index must be empty");
        check(
                MaterialToolHelper.profile(new MaterialKey("Test")).isEmpty(),
                "Unknown or unavailable material tool queries must be empty");
    }

    private static void checkPackagedMaterialSpiConsumer() {
        check(Material.class.getConstructors().length == 0, "Public material constructor must not exist");
        var key = new MaterialKey("Iron");
        var metadata = MaterialMetadata.builder()
                .property(MaterialProperties.DENSITY, 7.874F)
                .tag(new DataKey("consumer", "metal_description"))
                .build();
        check(metadata.property(MaterialProperties.DENSITY).orElseThrow() == 7.874F, "Typed metadata property");
        var group = new MaterialGroup(
                new MaterialGroupKey(new DataKey("consumer", "iron_group")), "Iron group", Set.of(key));
        check(group.members().contains(key), "Material group member view");

        AddonMaterialContributor contributor = new AddonMaterialContributor() {
            @Override
            public String addonId() {
                return "consumer";
            }

            @Override
            public List<MaterialDeclaration> materials() {
                return List.of();
            }

            @Override
            public void materialInfo(MaterialRegistrar registrar) {
                registrar.registerMetadata(new MaterialMetadataDeclaration("Iron", metadata));
                registrar.registerTagDeclaration(
                        new MaterialTagDeclaration(new DataKey("consumer", "metal"), Set.of()));
                registrar.registerGroup(new MaterialGroupDeclaration(
                        new MaterialGroupKey(new DataKey("consumer", "iron_group")),
                        "Iron group",
                        Set.of(key),
                        Set.of()));
                registrar.registerProcess(new MaterialProcessDeclaration<>(
                        "Iron",
                        MaterialProcessKey.multiple(new DataKey("consumer", "inspection"), Boolean.class),
                        Set.of(new FormKey("dust")),
                        Boolean.TRUE));
            }
        };
        check("consumer".equals(contributor.addonId()), "Material contributor id");
    }

    private static void checkAddonLifecycleContracts() {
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
        check(
                Arrays.stream(MachineRecipeDocumentTypes.class.getMethods())
                        .noneMatch(method -> method.getName().equals("close")
                                || method.getName().equals("resetForTesting")),
                "Registration is controlled by the host lifecycle");
    }

    private static void checkLateDocumentTypeRejected(String id) {
        try {
            MachineRecipeDocumentTypes.register(() -> id);
            throw new AssertionError("Late document type registration must fail");
        } catch (IllegalStateException expected) {
            // Expected.
        }
    }

    private static void expectIllegalState(Runnable action, String expectedFragment, String message) {
        try {
            action.run();
            throw new AssertionError(message + " (expected IllegalStateException)");
        } catch (IllegalStateException expected) {
            check(
                    expected.getMessage() != null && expected.getMessage().contains(expectedFragment),
                    message + ": " + expected.getMessage());
        }
    }

    private static void expectAssertionError(Runnable action, String message) {
        try {
            action.run();
            throw new AssertionError(message + " (expected AssertionError)");
        } catch (AssertionError expected) {
            // Expected.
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

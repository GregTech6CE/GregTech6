package gregtech.content.block.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.resource.BuiltInPackResources;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.MaterialIconDefinitions;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.testjunit.VanillaTestBootstrap;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link BottleCrateBlock#frameTexture(GTMaterial, String, Predicate)} pack override and filter handling. */
class BottleCrateFrameTextureTest {
    private static final byte[] DUMMY_PNG = new byte[] {1};
    private static final String WOOD_TEXTURE = "gt6ce:block/iconsets/planks_treated";

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void bottleCrateUsesMountedPackOverrideInsteadOfClasspathOnly() {
        GTMaterial steel = new GTMaterial(1, "Steel", "Steel", 0x808080).setTextureSet(MaterialTextureSet.METALLIC);

        PackResources basePack = memoryPack(
                "test_crate_base", null, Map.of("textures/block/material_icons/dull/casingmachine.png", DUMMY_PNG));
        PackResources overridePack = memoryPack(
                "test_crate_override",
                null,
                Map.of("textures/block/material_icons/metallic/casingmachine.png", DUMMY_PNG));
        PackResources filterPack = memoryPack(
                "test_crate_filter",
                filterMcmeta("^textures/block/material_icons/metallic/casingmachine\\.png$"),
                Map.of());

        try (var overriddenManager =
                new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(basePack, overridePack))) {
            Set<String> icons = collectPngPaths(overriddenManager, "textures/block/material_icons");
            Predicate<String> probe =
                    MaterialIconDefinitions.selectMaterialProbe(overriddenManager.getNamespaces(), icons::contains);
            assertEquals(
                    "gt6ce:block/material_icons/metallic/casingmachine",
                    BottleCrateBlock.frameTexture(steel, WOOD_TEXTURE, probe),
                    "overridden steel bottle crate must use metallic/casingmachine");
            assertEquals(
                    WOOD_TEXTURE,
                    BottleCrateBlock.frameTexture(null, WOOD_TEXTURE, probe),
                    "wooden bottle crate must keep its wood frame texture");
        }

        try (var filteredManager =
                new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(basePack, overridePack, filterPack))) {
            Set<String> icons = collectPngPaths(filteredManager, "textures/block/material_icons");
            Predicate<String> probe =
                    MaterialIconDefinitions.selectMaterialProbe(filteredManager.getNamespaces(), icons::contains);
            assertEquals(
                    "gt6ce:block/material_icons/dull/casingmachine",
                    BottleCrateBlock.frameTexture(steel, WOOD_TEXTURE, probe),
                    "filtered steel bottle crate must fall back to dull/casingmachine");
        }
    }

    private static Set<String> collectPngPaths(ResourceManager manager, String directory) {
        Set<String> icons = new HashSet<>();
        manager.listResources(
                        directory,
                        id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())
                                && id.getPath().endsWith(".png"))
                .keySet()
                .forEach(id -> icons.add(id.getPath()));
        return icons;
    }

    private static byte[] filterMcmeta(String... blockedPaths) {
        StringBuilder blocks = new StringBuilder();
        for (int i = 0; i < blockedPaths.length; i++) {
            if (i > 0) blocks.append(',');
            blocks.append("{\"namespace\":\"")
                    .append(GregTechIdentity.REGISTRY_NAMESPACE)
                    .append("\",\"path\":\"")
                    .append(blockedPaths[i].replace("\\", "\\\\"))
                    .append("\"}");
        }
        String json = "{\"pack\":{\"pack_format\":15,\"description\":\"filter test\"}," + "\"filter\":{\"block\":["
                + blocks + "]}}";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static PackResources memoryPack(String id, @Nullable byte[] packMcmeta, Map<String, byte[]> files) {
        Map<ResourceLocation, byte[]> namespaced = new LinkedHashMap<>();
        files.forEach((rel, bytes) ->
                namespaced.put(ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, rel), bytes));
        return new InMemoryPack(BuiltInPackResources.descriptor(id), packMcmeta, namespaced);
    }

    private static final class InMemoryPack extends BuiltInPackResources {
        @Nullable
        private final byte[] packMcmeta;

        private final Map<ResourceLocation, byte[]> files;
        private final Set<String> namespaces;

        private InMemoryPack(
                BuiltInPackResources.Descriptor descriptor,
                @Nullable byte[] packMcmeta,
                Map<ResourceLocation, byte[]> files) {
            super(descriptor);
            this.packMcmeta = packMcmeta;
            this.files = Map.copyOf(files);
            Set<String> ns = new HashSet<>();
            this.files.keySet().forEach(id -> ns.add(id.getNamespace()));
            this.namespaces = Set.copyOf(ns);
        }

        @Override
        @Nullable
        public IoSupplier<InputStream> getRootResource(String... paths) {
            if (paths.length == 1 && "pack.mcmeta".equals(paths[0]) && packMcmeta != null) {
                return () -> new ByteArrayInputStream(packMcmeta);
            }
            return null;
        }

        @Override
        @Nullable
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
            if (type != PackType.CLIENT_RESOURCES) return null;
            byte[] bytes = files.get(id);
            return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (type != PackType.CLIENT_RESOURCES) return;
            String prefix = path.isEmpty() ? "" : path + "/";
            files.forEach((id, bytes) -> {
                if (id.getNamespace().equals(namespace) && id.getPath().startsWith(prefix)) {
                    output.accept(id, () -> new ByteArrayInputStream(bytes));
                }
            });
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.CLIENT_RESOURCES ? namespaces : Set.of();
        }

        @Override
        public void close() {}
    }
}

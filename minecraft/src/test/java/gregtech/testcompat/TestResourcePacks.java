package gregtech.testcompat;

import gregtech.bridge.resource.BuiltInPackResources;
import gregtech.engine.material.MaterialIconDefinitions;
import gregtech.engine.mod.GregTechIdentity;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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

/** In-memory client resources shared by headless rule tests and registry-backed GameTests. */
public final class TestResourcePacks {
    private TestResourcePacks() {}

    public static final List<String> SIX_WAY_HOPPER_IDS = List.of(
            "hopper_bronze",
            "hopper_steel",
            "hopper_tungsten",
            "queue_hopper_bronze",
            "queue_hopper_steel",
            "queue_hopper_tungsten");

    public static Predicate<String> crateFrameProbe(boolean filtered) {
        byte[] pixel = {1};
        PackResources basePack = memoryPack(
                "test_crate_base", null, Map.of("textures/block/material_icons/dull/casingmachine.png", pixel));
        PackResources overridePack = memoryPack(
                "test_crate_override", null, Map.of("textures/block/material_icons/metallic/casingmachine.png", pixel));
        var packs = new ArrayList<>(List.of(basePack, overridePack));
        if (filtered) {
            packs.add(memoryPack(
                    "test_crate_filter",
                    filterMcmeta("^textures/block/material_icons/metallic/casingmachine\\.png$"),
                    Map.of()));
        }
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, packs)) {
            var icons = collectPngPaths(manager, "textures/block/material_icons");
            return MaterialIconDefinitions.selectMaterialProbe(manager.getNamespaces(), icons::contains);
        }
    }

    public static ResourceLocation gtResource(String path) {
        return ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path);
    }

    public static Set<String> collectPngPaths(ResourceManager manager, String directory) {
        Set<String> icons = new HashSet<>();
        manager.listResources(
                        directory,
                        id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())
                                && id.getPath().endsWith(".png"))
                .keySet()
                .forEach(id -> icons.add(id.getPath()));
        return icons;
    }

    public static byte[] filterMcmeta(String... blockedPaths) {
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

    public static PackResources memoryPack(String id, @Nullable byte[] packMcmeta, Map<String, byte[]> files) {
        Map<ResourceLocation, byte[]> namespaced = new LinkedHashMap<>();
        files.forEach((rel, bytes) -> namespaced.put(gtResource(rel), bytes));
        return namespacedMemoryPack(id, packMcmeta, namespaced);
    }

    public static PackResources namespacedMemoryPack(
            String id, @Nullable byte[] packMcmeta, Map<ResourceLocation, byte[]> files) {
        return new InMemoryPack(BuiltInPackResources.descriptor(id), packMcmeta, files);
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
            this.namespaces = namespacesOf(this.files);
        }

        private static Set<String> namespacesOf(Map<ResourceLocation, byte[]> files) {
            Set<String> namespaces = new HashSet<>();
            files.keySet().forEach(id -> namespaces.add(id.getNamespace()));
            return Set.copyOf(namespaces);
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

package gregtech.content.data;

import com.google.common.collect.Iterables;
import com.mojang.logging.LogUtils;
import gregtech.GregTechConfig;
import gregtech.bridge.resource.BuiltInPackResources;
import gregtech.engine.mod.GregTechIdentity;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * The single owner of dynamically published recipe resources.
 *
 * <p>Producers keep their own generation logic but no longer register a pack themselves: they
 * contribute rows to one of two layers, and this class publishes one pack per layer. A duplicate
 * id inside a layer fails with both owners named instead of being resolved by registration order.
 * The override layer sits above vanilla data, the generated layer below it.</p>
 */
public final class RecipePublishing {
    @FunctionalInterface
    public interface Contributor {
        void contribute(Map<ResourceLocation, byte[]> data);
    }

    private record Entry(String owner, Contributor contributor) {}

    private static final Set<String> GENERATED_NAMESPACES = Set.of(GregTechIdentity.REGISTRY_NAMESPACE);
    private static final Layer OVERRIDES = new Layer(
            "GregTech original vanilla replacements",
            "pack.gt6ce.recipe_overrides.title",
            "pack.gt6ce.recipe_overrides.description",
            List.of(),
            List.of(new Entry("original vanilla replacements", VanillaCraftingRecipePack::contribute)),
            GregTechConfig.Rule.DISABLE_COAL_TORCHES::enabled);
    private static final Layer GENERATED = new Layer(
            "GregTech generated recipes",
            "pack.gt6ce.generated_recipes.title",
            "pack.gt6ce.generated_recipes.description",
            // These rows use fixed catalogs with item and tag IDs. Tags resolve when the pack reloads.
            List.of(
                    new Entry("clay molds", ClayMoldRecipePack::contribute),
                    new Entry("extruder shapes", ExtruderShapeRecipePack::contribute),
                    new Entry("decorative panels", DecorativePanelRecipePack::contribute),
                    new Entry("bookshelves", BookshelfRecipePack::contribute),
                    new Entry("scaffolds", ScaffoldRecipePack::contribute),
                    new Entry("energy equipment", EnergyEquipmentRecipePack::contribute),
                    new Entry("components and smeltery", ComponentAndSmelteryRecipePack::contribute),
                    new Entry("basic machine manufacturing", BasicMachineRecipePack::contribute),
                    new Entry("multiblock manufacturing", MultiblockRecipePack::contribute),
                    new Entry("sensor manufacturing", SensorRecipePack::contribute)),
            List.of(),
            () -> Boolean.TRUE);

    private RecipePublishing() {}

    /** Adds a platform producer of {@code gt6ce} recipes whose rows sit below vanilla data. */
    public static void contributeGenerated(String owner, Contributor contributor) {
        GENERATED.contribute(new Entry(owner, contributor));
    }

    public static void registerPacks(PackType packType, Consumer<RepositorySource> addRepositorySource) {
        if (packType != PackType.SERVER_DATA) return;
        var overrideNamespaces = new TreeSet<>(GENERATED_NAMESPACES);
        overrideNamespaces.add("minecraft");
        add(
                addRepositorySource,
                "gt6ce:recipe_overrides",
                OVERRIDES,
                Collections.unmodifiableSet(overrideNamespaces),
                true);
        add(addRepositorySource, "gt6ce:generated_recipes", GENERATED, GENERATED_NAMESPACES, false);
    }

    private static void add(
            Consumer<RepositorySource> addRepositorySource,
            String id,
            Layer layer,
            Set<String> namespaces,
            boolean top) {
        String titleKey = layer.titleKey;
        addRepositorySource.accept(output -> {
            Pack pack = BuiltInPackResources.createPack(
                    id,
                    Component.translatable(titleKey),
                    PackType.SERVER_DATA,
                    top ? Pack.Position.TOP : Pack.Position.BOTTOM,
                    descriptor -> new NativeRecipePack(descriptor, layer, namespaces));
            if (pack != null) output.accept(pack);
        });
    }

    private record Row(String owner, byte[] bytes) {}

    private record Contents(Map<ResourceLocation, Row> rows, ResourcePrefixIndex index) {
        private static final Contents EMPTY = new Contents(Map.of(), new ResourcePrefixIndex());
    }

    private record PackContents(Contents fixed, Contents dynamic) {
        private Row row(ResourceLocation id) {
            var row = fixed.rows().get(id);
            return row == null ? dynamic.rows().get(id) : row;
        }
    }

    private static final class Layer {
        private final String description;
        private final String titleKey;
        private final String descriptionKey;
        private final List<Entry> fixedEntries;
        private final List<Entry> dynamicEntries;
        private final Supplier<Object> cacheKey;
        private Contents fixed;
        private Object dynamicCacheKey;
        private Contents dynamic;

        private Layer(
                String description,
                String titleKey,
                String descriptionKey,
                List<Entry> fixedEntries,
                List<Entry> dynamicEntries,
                Supplier<Object> cacheKey) {
            this.description = description;
            this.titleKey = titleKey;
            this.descriptionKey = descriptionKey;
            this.fixedEntries = fixedEntries;
            this.dynamicEntries = new ArrayList<>(dynamicEntries);
            this.cacheKey = cacheKey;
        }

        private synchronized void contribute(Entry entry) {
            dynamicEntries.add(entry);
            dynamicCacheKey = null;
            dynamic = null;
        }

        private synchronized List<Entry> entries() {
            return List.copyOf(dynamicEntries);
        }

        private synchronized PackContents load(List<Entry> entries, Set<String> namespaces) {
            boolean generatedAny = false;
            if (fixed == null) {
                fixed = generate(fixedEntries, namespaces, Contents.EMPTY);
                generatedAny = !fixedEntries.isEmpty();
            }
            Contents resolvedDynamic;
            if (entries.isEmpty()) {
                resolvedDynamic = Contents.EMPTY;
            } else {
                Object key = List.of(entries, namespaces, cacheKey.get());
                if (dynamic != null && Objects.equals(dynamicCacheKey, key)) {
                    resolvedDynamic = dynamic;
                } else {
                    resolvedDynamic = generate(entries, namespaces, fixed);
                    dynamicCacheKey = key;
                    dynamic = resolvedDynamic;
                    generatedAny = true;
                }
            }
            if (generatedAny) {
                LogUtils.getLogger()
                        .info(
                                "[gregtech] {} datapack: {} rows",
                                description,
                                fixed.rows().size() + resolvedDynamic.rows().size());
            }
            return new PackContents(fixed, resolvedDynamic);
        }

        private Contents generate(List<Entry> entries, Set<String> namespaces, Contents fixedRows) {
            return gregtech.engine.material.MaterialGeneration.fromStatic(
                    () -> generateStatic(entries, namespaces, fixedRows));
        }

        private Contents generateStatic(List<Entry> entries, Set<String> namespaces, Contents fixedRows) {
            if (entries.isEmpty()) return Contents.EMPTY;
            var rows = new HashMap<ResourceLocation, Row>();
            var index = new ResourcePrefixIndex();
            for (var entry : entries) {
                var local = new LinkedHashMap<ResourceLocation, byte[]>();
                try {
                    entry.contributor().contribute(local);
                } catch (RuntimeException failure) {
                    LogUtils.getLogger()
                            .error("Failed to generate {} recipes from {}", description, entry.owner(), failure);
                    throw failure;
                }
                for (var recipe : local.entrySet()) {
                    var id = recipe.getKey();
                    if (!namespaces.contains(id.getNamespace())) {
                        throw new IllegalStateException(
                                "Undeclared recipe namespace for " + id + " from " + entry.owner());
                    }
                    var previous = fixedRows.rows().get(id);
                    if (previous == null) previous = rows.putIfAbsent(id, new Row(entry.owner(), recipe.getValue()));
                    if (previous != null) {
                        throw new IllegalStateException("Duplicate dynamic recipe " + id + " from " + previous.owner()
                                + " and " + entry.owner());
                    }
                    index.add(id);
                }
            }
            return new Contents(Collections.unmodifiableMap(rows), index);
        }
    }

    private static final class NativeRecipePack extends BuiltInPackResources {
        private final Layer layer;
        private final List<Entry> entries;
        private final Set<String> namespaces;
        private PackContents contents;
        private boolean generating;

        NativeRecipePack(Descriptor descriptor, Layer layer, Set<String> namespaces) {
            super(descriptor);
            this.layer = layer;
            this.entries = layer.entries();
            this.namespaces = namespaces;
        }

        private synchronized PackContents data() {
            if (contents != null) return contents;
            if (generating) throw new IllegalStateException("Recursive recipe generation: " + layer.description);
            generating = true;
            try {
                contents = layer.load(entries, namespaces);
                return contents;
            } finally {
                generating = false;
            }
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
            byte[] meta = BuiltInPackResources.packMcmetaBytes(
                    SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA), layer.descriptionKey);
            return () -> new ByteArrayInputStream(meta);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
            if (type != PackType.SERVER_DATA || !namespaces.contains(id.getNamespace()) || !recipePath(id.getPath()))
                return null;
            var row = data().row(id);
            if (row == null) return null;
            byte[] bytes = row.bytes();
            return () -> new ByteArrayInputStream(bytes);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, PackResources.ResourceOutput output) {
            if (type != PackType.SERVER_DATA || !namespaces.contains(namespace) || !recipePath(path)) return;
            var data = data();
            var ids = Iterables.mergeSorted(
                    List.of(
                            data.fixed().index().under(namespace, path),
                            data.dynamic().index().under(namespace, path)),
                    Comparator.naturalOrder());
            for (var id : ids) {
                byte[] bytes = data.row(id).bytes();
                output.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        }

        private static boolean recipePath(String path) {
            String root = GeneratedRecipeJson.recipeRoot();
            return path.isEmpty() || path.equals(root) || path.startsWith(root + "/");
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.SERVER_DATA ? namespaces : Set.of();
        }

        @Override
        public synchronized void close() {
            contents = null;
        }
    }
}

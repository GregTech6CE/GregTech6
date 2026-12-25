package gregtech.content.data;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.resource.BuiltInPackResources;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.*;

/** Registry-driven built-in datapack: avoids thousands of tiny processResources files. */
public final class BlockLootPack extends BuiltInPackResources {
    private static final String LOOT_ROOT = Mc.lootTableRoot();
    private Map<ResourceLocation, byte[]> resources;
    private ResourcePrefixIndex index;

    public BlockLootPack(Descriptor descriptor) {
        super(descriptor);
    }

    public static void registerPacks(PackType packType, Consumer<RepositorySource> addRepositorySource) {
        if (packType != PackType.SERVER_DATA) return;
        addRepositorySource.accept(output -> {
            var pack = BuiltInPackResources.createPack(
                    "gt6ce:block_loot",
                    Component.literal("GregTech block loot and harvest tags"),
                    PackType.SERVER_DATA,
                    Pack.Position.BOTTOM,
                    BlockLootPack::new);
            if (pack != null) output.accept(pack);
        });
    }

    private synchronized Map<ResourceLocation, byte[]> data() {
        if (resources != null) return resources;
        var gson = new com.google.gson.Gson();
        var result = new HashMap<ResourceLocation, byte[]>();
        var tags = new TreeMap<String, Set<String>>();
        for (var block : Mc.blocks()) {
            var id = Mc.blockId(block);
            if (id == null
                    || !id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                    || block instanceof net.minecraft.world.level.block.LiquidBlock) continue;
            String tag = BlockHarvestPolicy.tag(BlockHarvestPolicy.tool(block));
            tags.computeIfAbsent(tag, k -> new TreeSet<>()).add(id.toString());
            // GT-only tools read the material requirement directly from BlockHarvestPolicy.
            if (tag.startsWith("minecraft:mineable/")) {
                int level = BlockHarvestPolicy.level(block);
                if (level > 0)
                    tags.computeIfAbsent(
                                    "minecraft:needs_" + (level >= 3 ? "diamond" : level == 2 ? "iron" : "stone")
                                            + "_tool",
                                    k -> new TreeSet<>())
                            .add(id.toString());
            }
            if (block.asItem() == Items.AIR) continue;
            // Supply vanilla loot only. Blocks overriding getDrops retain their specialized NBT/drop behavior.
            // Only blocks with stack-carried variants copy state; flattened variants drop their own item ID.
            Map<String, Object> entry = block instanceof gregtech.engine.block.StatefulBlockLoot stateful
                    ? Map.of(
                            "type",
                            "minecraft:item",
                            "name",
                            Mc.itemId(block.asItem()).toString(),
                            "functions",
                            List.of(Map.of(
                                    "function",
                                    "minecraft:copy_state",
                                    "block",
                                    id.toString(),
                                    "properties",
                                    stateful.lootStateProperties())))
                    : Map.of(
                            "type",
                            "minecraft:item",
                            "name",
                            Mc.itemId(block.asItem()).toString());
            var pool = Map.of(
                    "rolls",
                    1,
                    "entries",
                    List.of(entry),
                    "conditions",
                    List.of(Map.of("condition", "minecraft:survives_explosion")));
            result.put(
                    ResourceLocation.fromNamespaceAndPath(
                            id.getNamespace(), LOOT_ROOT + "/blocks/" + id.getPath() + ".json"),
                    gson.toJson(Map.of("type", "minecraft:block", "pools", List.of(pool)))
                            .getBytes(StandardCharsets.UTF_8));
        }
        tags.forEach((tag, values) -> {
            var id = ResourceLocation.parse(tag);
            result.put(
                    ResourceLocation.fromNamespaceAndPath(
                            id.getNamespace(), "tags/" + Mc.tagDirectory("blocks") + "/" + id.getPath() + ".json"),
                    gson.toJson(Map.of("replace", false, "values", values)).getBytes(StandardCharsets.UTF_8));
        });
        var index = new ResourcePrefixIndex();
        for (var id : result.keySet()) index.add(id);
        this.index = index;
        resources = Collections.unmodifiableMap(result);
        return resources;
    }

    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
        return () -> new ByteArrayInputStream(("{\"pack\":{\"pack_format\":"
                        + SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA)
                        + ",\"description\":\"GregTech block loot and harvest tags\"}}")
                .getBytes(StandardCharsets.UTF_8));
    }

    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        if (type != PackType.SERVER_DATA || !providesPath(id.getPath())) return null;
        var bytes = data().get(id);
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    public void listResources(PackType type, String ns, String path, ResourceOutput out) {
        if (type != PackType.SERVER_DATA || !providesPath(path)) return;
        var data = data();
        for (var id : index.under(ns, path)) {
            byte[] bytes = data.get(id);
            if (bytes != null) out.accept(id, () -> new ByteArrayInputStream(bytes));
        }
    }

    private static boolean providesPath(String path) {
        return path.equals(LOOT_ROOT)
                || path.startsWith(LOOT_ROOT + "/")
                || path.equals("tags")
                || path.startsWith("tags/");
    }

    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA ? Set.of("minecraft", "gt6ce") : Set.of();
    }

    public void close() {
        resources = null;
        index = null;
    }
}

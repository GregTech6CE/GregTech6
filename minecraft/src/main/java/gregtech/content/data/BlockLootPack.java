package gregtech.content.data;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.resource.BuiltInPackResources;
import gregtech.bridge.stack.LootCompat;
import gregtech.content.block.BlockDrops;
import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.misc.CFoamBlock;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.block.stone.GTStoneSlabBlock;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.block.wood.TreeHoleBlock;
import gregtech.content.block.wood.WoodSlabBlock;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTConstructionVariants;
import gregtech.content.registry.GTWoods;
import gregtech.engine.mod.GregTechIdentity;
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
import net.minecraft.world.level.block.Block;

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
        var addons = GTBlocks.addonBlockIds().collect(java.util.stream.Collectors.toSet());
        var namespaces = new HashSet<String>();
        namespaces.add(GregTechIdentity.REGISTRY_NAMESPACE);
        for (var addonId : addons) namespaces.add(addonId.getNamespace());
        var shippedTables = LoaderHooks.listModDataResources(namespaces, LOOT_ROOT + "/blocks", ".json");
        for (var block : Mc.blocks()) {
            var id = Mc.blockId(block);
            if (id == null || block instanceof net.minecraft.world.level.block.LiquidBlock) continue;
            if (id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)) addHarvestTags(tags, block, id);
            else if (!addons.contains(id)) continue;

            if (block.asItem() == Items.AIR && !(block instanceof BlockDrops.Dynamic)) continue;
            var path = LOOT_ROOT + "/blocks/" + id.getPath() + ".json";
            var tableId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path);
            // Both loaders can select this bottom pack after mod data packs. Never shadow a shipped table.
            if (shippedTables.contains(tableId)) continue;
            var pools = block instanceof CFoamBlock foam && foam.fresh()
                    ? List.of()
                    : List.of(Map.of(
                            "rolls", 1,
                            "entries", List.of(entry(block, id)),
                            "conditions", List.of(Map.of("condition", "minecraft:survives_explosion"))));
            result.put(
                    tableId,
                    gson.toJson(Map.of("type", "minecraft:block", "pools", pools))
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

    private static void addHarvestTags(Map<String, Set<String>> tags, Block block, ResourceLocation id) {
        String tag = BlockHarvestPolicy.tag(BlockHarvestPolicy.tool(block));
        tags.computeIfAbsent(tag, k -> new TreeSet<>()).add(id.toString());
        // GT-only tools read the material requirement directly from BlockHarvestPolicy.
        if (tag.startsWith("minecraft:mineable/")) {
            int level = BlockHarvestPolicy.level(block);
            if (level > 0)
                tags.computeIfAbsent(
                                "minecraft:needs_" + (level >= 3 ? "diamond" : level == 2 ? "iron" : "stone") + "_tool",
                                k -> new TreeSet<>())
                        .add(id.toString());
        }
    }

    private static Map<String, Object> entry(Block block, ResourceLocation id) {
        if (block instanceof BlockDrops.Dynamic)
            return Map.of("type", "minecraft:dynamic", "name", BlockDrops.Dynamic.ID.toString());
        if (block instanceof TreeHoleBlock hole)
            return item(GTWoods.log(hole.species()).asItem());

        if (GTConstructionVariants.legacy(block)) {
            var colors = new ArrayList<Map<String, Object>>();
            for (var color : DyeColor.values()) {
                var variant =
                        item(GTConstructionVariants.coloredBlock(block, color).asItem());
                variant.put("conditions", List.of(stateProperty(id, "color", color.getName())));
                colors.add(variant);
            }
            return Map.of("type", "minecraft:alternatives", "children", colors);
        }

        var self = item(block.asItem());
        Block cobble = null;
        if (block instanceof GTStoneBlock stone && stone.variant() == StoneVariant.STONE)
            cobble = GTBlocks.getStone(stone.stoneType(), StoneVariant.COBBLE);
        if (block instanceof GTStoneSlabBlock slab && slab.variant() == StoneVariant.STONE)
            cobble = GTBlocks.getStoneSlab(slab.stoneType(), StoneVariant.COBBLE);
        if (block instanceof GTGrassBlock || cobble != null) {
            self.put("conditions", List.of(LootCompat.silkTouchCondition()));
            return Map.of(
                    "type",
                    "minecraft:alternatives",
                    "children",
                    List.of(self, item(cobble == null ? Items.DIRT : cobble.asItem())));
        }
        if (block instanceof WoodSlabBlock)
            self.put(
                    "functions",
                    List.of(Map.of(
                            "function",
                            "minecraft:set_count",
                            "count",
                            2,
                            "conditions",
                            List.of(stateProperty(id, "type", "double")))));
        if (block instanceof gregtech.engine.block.StatefulBlockLoot stateful)
            self.put(
                    "functions",
                    List.of(Map.of(
                            "function",
                            "minecraft:copy_state",
                            "block",
                            id.toString(),
                            "properties",
                            stateful.lootStateProperties())));
        return self;
    }

    private static Map<String, Object> stateProperty(ResourceLocation block, String name, String value) {
        return Map.of(
                "condition",
                "minecraft:block_state_property",
                "block",
                block.toString(),
                "properties",
                Map.of(name, value));
    }

    private static Map<String, Object> item(Item item) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("type", "minecraft:item");
        entry.put("name", Mc.itemId(item).toString());
        return entry;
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
        if (type != PackType.SERVER_DATA) return Set.of();
        var namespaces = new HashSet<>(Set.of("minecraft", GregTechIdentity.REGISTRY_NAMESPACE));
        GTBlocks.addonBlockIds().map(ResourceLocation::getNamespace).forEach(namespaces::add);
        return namespaces;
    }

    public void close() {
        resources = null;
        index = null;
    }
}

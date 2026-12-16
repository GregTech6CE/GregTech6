package gregtech.content.data;

import gregtech.platform.Mc;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.*;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.core.registries.BuiltInRegistries;
*///?} else {
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//?}
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Registry-driven built-in datapack: avoids thousands of tiny processResources files. */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class BlockLootPack extends AbstractPackResources {
//? if >=1.21.1 {
    /*private static final String LOOT_ROOT = "loot_table";
*///?} else {
    private static final String LOOT_ROOT = "loot_tables";
//?}
    private Map<ResourceLocation, byte[]> resources;
    private ResourcePrefixIndex index;
//? if >=1.21.1 {
    /*public BlockLootPack(PackLocationInfo info) {
        super(info);
    }
*///?} else {
    public BlockLootPack(String id) {
        super(id, true);
    }
//?}
    @SubscribeEvent
    public static void packs(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        event.addRepositorySource(output -> {
//? if >=1.21.1 {
            /*var location = new PackLocationInfo("gt6ce:block_loot", Component.literal("GregTech block loot and harvest tags"), PackSource.BUILT_IN,
                    Optional.empty());
            var pack = Pack.readMetaAndCreate(location, new Pack.ResourcesSupplier() {

                public PackResources openPrimary(PackLocationInfo info) {
                    return new BlockLootPack(info);
                }

                public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                    return new BlockLootPack(info);
                }
            }, PackType.SERVER_DATA, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
*///?} else {
            var pack = Pack.readMetaAndCreate("gt6ce:block_loot", Component.literal("GregTech block loot and harvest tags"), true,
                    BlockLootPack::new, PackType.SERVER_DATA, Pack.Position.BOTTOM, PackSource.BUILT_IN);
//?}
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
            if (id == null || !id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE) || block instanceof net.minecraft.world.level.block.LiquidBlock) continue;
            String tag = BlockHarvestPolicy.tag(BlockHarvestPolicy.tool(block));
            tags.computeIfAbsent(tag, k -> new TreeSet<>()).add(id.toString());
            // GT-only tools read the material requirement directly from BlockHarvestPolicy.
            if (tag.startsWith("minecraft:mineable/")) {
                int level = BlockHarvestPolicy.level(block);
                if (level > 0) tags.computeIfAbsent("minecraft:needs_" + (level >= 3 ? "diamond" : level == 2 ? "iron" : "stone") + "_tool",
                        k -> new TreeSet<>()).add(id.toString());
            }
            if (block.asItem() == Items.AIR) continue;
            // Supply vanilla loot only. Blocks overriding getDrops retain their specialized NBT/drop behavior.
            // Only blocks with stack-carried variants copy state; flattened variants drop their own item ID.
            Map<String, Object> entry = block instanceof gregtech.engine.block.StatefulBlockLoot stateful
                    ? Map.of("type", "minecraft:item", "name", Mc.itemId(block.asItem()).toString(),
                    "functions", List.of(Map.of("function", "minecraft:copy_state", "block", id.toString(),
                    "properties", stateful.lootStateProperties())))
                    : Map.of("type", "minecraft:item", "name", Mc.itemId(block.asItem()).toString());
            var pool = Map.of("rolls", 1, "entries", List.of(entry), "conditions", List.of(Map.of("condition", "minecraft:survives_explosion")));
            result.put(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), LOOT_ROOT + "/blocks/" + id.getPath() + ".json"),
                    gson.toJson(Map.of("type", "minecraft:block", "pools", List.of(pool))).getBytes(StandardCharsets.UTF_8));
        }
        tags.forEach((tag, values) -> {
            var id = ResourceLocation.parse(tag);
//? if >=1.21.1 {
            /*result.put(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "tags/block/" + id.getPath() + ".json"),
*///?} else {
            result.put(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "tags/blocks/" + id.getPath() + ".json"),
//?}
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
        return path.equals(LOOT_ROOT) || path.startsWith(LOOT_ROOT + "/")
                || path.equals("tags") || path.startsWith("tags/");
    }

    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA ? Set.of("minecraft", "gt6ce") : Set.of();
    }

    public void close() {
        resources = null;
        index = null;
    }
}

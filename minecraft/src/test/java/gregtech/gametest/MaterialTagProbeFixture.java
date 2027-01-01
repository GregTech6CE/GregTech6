package gregtech.gametest;

import com.google.gson.JsonArray;
import gregtech.engine.mod.GregTechIdentity;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
//? if >=1.21.1 {
/*import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
*///?} else {
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.RegisterEvent;
//?}

/**
 * Test-only external items and server datapack used by {@link MaterialTagConvergenceTests} to
 * exercise real {@code TagLoader} resolution, startup form/consumer arbitration, and
 * machine-processing isolation. Lives only on the test classpath and is never packaged.
 */
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class MaterialTagProbeFixture extends AbstractPackResources {
    static final String NAMESPACE = "gt6ce_tag_probe";
    static final ResourceLocation EXT_IRON_ORE = id("ext_iron_ore");
    static final ResourceLocation EXT_DENSE_IRON_ORE = id("ext_dense_iron_ore");
    static final ResourceLocation EXT_EXCLUDED_INGOT = id("ext_excluded_ingot");
    static final ResourceLocation EXT_INVALID_INGOT = id("ext_invalid_ingot");
    static final ResourceLocation EXT_IRON_BLOCK = id("ext_iron_block");
    public static final ResourceLocation EXT_IRON_INGOT = id("ext_iron_ingot");
    static final ResourceLocation EXT_UNPACKABLE_BLOCK = id("ext_unpackable_block");
    static final ResourceLocation EXT_CONFLICTING_IRON_BLOCK = id("ext_conflicting_iron_block");
    static final ResourceLocation EXT_COPPER_WIRE = id("ext_copper_wire");
    static final ResourceLocation EXT_IRON_ROD = id("ext_iron_rod");
    static final ResourceLocation EXT_CONFLICTING_IRON_ROD = id("ext_conflicting_iron_rod");
    static final ResourceLocation EXT_STEEL_PLATE_CONSUMER = id("ext_steel_plate_consumer");
    static final ResourceLocation EXT_AMBIGUOUS_DUST = id("ext_ambiguous_dust");
    static final ResourceLocation EXT_BAMBOO_DUST = id("ext_bamboo_dust");
    static final ResourceLocation EXT_BAMBOO_DUST_C = id("ext_bamboo_dust_c");
    static final ResourceLocation EXT_IRON_ORE_RELOAD_TOGGLE = id("ext_iron_ore_reload_toggle");
    static final ResourceLocation EXT_ALUMINUM_LONG_ROD = id("ext_aluminum_long_rod");
    static final ResourceLocation EXT_COAL_RAW = id("ext_coal_raw");
    static final ResourceLocation EXT_MARBLE_ROCK = id("ext_marble_rock");
    static final ResourceLocation EXT_COPPER_PLATE_TOGGLE = id("ext_copper_plate_toggle");
    static final ResourceLocation EXT_COPPER_PLATE_GT_ONLY = id("ext_copper_plate_gt_only");
    static final ResourceLocation EXT_STEEL_ROD_FORGE = id("ext_steel_rod_forge");
    static final ResourceLocation EXT_STEEL_ROD_C = id("ext_steel_rod_c");
    static final ResourceLocation EXT_STEEL_ROD_TOGGLE = id("ext_steel_rod_toggle");
    static final ResourceLocation EXT_TUNGSTENSTEEL_PLATE = id("ext_tungstensteel_plate");
    static final ResourceLocation EXT_IE_TREATED_PLANK = id("ext_ie_treated_plank");
    static final ResourceLocation EXT_IE_FORGE_TREATED_PLANK = id("ext_ie_forge_treated_plank");
    static final ResourceLocation EXT_IE_TREATED_STICK = id("ext_ie_treated_stick");
    static final ResourceLocation EXT_AE2_SILICON = id("ext_ae2_silicon");
    static final ResourceLocation EXT_DT_BRANCH_BLOCK = id("ext_dt_branch_block");
    static final ResourceLocation EXT_DT_STRIPPED_BRANCH_BLOCK = id("ext_dt_stripped_branch_block");
    static final ResourceLocation EXT_IRON_ORE_PLAIN_RECIPE = id("ext_iron_ore_to_raw");

    static ItemStack stack(ResourceLocation itemId) {
        return new ItemStack(BuiltInRegistries.ITEM.get(itemId));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }

//? if >=1.21.1 {
    /*private MaterialTagProbeFixture(PackLocationInfo info) {
        super(info);
    }
*///?} else {
    private MaterialTagProbeFixture(String id) {
        super(id, true);
    }
//?}

    @SubscribeEvent
    public static void registerItems(RegisterEvent event) {
        event.register(Registries.ITEM, helper -> {
            for (var itemId : new ResourceLocation[] {
                id("api_ore_small"),
                id("api_wire"),
                id("api_iron_wire"),
                id("api_crushed"),
                id("api_ruby"),
                EXT_IRON_ORE,
                EXT_DENSE_IRON_ORE,
                EXT_EXCLUDED_INGOT,
                EXT_INVALID_INGOT,
                EXT_IRON_BLOCK,
                EXT_IRON_INGOT,
                EXT_UNPACKABLE_BLOCK,
                EXT_CONFLICTING_IRON_BLOCK,
                EXT_COPPER_WIRE,
                EXT_IRON_ROD,
                EXT_CONFLICTING_IRON_ROD,
                EXT_STEEL_PLATE_CONSUMER,
                EXT_IRON_ORE_RELOAD_TOGGLE,
                EXT_AMBIGUOUS_DUST,
                EXT_BAMBOO_DUST,
                EXT_BAMBOO_DUST_C,
                EXT_ALUMINUM_LONG_ROD,
                EXT_COAL_RAW,
                EXT_MARBLE_ROCK,
                EXT_COPPER_PLATE_GT_ONLY,
                EXT_COPPER_PLATE_TOGGLE,
                EXT_STEEL_ROD_FORGE,
                EXT_STEEL_ROD_C,
                EXT_STEEL_ROD_TOGGLE,
                EXT_TUNGSTENSTEEL_PLATE,
                EXT_IE_TREATED_PLANK,
                EXT_IE_FORGE_TREATED_PLANK,
                EXT_IE_TREATED_STICK,
                EXT_AE2_SILICON
            }) {
                helper.register(itemId, new Item(new Item.Properties()));
            }
        });
        event.register(Registries.BLOCK, helper -> {
            helper.register(EXT_DT_BRANCH_BLOCK, new Block(BlockBehaviour.Properties.of()));
            helper.register(EXT_DT_STRIPPED_BRANCH_BLOCK, new Block(BlockBehaviour.Properties.of()));
        });
    }

    @SubscribeEvent
    public static void addPacks(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        event.addRepositorySource(output -> {
//? if >=1.21.1 {
            /*var location = new PackLocationInfo(
                    NAMESPACE + ":external_tags",
                    Component.literal("GT6CE tag probe test pack"),
                    PackSource.BUILT_IN,
                    Optional.empty());
            var pack = Pack.readMetaAndCreate(
                    location,
                    new Pack.ResourcesSupplier() {
                        @Override
                        public net.minecraft.server.packs.PackResources openPrimary(PackLocationInfo info) {
                            return new MaterialTagProbeFixture(info);
                        }

                        @Override
                        public net.minecraft.server.packs.PackResources openFull(
                                PackLocationInfo info, Pack.Metadata metadata) {
                            return new MaterialTagProbeFixture(info);
                        }
                    },
                    PackType.SERVER_DATA,
                    new PackSelectionConfig(true, Pack.Position.TOP, true));
*///?} else {
            var pack = Pack.readMetaAndCreate(
                    NAMESPACE + ":external_tags",
                    Component.literal("GT6CE tag probe test pack"),
                    true,
                    MaterialTagProbeFixture::new,
                    PackType.SERVER_DATA,
                    Pack.Position.TOP,
                    PackSource.BUILT_IN);
//?}
            if (pack != null) output.accept(pack);
        });
    }

    private static Map<ResourceLocation, byte[]> buildResources() {
        String tagDir =
//? if >=1.21.1 {
                /*"tags/item/";
*///?} else {
                "tags/items/";
//?}
        String blockTagDir =
//? if >=1.21.1 {
                /*"tags/block/";
*///?} else {
                "tags/blocks/";
//?}
        String recipeDir =
//? if >=1.21.1 {
                /*"recipe/";
*///?} else {
                "recipes/";
//?}
        String resultKey =
//? if >=1.21.1 {
                /*"id";
*///?} else {
                "item";
//?}

        var resources = new LinkedHashMap<ResourceLocation, byte[]>();
        // The vanilla stick already has a higher-priority identity. This is not a two-tag conflict.
        // EXT_CONFLICTING_IRON_ROD carries both rod and ingot tags to test conflict arbitration without /reload.
        put(resources, "c", tagDir + "rods/iron.json",
                "{\"replace\":false,\"values\":[\"minecraft:stick\",\"" + EXT_IRON_ROD + "\",\""
                        + EXT_CONFLICTING_IRON_ROD + "\"]}");
        put(resources, "gt6ce", tagDir + "plate_gem/glass.json", "{\"replace\":false,\"values\":[\"minecraft:paper\"]}");
        put(resources, "c", tagDir + "wires/copper.json",
                "{\"replace\":false,\"values\":[\"" + EXT_COPPER_WIRE + "\"]}");
        put(resources, "gt6ce", tagDir + "stick/iron.json",
                "{\"replace\":false,\"values\":[\"" + EXT_IRON_ROD + "\",\"" + EXT_CONFLICTING_IRON_ROD + "\"]}");
        put(resources, "c", tagDir + "plates/copper.json",
                "{\"values\":[\"" + EXT_COPPER_PLATE_TOGGLE + "\"]}");
        put(resources, "c", tagDir + "plates/steel.json",
                "{\"replace\":false,\"values\":[\"" + EXT_STEEL_PLATE_CONSUMER + "\"]}");
        // Consumer-only additions have no copper plate form. The external plate also arrives via the GT tag.
        put(resources, "gt6ce", tagDir + "crafting_inputs/plates/copper.json",
                "{\"replace\":false,\"values\":[\"" + EXT_COPPER_PLATE_TOGGLE + "\",\""
                        + EXT_COPPER_PLATE_GT_ONLY + "\"]}");
        put(resources, "gt6ce", tagDir + "dust/bamboo.json",
                "{\"replace\":false,\"values\":[\"" + EXT_BAMBOO_DUST + "\"]}");
        // As with steel rods below, this required edge wins over the optional Forge -> c edge.
        put(resources, "c", tagDir + "dusts/bamboo.json",
                "{\"replace\":false,\"values\":[\"#forge:dusts/bamboo\",\"" + EXT_BAMBOO_DUST_C + "\",\""
                        + EXT_AMBIGUOUS_DUST + "\"]}");
        put(resources, "gt6ce", tagDir + "tool_head_drill/steel.json",
                "{\"replace\":false,\"values\":[\"" + EXT_AMBIGUOUS_DUST + "\"]}");
        // Broad ore tag carries one plain external ore (no binding) plus two explicitly declared external ores.
        var ores = new JsonArray();
        ores.add(EXT_IRON_ORE.toString());
        ores.add(EXT_IRON_ORE_RELOAD_TOGGLE.toString());
        ores.add(EXT_DENSE_IRON_ORE.toString());
        put(resources, "c", tagDir + "ores/iron.json", "{\"replace\":false,\"values\":" + ores + "}");
        form(resources, EXT_IRON_ORE_RELOAD_TOGGLE, """
                {"bind":{"form":"ore","primary":"Iron","roles":{"gt6ce:host":{"id":"gt6ce:stone"}}}}
                """);
        form(resources, EXT_DENSE_IRON_ORE, """
                {"bind":{"form":"oreDense","primary":"Iron"}}
                """);
        form(resources, EXT_EXCLUDED_INGOT, "{\"exclude\":true}");
        form(resources, EXT_INVALID_INGOT, """
                {"bind":{"form":"notARegisteredForm","primary":"Iron"}}
                """);
        put(resources, "c", tagDir + "storage_blocks/iron.json",
                "{\"values\":[\"" + EXT_IRON_BLOCK + "\"]}");
        var ingots = new JsonArray();
        ingots.add(EXT_IRON_INGOT.toString());
        ingots.add(EXT_EXCLUDED_INGOT.toString());
        ingots.add(EXT_INVALID_INGOT.toString());
        ingots.add(EXT_AMBIGUOUS_DUST.toString());
        ingots.add(EXT_CONFLICTING_IRON_ROD.toString());
        put(resources, "c", tagDir + "ingots/iron.json", "{\"values\":" + ingots + "}");
        put(resources, "forge", tagDir + "storage_blocks/iron.json",
                "{\"values\":[\"" + EXT_UNPACKABLE_BLOCK + "\",\"" + EXT_CONFLICTING_IRON_BLOCK + "\"]}");
        // Three static storage-block shapes: 4U packing, 9U reverse-only unpacking, and conflicting (9U unpack + 4U pack).
        put(resources, NAMESPACE, recipeDir + "pack_iron.json", """
                {"type":"minecraft:crafting_shaped","pattern":["xx","xx"],"key":{"x":{"item":"%s"}},
                 "result":{"%s":"%s","count":1}}
                """.formatted(EXT_IRON_INGOT, resultKey, EXT_IRON_BLOCK));
        put(resources, NAMESPACE, recipeDir + "unpack_iron.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"%s"}],
                 "result":{"%s":"minecraft:iron_ingot","count":9}}
                """.formatted(EXT_UNPACKABLE_BLOCK, resultKey));
        put(resources, NAMESPACE, recipeDir + "unpack_conflicting_iron.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"%s"}],
                 "result":{"%s":"minecraft:iron_ingot","count":9}}
                """.formatted(EXT_CONFLICTING_IRON_BLOCK, resultKey));
        put(resources, NAMESPACE, recipeDir + "conflicting_iron.json", """
                {"type":"minecraft:crafting_shaped","pattern":["xx","xx"],"key":{"x":{"item":"%s"}},
                 "result":{"%s":"%s","count":1}}
                """.formatted(EXT_IRON_INGOT, resultKey, EXT_CONFLICTING_IRON_BLOCK));
        put(resources, "c", tagDir + "long_rods/aluminum.json",
                "{\"replace\":false,\"values\":[\"" + EXT_ALUMINUM_LONG_ROD + "\"]}");
        put(resources, "c", tagDir + "raw_materials/coal.json",
                "{\"replace\":false,\"values\":[\"" + EXT_COAL_RAW + "\"]}");

        // External marble rock listed before GT's own marble rock to verify order-independent cobble resolution.
        form(resources, EXT_MARBLE_ROCK, """
                {"bind":{"form":"rockGt","primary":"Marble"}}
                """);
        var marbleValues = new JsonArray();
        marbleValues.add(EXT_MARBLE_ROCK.toString());
        marbleValues.add("gt6ce:rock_gt_marble");
        put(resources, "gt6ce", tagDir + "rock_gt/marble.json", "{\"replace\":true,\"values\":" + marbleValues + "}");

        // Real TagLoader scenarios:
        // 1) Item added only to #gt6ce:plate/copper enters consumer tag without leaking to #forge:plates/copper.
        put(resources, "gt6ce", tagDir + "plate/copper.json",
                "{\"replace\":false,\"values\":[\"" + EXT_COPPER_PLATE_GT_ONLY + "\"]}");
        // 2) Required #gt6ce:stick/steel in #forge:rods/steel + required #forge:rods/steel in #c:rods/steel
        //    alongside MaterialTagPack's optional #c:rods/steel edge must resolve cleanly with zero lost entries.
        put(resources, "forge", tagDir + "rods/steel.json",
                "{\"replace\":false,\"values\":[\"#gt6ce:stick/steel\",\"" + EXT_STEEL_ROD_FORGE + "\"]}");
        put(resources, "c", tagDir + "rods/steel.json",
                "{\"replace\":false,\"values\":[\"#forge:rods/steel\",\"" + EXT_STEEL_ROD_C + "\"]}");
        // 3) Item added only to #forge:plates/tungstensteel enters consumer tag without leaking to #forge:plates/tungsten_steel.
        put(resources, "forge", tagDir + "plates/tungstensteel.json",
                "{\"replace\":false,\"values\":[\"" + EXT_TUNGSTENSTEEL_PLATE + "\"]}");
        // 4) IE treated wood & AE2 silicon interop probes.
        put(resources, "immersiveengineering", tagDir + "treated_wood.json",
                "{\"replace\":false,\"values\":[\"" + EXT_IE_TREATED_PLANK + "\"]}");
        put(resources, "forge", tagDir + "treated_wood.json",
                "{\"replace\":false,\"values\":[\"" + EXT_IE_FORGE_TREATED_PLANK + "\"]}");
        put(resources, "c", tagDir + "rods/treated_wood.json",
                "{\"replace\":false,\"values\":[\"" + EXT_IE_TREATED_STICK + "\"]}");
        put(resources, "c", tagDir + "silicon.json",
                "{\"replace\":false,\"values\":[\"" + EXT_AE2_SILICON + "\"]}");
        put(resources, "forge", tagDir + "silicon.json",
                "{\"replace\":false,\"values\":[\"" + EXT_AE2_SILICON + "\"]}");
        // 5) Dynamic Trees branch block probes tagged as logs + dynamictrees:(stripped_)branches.
        put(resources, "minecraft", blockTagDir + "logs.json",
                "{\"replace\":false,\"values\":[\"" + EXT_DT_BRANCH_BLOCK + "\",\"" + EXT_DT_STRIPPED_BRANCH_BLOCK + "\"]}");
        put(resources, "dynamictrees", blockTagDir + "branches.json",
                "{\"replace\":false,\"values\":[\"" + EXT_DT_BRANCH_BLOCK + "\"]}");
        put(resources, "dynamictrees", blockTagDir + "stripped_branches.json",
                "{\"replace\":false,\"values\":[\"" + EXT_DT_STRIPPED_BRANCH_BLOCK + "\"]}");

        // A broad ore tag must not authorize replacing this third-party conversion.
        put(
                resources,
                NAMESPACE,
                recipeDir + EXT_IRON_ORE_PLAIN_RECIPE.getPath() + ".json",
                "{\"type\":\"minecraft:crafting_shapeless\","
                        + "\"ingredients\":[{\"item\":\"" + EXT_IRON_ORE + "\"}],"
                        + "\"result\":{\"" + resultKey + "\":\"gt6ce:ore_raw_iron\",\"count\":1}}");
        return resources;
    }

    private static void form(Map<ResourceLocation, byte[]> resources, ResourceLocation item, String json) {
        put(resources, NAMESPACE, "gt6ce_forms/" + item.getNamespace() + "/" + item.getPath() + ".json", json);
    }

    private static void put(Map<ResourceLocation, byte[]> target, String ns, String path, String json) {
        target.put(ResourceLocation.fromNamespaceAndPath(ns, path), json.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
        String meta = "{\"pack\":{\"pack_format\":"
                + SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA)
                + ",\"description\":\"GT6CE tag probe test pack\"}}";
        return () -> new ByteArrayInputStream(meta.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        if (type != PackType.SERVER_DATA) return null;
        byte[] bytes = buildResources().get(id);
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void listResources(PackType type, String ns, String path, ResourceOutput out) {
        if (type != PackType.SERVER_DATA) return;
        String prefix = path.endsWith("/") ? path : path + "/";
        buildResources().forEach((id, bytes) -> {
            if (id.getNamespace().equals(ns) && id.getPath().startsWith(prefix)) {
                out.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA
                ? Set.of("c", "forge", "gt6ce", "immersiveengineering", "dynamictrees", "minecraft", NAMESPACE)
                : Set.of();
    }

    @Override
    public void close() {}
}

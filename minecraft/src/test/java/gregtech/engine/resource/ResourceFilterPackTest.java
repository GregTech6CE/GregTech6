package gregtech.engine.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.resource.BuiltInPackResources;
import gregtech.client.CrucibleBowlIcons;
import gregtech.client.CrucibleCrossingIcons;
import gregtech.client.CrucibleFaucetIcons;
import gregtech.client.CrucibleMoldIcons;
import gregtech.client.LegacyPartDesignModels;
import gregtech.client.MoldBasinIcons;
import gregtech.content.book.BookShelfVariants;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.MaterialIconDefinitions;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.testjunit.VanillaTestBootstrap;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceFilterSection;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Verifies resource-manager mounting, pack overrides, and {@code pack.mcmeta} {@code filter}
 * handling for material sprites, virtual asset catalogs, legacy part designs, and smeltery/hopper
 * placeholder routing.
 */
class ResourceFilterPackTest {
    private static final String VIRTUAL_PACK_ID = "test_virtual_catalog";
    private static final String HIGH_PACK_ID = "test_virtual_override_filter";
    private static final String PLACEHOLDER_PACK_ID = "test_placeholder_catalog";
    private static final String PLACEHOLDER_CHILD_PACK_ID = "test_placeholder_child";
    private static final byte[] DUMMY_PNG = new byte[] {1};

    private static final String STONE_BLOCKSTATE_JSON = "{\"variants\":{\"\":{\"model\":\"minecraft:block/stone\"}}}";
    private static final String IRON_BLOCK_MODEL_JSON =
            "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"minecraft:block/iron_block\"}}";
    private static final String GOLD_BLOCK_MODEL_JSON =
            "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"minecraft:block/gold_block\"}}";

    private static final String[] SIX_WAY_FACINGS = {"down", "up", "north", "south", "west", "east"};
    private static final List<String> SIX_WAY_HOPPER_IDS = List.of(
            "hopper_bronze",
            "hopper_steel",
            "hopper_tungsten",
            "queue_hopper_bronze",
            "queue_hopper_steel",
            "queue_hopper_tungsten");
    private static final List<String> SAMPLE_HULL_IDS = List.of(
            "smelting_crucible_ceramic",
            "mold_ceramic",
            "mold_basin_bronze",
            "crucible_crossing_bronze",
            "crucible_faucet_bronze");
    private static final List<String> SAMPLE_PLAIN_HOPPER_IDS = List.of("hopper_lead", "queue_hopper_lead");

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void resourceFilterBlocksLowerAndBuiltinMaterialSprites() throws IOException {
        PackResources lowPack = memoryPack(
                "test_low_sprites",
                null,
                Map.of(
                        "textures/item/material_icons/metallic/ingot.png", DUMMY_PNG,
                        "textures/item/material_icons/metallic/ingot_overlay.png", DUMMY_PNG,
                        "textures/item/material_icons/magnetic/ingot.png", DUMMY_PNG,
                        "textures/item/material_icons/magnetic/ingot_overlay.png", DUMMY_PNG));
        PackResources highFilterPack = memoryPack(
                "test_high_filter",
                filterMcmeta(
                        "^textures/item/material_icons/magnetic/.*$",
                        "^textures/item/material_icons/metallic/ingot_overlay\\.png$"),
                Map.of());
        assertNotNull(
                highFilterPack.getMetadataSection(ResourceFilterSection.TYPE),
                "filter metadata must parse into ResourceFilterSection");

        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(lowPack, highFilterPack))) {
            assertTrue(
                    MaterialIconDefinitions.isMaterialNamespaceMounted(manager.getNamespaces()),
                    "gt6ce namespace must be mounted");
            Set<String> icons = collectPngPaths(manager, "textures/item/material_icons");
            Predicate<String> probe =
                    MaterialIconDefinitions.selectMaterialProbe(manager.getNamespaces(), icons::contains);
            String json =
                    MaterialIconDefinitions.sharedModelJson(MaterialTextureSet.MAGNETIC, MaterialPrefix.ingot, probe);
            assertNotNull(json, "MAGNETIC ingot must resolve via METALLIC fallback");
            assertTrue(
                    json.contains("\"gt6ce:item/material_icons/metallic/ingot\""),
                    "filtered MAGNETIC ingot must fall back to metallic/ingot, got: " + json);
            assertFalse(json.contains("\"layer1\""), "filtered overlay sprites must not emit layer1, got: " + json);
        }
    }

    @Test
    void smelteryAndMetalBookshelfHonorMountedPackOverrideAndFilter() {
        BookShelfVariants.Variant steelShelf = BookShelfVariants.byPath("bookshelf_metal_steel");
        assertNotNull(steelShelf, "bookshelf_metal_steel variant missing");
        assertTrue(steelShelf.metal(), "bookshelf_metal_steel must be a metal variant");
        assertEquals("Steel", steelShelf.materialName());
        GTMaterial steel = new GTMaterial(1, steelShelf.materialName(), "Steel", 0x808080)
                .setTextureSet(MaterialTextureSet.METALLIC);
        MaterialTextureSet steelSet = MaterialIconDefinitions.resolveTextureSet(steel);
        String casing = BlockMaterialPrefix.casingMachine.getTextureFileName();

        PackResources basePack = memoryPack(
                "test_smeltery_base",
                null,
                Map.of(
                        "textures/block/material_icons/dull/blocksolid.png", DUMMY_PNG,
                        "textures/block/material_icons/dull/casingmachine.png", DUMMY_PNG));
        PackResources overridePack = memoryPack(
                "test_smeltery_override",
                null,
                Map.of(
                        "textures/block/material_icons/rough/blocksolid.png", DUMMY_PNG,
                        "textures/block/material_icons/metallic/blocksolid.png", DUMMY_PNG,
                        "textures/block/material_icons/metallic/casingmachine.png", DUMMY_PNG));
        PackResources filterPack = memoryPack(
                "test_smeltery_filter",
                filterMcmeta(
                        "^textures/block/material_icons/rough/blocksolid\\.png$",
                        "^textures/block/material_icons/metallic/casingmachine\\.png$"),
                Map.of());

        try (var overriddenManager =
                new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(basePack, overridePack))) {
            Set<String> icons = collectPngPaths(overriddenManager, "textures/block/material_icons");
            Predicate<String> probe =
                    MaterialIconDefinitions.selectMaterialProbe(overriddenManager.getNamespaces(), icons::contains);
            String bowl = CrucibleBowlIcons.sharedModelJson(MaterialTextureSet.ROUGH, probe);
            String basin = MoldBasinIcons.sharedModelJson(MaterialTextureSet.ROUGH, probe);
            String mold = CrucibleMoldIcons.sharedModelJson(MaterialTextureSet.ROUGH, probe);
            String crossing = CrucibleCrossingIcons.sharedModelJson(MaterialTextureSet.ROUGH, probe);
            assertTrue(JsonParser.parseString(bowl).isJsonObject(), "invalid bowl json");
            assertTrue(JsonParser.parseString(basin).isJsonObject(), "invalid basin json");
            assertTrue(JsonParser.parseString(mold).isJsonObject(), "invalid mold json");
            assertTrue(JsonParser.parseString(crossing).isJsonObject(), "invalid crossing json");
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                String faucet = CrucibleFaucetIcons.sharedModelJson(MaterialTextureSet.METALLIC, facing, probe);
                assertTrue(JsonParser.parseString(faucet).isJsonObject(), "invalid faucet json for " + facing);
                assertTrue(
                        faucet.contains("\"gt6ce:block/material_icons/metallic/blocksolid\""),
                        "overridden metallic faucet must resolve metallic/blocksolid, got: " + faucet);
            }
            MaterialTextureSet shelfOwner = MaterialIconDefinitions.resolveBlockTextureOwner(steelSet, casing, probe);
            assertTrue(
                    bowl.contains("\"gt6ce:block/material_icons/rough/blocksolid\""),
                    "overridden rough crucible bowl must resolve rough/blocksolid, got: " + bowl);
            assertTrue(
                    basin.contains("\"gt6ce:block/material_icons/rough/blocksolid\""),
                    "overridden rough mold basin must resolve rough/blocksolid, got: " + basin);
            assertEquals(
                    MaterialTextureSet.METALLIC, shelfOwner, "overridden bookshelf_metal_steel must resolve METALLIC");
        }

        try (var filteredManager =
                new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(basePack, overridePack, filterPack))) {
            Set<String> icons = collectPngPaths(filteredManager, "textures/block/material_icons");
            Predicate<String> probe =
                    MaterialIconDefinitions.selectMaterialProbe(filteredManager.getNamespaces(), icons::contains);
            String bowl = CrucibleBowlIcons.sharedModelJson(MaterialTextureSet.ROUGH, probe);
            MaterialTextureSet shelfOwner = MaterialIconDefinitions.resolveBlockTextureOwner(steelSet, casing, probe);
            assertTrue(
                    bowl.contains("\"gt6ce:block/material_icons/dull/blocksolid\""),
                    "filtered rough crucible bowl must fall back to dull/blocksolid, got: " + bowl);
            assertEquals(MaterialTextureSet.DULL, shelfOwner, "filtered bookshelf_metal_steel must fall back to DULL");
        }
    }

    @Test
    void legacyPartDesignUsesOnlyMountedFaces() {
        String prefix = "block/machines/multiblockparts/metalwall/4/";
        PackResources art = memoryPack(
                "test_legacy_design_art",
                null,
                Map.of(
                        "textures/" + prefix + "colored/side.png", DUMMY_PNG,
                        "textures/" + prefix + "colored/top.png", DUMMY_PNG,
                        "textures/" + prefix + "overlay/bottom.png", DUMMY_PNG));
        PackResources filter = memoryPack(
                "test_legacy_design_filter", filterMcmeta("^textures/" + prefix + "colored/top\\.png$"), Map.of());

        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(art, filter))) {
            assertNull(
                    LegacyPartDesignModels.createModel(manager, "metalwalldense"),
                    "The dense wall must not borrow the regular wall's design");
            String json = LegacyPartDesignModels.createModel(manager, "metalwall");
            assertNotNull(json, "Legacy PNGs must make design 4 available");
            var children = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("children");
            var colored = children.getAsJsonObject("colored")
                    .getAsJsonArray("elements")
                    .get(0)
                    .getAsJsonObject()
                    .getAsJsonObject("faces");
            assertEquals(4, colored.size(), "Only the four colored sides should be generated");
            assertEquals(
                    0, colored.getAsJsonObject("north").get("tintindex").getAsInt(), "Colored sides must be tinted");
            var overlay = children.getAsJsonObject("overlay")
                    .getAsJsonArray("elements")
                    .get(0)
                    .getAsJsonObject()
                    .getAsJsonObject("faces");
            assertEquals(1, overlay.size(), "Only the mounted overlay face should be generated");
            assertTrue(
                    overlay.has("down") && !overlay.getAsJsonObject("down").has("tintindex"),
                    "The legacy bottom overlay must remain untinted");
            assertFalse(json.contains("colored/top"), "A filtered sprite must not be referenced");
        }
    }

    @Test
    void virtualCatalogPackSupportsOverrideAndFilter() throws IOException {
        PackResources virtualPack = VirtualAssetPackResources.catalogOnly(VIRTUAL_PACK_ID);
        byte[] overrideModel = "{\"parent\":\"minecraft:block/stone\"}".getBytes(StandardCharsets.UTF_8);
        byte[] overrideBlockstate =
                "{\"variants\":{\"\":{\"model\":\"minecraft:block/stone\"}}}".getBytes(StandardCharsets.UTF_8);
        byte[] overrideGroup =
                "{\"type\":\"remi:group\",\"name\":\"override\",\"priority\":1}".getBytes(StandardCharsets.UTF_8);
        PackResources highPack = memoryPack(
                HIGH_PACK_ID,
                filterMcmeta(
                        "^models/item/compass_center\\.json$",
                        "^blockstates/stone_marble_bricks\\.json$",
                        "^stack_groups/material_forms/functional_drinks\\.json$"),
                Map.of(
                        "models/item/cryo_distillation_main.json", overrideModel,
                        "blockstates/stone_slate_bricks.json", overrideBlockstate,
                        "stack_groups/material_forms/functional_co2_laser.json", overrideGroup));

        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(virtualPack, highPack))) {
            Predicate<ResourceLocation> gtNamespace =
                    id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace());

            var itemModels = manager.listResources("models/item", gtNamespace);
            ResourceLocation plainModel = gtResource("models/item/compass_north.json");
            String plainModelJson = readResource(manager, plainModel);
            assertTrue(JsonParser.parseString(plainModelJson).isJsonObject(), "Invalid virtual model JSON");
            assertEquals(VIRTUAL_PACK_ID, listedPackId(itemModels, plainModel));
            assertEnumeratedMatches(itemModels, plainModel, plainModelJson);

            var machineModels = manager.listResources("models/block/machine/energy", gtNamespace);
            ResourceLocation compositeModel = gtResource("models/block/machine/energy/reactor_core.json");
            String compositeJson = readResource(manager, compositeModel);
            var compositeObject = JsonParser.parseString(compositeJson).getAsJsonObject();
            assertTrue(
                    compositeObject.has("loader")
                            && VirtualAssetPackResources.COMPOSITE_LOADER.equals(
                                    compositeObject.get("loader").getAsString()),
                    "Composite model must carry the active version's loader, got: " + compositeJson);
            assertEquals(VIRTUAL_PACK_ID, listedPackId(machineModels, compositeModel));
            assertEnumeratedMatches(machineModels, compositeModel, compositeJson);

            ResourceLocation overriddenModel = gtResource("models/item/cryo_distillation_main.json");
            String overriddenModelJson = readResource(manager, overriddenModel);
            assertTrue(
                    overriddenModelJson.contains("minecraft:block/stone"),
                    "Higher pack override must win over the virtual model, got: " + overriddenModelJson);
            assertEquals(HIGH_PACK_ID, listedPackId(itemModels, overriddenModel));
            assertEnumeratedMatches(itemModels, overriddenModel, overriddenModelJson);

            ResourceLocation filteredModel = gtResource("models/item/compass_center.json");
            assertTrue(manager.getResource(filteredModel).isEmpty());
            assertNull(listedPackId(itemModels, filteredModel));

            var blockstates = manager.listResources("blockstates", gtNamespace);
            ResourceLocation keptState = gtResource("blockstates/stone_limestone_bricks.json");
            String keptStateJson = readResource(manager, keptState);
            assertTrue(JsonParser.parseString(keptStateJson).isJsonObject(), "Invalid virtual blockstate JSON");
            assertEquals(VIRTUAL_PACK_ID, listedPackId(blockstates, keptState));
            assertEnumeratedMatches(blockstates, keptState, keptStateJson);

            ResourceLocation overriddenState = gtResource("blockstates/stone_slate_bricks.json");
            String overriddenStateJson = readResource(manager, overriddenState);
            assertTrue(
                    overriddenStateJson.contains("minecraft:block/stone"),
                    "Higher pack override must win over the virtual blockstate, got: " + overriddenStateJson);
            assertEquals(HIGH_PACK_ID, listedPackId(blockstates, overriddenState));
            assertEnumeratedMatches(blockstates, overriddenState, overriddenStateJson);

            ResourceLocation filteredState = gtResource("blockstates/stone_marble_bricks.json");
            assertTrue(manager.getResource(filteredState).isEmpty());
            assertNull(listedPackId(blockstates, filteredState));

            var groups = manager.listResources("stack_groups/material_forms", gtNamespace);
            var allGroups = manager.listResources("stack_groups", gtNamespace);
            ResourceLocation keptGroup = gtResource("stack_groups/material_forms/functional_chemical_bottles.json");
            String keptGroupJson = readResource(manager, keptGroup);
            assertTrue(JsonParser.parseString(keptGroupJson).isJsonObject(), "Invalid virtual stack group JSON");
            assertEquals(VIRTUAL_PACK_ID, listedPackId(groups, keptGroup));
            assertEquals(VIRTUAL_PACK_ID, listedPackId(allGroups, keptGroup));
            assertEnumeratedMatches(groups, keptGroup, keptGroupJson);
            assertEnumeratedMatches(allGroups, keptGroup, keptGroupJson);

            ResourceLocation overriddenGroup = gtResource("stack_groups/material_forms/functional_co2_laser.json");
            String overriddenGroupJson = readResource(manager, overriddenGroup);
            assertTrue(
                    overriddenGroupJson.contains("\"name\":\"override\""),
                    "Higher pack override must win over the virtual stack group, got: " + overriddenGroupJson);
            assertEquals(HIGH_PACK_ID, listedPackId(groups, overriddenGroup));
            assertEquals(HIGH_PACK_ID, listedPackId(allGroups, overriddenGroup));
            assertEnumeratedMatches(groups, overriddenGroup, overriddenGroupJson);
            assertEnumeratedMatches(allGroups, overriddenGroup, overriddenGroupJson);

            ResourceLocation filteredGroup = gtResource("stack_groups/material_forms/functional_drinks.json");
            assertTrue(manager.getResource(filteredGroup).isEmpty());
            assertNull(listedPackId(groups, filteredGroup));
            assertNull(listedPackId(allGroups, filteredGroup));
        }
    }

    @Test
    void placeholderPackServesSmelteryHopperModelsAndSixWayStates() throws IOException {
        List<String> hulls = SAMPLE_HULL_IDS;
        List<String> hoppers = new ArrayList<>(SIX_WAY_HOPPER_IDS);
        hoppers.addAll(SAMPLE_PLAIN_HOPPER_IDS);
        List<String> blockModels = new ArrayList<>(hulls);
        blockModels.addAll(SAMPLE_PLAIN_HOPPER_IDS);

        List<ResourceLocation> hullLocations =
                hulls.stream().map(ResourceFilterPackTest::gtResource).toList();
        List<ResourceLocation> hopperLocations =
                hoppers.stream().map(ResourceFilterPackTest::gtResource).toList();

        Predicate<ResourceLocation> gtNamespace = id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace());
        byte[] childModel =
                "{\"parent\":\"gt6ce:block/blocks/crucible_faucet_bronze\"}".getBytes(StandardCharsets.UTF_8);
        byte[] externalChildModel = "{\"parent\":\"gt6ce:item/hopper_lead\"}".getBytes(StandardCharsets.UTF_8);
        byte[] overriddenHopperModel = GOLD_BLOCK_MODEL_JSON.getBytes(StandardCharsets.UTF_8);
        ResourceLocation stickModel = ResourceLocation.fromNamespaceAndPath("minecraft", "models/item/stick.json");
        PackResources placeholderPack =
                VirtualAssetPackResources.catalogWithPlaceholders(PLACEHOLDER_PACK_ID, hullLocations, hopperLocations);
        PackResources childPack = namespacedMemoryPack(
                PLACEHOLDER_CHILD_PACK_ID,
                null,
                Map.of(
                        gtResource("models/block/custom_faucet_child.json"),
                        childModel,
                        stickModel,
                        externalChildModel,
                        gtResource("models/block/blocks/hopper_lead.json"),
                        overriddenHopperModel));

        try (var manager =
                new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(placeholderPack, childPack))) {
            var blockModelsListed = manager.listResources("models/block/blocks", gtNamespace);
            var itemModels = manager.listResources("models/item", gtNamespace);
            assertEquals(blockModels.size(), blockModelsListed.size(), "Expected generated models/block/blocks count");
            for (String id : blockModels) {
                ResourceLocation model = gtResource("models/block/blocks/" + id + ".json");
                assertTrue(blockModelsListed.containsKey(model), "Missing generated block model " + model);
                String expectedPack = "hopper_lead".equals(id) ? PLACEHOLDER_CHILD_PACK_ID : PLACEHOLDER_PACK_ID;
                assertEquals(expectedPack, listedPackId(blockModelsListed, model));
            }
            ResourceLocation faucetParent = gtResource("models/block/blocks/crucible_faucet_bronze.json");
            assertEquals(IRON_BLOCK_MODEL_JSON, readResource(manager, faucetParent));
            assertEnumeratedMatches(blockModelsListed, faucetParent, IRON_BLOCK_MODEL_JSON);
            ResourceLocation faucetItem = gtResource("models/item/crucible_faucet_bronze.json");
            assertEquals("gt6ce:block/blocks/crucible_faucet_bronze", modelParent(manager, faucetItem));

            ResourceLocation child = gtResource("models/block/custom_faucet_child.json");
            String childJson = readResource(manager, child);
            List<ResourceLocation> faucetChain =
                    assertModelChain(manager, child, "gt6ce:block/blocks/crucible_faucet_bronze");
            assertEquals(IRON_BLOCK_MODEL_JSON, readResource(manager, faucetChain.get(1)));
            var blockModelsOfChild = manager.listResources("models/block", gtNamespace);
            assertTrue(blockModelsOfChild.containsKey(child));
            assertEnumeratedMatches(blockModelsOfChild, child, childJson);

            List<ResourceLocation> hopperChain =
                    assertModelChain(manager, stickModel, "gt6ce:item/hopper_lead", "gt6ce:block/blocks/hopper_lead");
            ResourceLocation hopperItemModel = hopperChain.get(1);
            assertEquals(PLACEHOLDER_PACK_ID, listedPackId(itemModels, hopperItemModel));
            assertEnumeratedMatches(itemModels, hopperItemModel, readResource(manager, hopperItemModel));
            ResourceLocation hopperBlockModel = hopperChain.get(2);
            String hopperBlockJson = readResource(manager, hopperBlockModel);
            assertEquals(GOLD_BLOCK_MODEL_JSON, hopperBlockJson);
            assertEquals(PLACEHOLDER_CHILD_PACK_ID, listedPackId(blockModelsListed, hopperBlockModel));
            assertEnumeratedMatches(blockModelsListed, hopperBlockModel, hopperBlockJson);

            for (String id : SIX_WAY_HOPPER_IDS) {
                boolean queue = id.startsWith("queue_");
                String blockstate = readResource(manager, gtResource("blockstates/" + id + ".json"));
                assertEquals(sixWayBlockstate(queue ? "queuehopper" : "hopper"), blockstate);
                String item = readResource(manager, gtResource("models/item/" + id + ".json"));
                String expectedItem = queue
                        ? "{\"parent\":\"gt6ce:block/machine/queuehopper_north\"}"
                        : "{\"parent\":\"gt6ce:block/machine/hopper\"}";
                assertEquals(expectedItem, item);
                ResourceLocation blocksModel = gtResource("models/block/blocks/" + id + ".json");
                assertTrue(manager.getResource(blocksModel).isEmpty());
                assertFalse(blockModelsListed.containsKey(blocksModel));
            }

            for (String id : SAMPLE_PLAIN_HOPPER_IDS) {
                String blockstate = readResource(manager, gtResource("blockstates/" + id + ".json"));
                assertEquals(STONE_BLOCKSTATE_JSON, blockstate);
                String item = readResource(manager, gtResource("models/item/" + id + ".json"));
                assertEquals("{\"parent\":\"gt6ce:block/blocks/" + id + "\"}", item);
            }
            ResourceLocation unoverriddenHopperModel = gtResource("models/block/blocks/queue_hopper_lead.json");
            assertEquals(IRON_BLOCK_MODEL_JSON, readResource(manager, unoverriddenHopperModel));

            List<String> placeholders = new ArrayList<>(hulls);
            placeholders.addAll(hoppers);
            var blockstates = manager.listResources("blockstates", gtNamespace);
            for (String id : placeholders) {
                assertTrue(blockstates.containsKey(gtResource("blockstates/" + id + ".json")));
                assertTrue(itemModels.containsKey(gtResource("models/item/" + id + ".json")));
                assertFalse(
                        VirtualBlockstateCatalog.contains(id),
                        "Placeholder blockstate " + id + " must not overlap the virtual blockstate catalog");
            }
            for (String id : blockModels) {
                assertFalse(
                        VirtualModelCatalog.contains("block/blocks/" + id),
                        "Generated block model block/blocks/" + id + " must not overlap the virtual model catalog");
            }
        }
    }

    private static String sixWayBlockstate(String modelPrefix) {
        StringBuilder json = new StringBuilder("{\"variants\":{");
        for (int i = 0; i < SIX_WAY_FACINGS.length; i++) {
            if (i > 0) json.append(',');
            json.append("\"facing=")
                    .append(SIX_WAY_FACINGS[i])
                    .append("\":{\"model\":\"gt6ce:block/machine/")
                    .append(modelPrefix)
                    .append('_')
                    .append(SIX_WAY_FACINGS[i])
                    .append("\"}");
        }
        return json.append("}}").toString();
    }

    private static ResourceLocation gtResource(String path) {
        return ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path);
    }

    @Nullable
    private static String listedPackId(Map<ResourceLocation, Resource> listed, ResourceLocation id) {
        Resource resource = listed.get(id);
        return resource == null ? null : resource.sourcePackId();
    }

    private static String readResource(ResourceManager manager, ResourceLocation id) throws IOException {
        var resource = manager.getResource(id);
        assertTrue(resource.isPresent(), "Missing resource: " + id);
        try (InputStream in = resource.get().open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void assertEnumeratedMatches(
            Map<ResourceLocation, Resource> listed, ResourceLocation id, String expected) throws IOException {
        Resource resource = listed.get(id);
        assertNotNull(resource, "Listing must contain " + id);
        try (InputStream in = resource.open()) {
            assertEquals(expected, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Nullable
    private static ResourceLocation modelJsonOf(String modelReference) {
        ResourceLocation reference = ResourceLocation.tryParse(modelReference);
        if (reference == null) return null;
        return ResourceLocation.fromNamespaceAndPath(
                reference.getNamespace(), "models/" + reference.getPath() + ".json");
    }

    private static String modelParent(ResourceManager manager, ResourceLocation id) throws IOException {
        var model = JsonParser.parseString(readResource(manager, id)).getAsJsonObject();
        var parent = model.get("parent");
        assertNotNull(parent, "Model " + id + " must declare a parent");
        return parent.getAsString();
    }

    private static List<ResourceLocation> assertModelChain(
            ResourceManager manager, ResourceLocation start, String... expectedParents) throws IOException {
        List<ResourceLocation> chain = new ArrayList<>();
        ResourceLocation current = start;
        for (String expectedParent : expectedParents) {
            chain.add(current);
            String parent = modelParent(manager, current);
            assertEquals(expectedParent, parent, "Model " + current + " parent mismatch");
            ResourceLocation next = modelJsonOf(parent);
            assertNotNull(next, "Model parent must parse: " + parent);
            current = next;
        }
        chain.add(current);
        return chain;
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
        files.forEach((rel, bytes) -> namespaced.put(gtResource(rel), bytes));
        return namespacedMemoryPack(id, packMcmeta, namespaced);
    }

    private static PackResources namespacedMemoryPack(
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

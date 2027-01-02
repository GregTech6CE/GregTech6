package gregtech.gametest;

import static gregtech.testcompat.TestResourcePacks.SIX_WAY_HOPPER_IDS;
import static gregtech.testcompat.TestResourcePacks.crateFrameProbe;
import static gregtech.testcompat.TestResourcePacks.gtResource;

import gregtech.content.block.inventory.BottleCrateBlock;
import gregtech.content.registry.GTHoppers;
import gregtech.content.registry.GTSmeltery;
import gregtech.content.registry.RegisteredBlock;
import gregtech.engine.resource.VirtualAssetPackResources;
import gregtech.engine.resource.VirtualBlockstateCatalog;
import gregtech.engine.resource.VirtualModelCatalog;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.packs.PackType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ResourceFilterPackTests {
    private ResourceFilterPackTests() {}

    @GameTest(template = "test_empty", batch = "resource_filter_pack")
    public static void registeredSteelCrateUsesMountedFrameTextures(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.get(gtResource("bottle_crate_steel"));
        helper.assertTrue(block instanceof BottleCrateBlock, "missing steel bottle crate");
        var crate = (BottleCrateBlock) block;
        helper.assertTrue(
                "gt6ce:block/material_icons/metallic/casingmachine".equals(crate.frameTexture(crateFrameProbe(false))),
                "registered steel crate must use the metallic override");
        helper.assertTrue(
                "gt6ce:block/material_icons/dull/casingmachine".equals(crate.frameTexture(crateFrameProbe(true))),
                "registered steel crate must fall back to dull after filtering");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "resource_filter_pack")
    public static void registeredSmelteryAndHoppersHavePlaceholders(GameTestHelper helper) {
        try (var pack = VirtualAssetPackResources.catalogWithPlaceholders("test_registered_placeholders")) {
            checkPlaceholders(helper, pack, "crucible", GTSmeltery.crucibles());
            checkPlaceholders(helper, pack, "basin", GTSmeltery.basins());
            checkPlaceholders(helper, pack, "mold", GTSmeltery.molds());
            checkPlaceholders(helper, pack, "crossing", GTSmeltery.crossings());
            checkPlaceholders(helper, pack, "faucet", GTSmeltery.faucets());
            checkPlaceholders(helper, pack, "hopper", GTHoppers.hoppers());
            checkPlaceholders(helper, pack, "queue hopper", GTHoppers.queues());
        }
        helper.succeed();
    }

    private static void checkPlaceholders(
            GameTestHelper helper, VirtualAssetPackResources pack, String group, List<? extends RegisteredBlock<?>> blocks) {
        helper.assertTrue(blocks.stream().anyMatch(RegisteredBlock::isPresent), "no registered " + group);
        for (var block : blocks) {
            if (!block.isPresent()) continue;
            String id = block.getId().getPath();
            helper.assertTrue(!VirtualBlockstateCatalog.contains(id), "shadowed placeholder blockstate for " + id);
            helper.assertTrue(
                    pack.getResource(PackType.CLIENT_RESOURCES, gtResource("blockstates/" + id + ".json")) != null,
                    "missing placeholder blockstate for " + id);
            helper.assertTrue(
                    pack.getResource(PackType.CLIENT_RESOURCES, gtResource("models/item/" + id + ".json")) != null,
                    "missing placeholder item model for " + id);
            String model = "block/blocks/" + id;
            boolean hasParent = pack.getResource(PackType.CLIENT_RESOURCES, gtResource("models/" + model + ".json")) != null;
            helper.assertTrue(!VirtualModelCatalog.contains(model), "shadowed placeholder model for " + id);
            helper.assertTrue(hasParent == !SIX_WAY_HOPPER_IDS.contains(id), "incorrect generated parent for " + id);
        }
    }
}

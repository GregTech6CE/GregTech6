package gregtech.gametest;

import static gregtech.gametest.FluidToolAccessTestSupport.containedFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.containerWithFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.countItem;
import static gregtech.gametest.FluidToolAccessTestSupport.verticalPipe;

import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Creative fluid tank catalog, handheld fills, filter routing, placed behavior, and placement rules. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CreativeFluidTankTests {
    private CreativeFluidTankTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeFluidTankRegistrationCatalogAndLegacyRemoval(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();

        // Legacy FluidDisplayItem (fluid_display and fluid_item_*) must be completely removed.
        helper.assertTrue(
                !BuiltInRegistries.ITEM.containsKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_display")),
                "Legacy gt6ce:fluid_display item must be removed");
        boolean anyLegacyFluidItem = BuiltInRegistries.ITEM.keySet().stream()
                .anyMatch(id -> "gt6ce".equals(id.getNamespace()) && id.getPath().startsWith("fluid_item_"));
        helper.assertTrue(!anyLegacyFluidItem, "Legacy gt6ce:fluid_item_* items must be removed");

        var tankItem = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));
        helper.assertTrue(
                tankItem instanceof gregtech.content.block.machine.CreativeFluidTankBlockItem,
                "gt6ce:creative_fluid_tank must be registered as CreativeFluidTankBlockItem");

        // Survival uncraftable: no crafting recipe may output gt6ce:creative_fluid_tank.
        boolean craftable = gregtech.bridge.recipe.RecipeLookupCompat.entries(level.getRecipeManager()).stream()
                .anyMatch(entry -> gregtech.bridge.recipe.RecipeLookupCompat.resultItem(entry.recipe(), lookup)
                        .is(tankItem));
        helper.assertTrue(!craftable, "gt6ce:creative_fluid_tank must have no crafting recipe");

        // Data round-trip, source normalization preserving fluid metadata, and container sampling.
        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);
        var flowingWaterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.FLOWING_WATER, 1000), lookup);
        var nitrogen = GTFluids.amount("Nitrogen", 1000);
        helper.assertTrue(!nitrogen.isEmpty(), "Nitrogen test fluid missing");
        var nitrogenTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(nitrogen, lookup);
        helper.assertTrue(
                waterTank.is(tankItem)
                        && lavaTank.is(tankItem)
                        && flowingWaterTank.is(tankItem)
                        && nitrogenTank.is(tankItem)
                        && gregtech.engine.fluid.CreativeFluidTankData.read(waterTank, lookup).fluid() == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.read(lavaTank, lookup).fluid() == Fluids.LAVA
                        && gregtech.engine.fluid.CreativeFluidTankData.read(flowingWaterTank, lookup).fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.read(nitrogenTank, lookup).fluid()
                                == nitrogen.fluid(),
                "CreativeFluidTankData failed to encode or normalize water/lava/flowing/GT6 fluids");

        var taggedFlowingNbt = new net.minecraft.nbt.CompoundTag();
        taggedFlowingNbt.putString("FluidName", "minecraft:flowing_water");
        taggedFlowingNbt.putInt("Amount", 500);
        var customFluidData = new net.minecraft.nbt.CompoundTag();
        customFluidData.putString("gt_custom", "keep");
        taggedFlowingNbt.put("Tag", customFluidData);
        var taggedFlowing = gregtech.bridge.stack.NbtCompat.readFluid(taggedFlowingNbt, lookup);
        var normalizedTagged = gregtech.engine.fluid.CreativeFluidTankData.normalize(taggedFlowing);
        var plainWater = FluidAmount.of(Fluids.WATER, 1000);
        helper.assertTrue(
                normalizedTagged.fluid() == Fluids.WATER
                        && normalizedTagged.amount() == 1000
                        && !normalizedTagged.sameFluid(plainWater),
                "CreativeFluidTankData.normalize dropped custom fluid NBT/components on flowing->source conversion");

        var filledDrum = containerWithFluid(
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"))),
                nitrogen);
        helper.assertTrue(
                gregtech.engine.fluid.CreativeFluidTankData.sampleFromItem(filledDrum).fluid() == nitrogen.fluid()
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .sampleFromItem(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET))
                                        .fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData.sampleFromItem(nitrogenTank).fluid()
                                == nitrogen.fluid()
                        && containedFluid(filledDrum).amount() == 1000,
                "CreativeFluidTankData.sampleFromItem failed to read fluid non-consumingly from drum/bucket/creative tank");

        // No dedicated creative fluids tab; fluid_containers lists empty, water, and lava creative tanks adjacently.
        helper.assertTrue(
                !gregtech.content.creative.CreativeTabCatalog.FAMILIES.contains("fluids"),
                "Dedicated creative fluids tab must be removed");
        var containerTabStacks = java.util.List.copyOf(
                gregtech.bootstrap.registration.OriginCreativeContents.contents("fluid_containers"));
        int emptyIdx = -1;
        int creativeTankCount = 0;
        for (int i = 0; i < containerTabStacks.size(); i++) {
            var s = containerTabStacks.get(i);
            if (!s.is(tankItem)) continue;
            creativeTankCount++;
            if (!gregtech.engine.fluid.CreativeFluidTankData.hasFluid(s)) emptyIdx = i;
        }
        helper.assertTrue(
                creativeTankCount == 3
                        && emptyIdx >= 0
                        && emptyIdx + 2 < containerTabStacks.size()
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .read(containerTabStacks.get(emptyIdx + 1), lookup)
                                        .fluid()
                                == Fluids.WATER
                        && gregtech.engine.fluid.CreativeFluidTankData
                                        .read(containerTabStacks.get(emptyIdx + 2), lookup)
                                        .fluid()
                                == Fluids.LAVA
                        && gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(
                                containerTabStacks.get(emptyIdx + 1))
                        && gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(
                                containerTabStacks.get(emptyIdx + 2))
                        && !gregtech.engine.fluid.CreativeFluidTankData.isDefaultCatalogTank(nitrogenTank),
                "fluid_containers tab must include empty, water, and lava creative tanks adjacently and no others");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeFluidTankHandheldFillsAttachmentsAndCrucible(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var drumPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var tapPos = drumPos.north();
        var funnelPos = drumPos.east();
        var gasDrumPos = helper.absolutePos(new BlockPos(3, 1, 2));
        var nozzlePos = gasDrumPos.north();
        var cruciblePos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        Block capNozzleBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "cap_nozzle"));
        Block crucibleBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.SmeltingCrucibleBlock)
                .findFirst()
                .orElseThrow();

        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(gasDrumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(nozzlePos, capNozzleBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var gasDrum = (TankBlockEntity) level.getBlockEntity(gasDrumPos);
        var crucible = (gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        helper.assertTrue(drum != null && gasDrum != null && crucible != null, "Attachment/crucible fixture missing");

        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var nitrogen = GTFluids.amount("Nitrogen", 1000);
        helper.assertTrue(!nitrogen.isEmpty(), "Nitrogen fluid missing");
        var nitrogenTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(nitrogen, lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // Tap must never accept creative tank fills; fluid_funnel fills full tank and preserves handheld tank.
            player.getInventory().setItem(0, waterTank.copy());
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(drum.getFluidInTank(0).isEmpty(), "Creative fluid tank unexpectedly filled tap");

            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.EAST, funnelPos, false);
            var funnelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0)
                            && player.getMainHandItem().is(waterTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.WATER,
                    "Creative fluid tank failed to fill drum through fluid_funnel");

            // cap_nozzle rejects liquid water and fills full tank with gas Nitrogen.
            var capNozzleHit = new net.minecraft.world.phys.BlockHitResult(
                    nozzlePos.getCenter(), Direction.NORTH, nozzlePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, capNozzleHit);
            helper.assertTrue(gasDrum.getFluidInTank(0).isEmpty(), "cap_nozzle accepted liquid water");

            player.getInventory().setItem(0, nitrogenTank.copy());
            var capGasRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, capNozzleHit);
            helper.assertTrue(
                    capGasRes.consumesAction()
                            && gasDrum.getFluidInTank(0).amount() == gasDrum.getTankCapacity(0)
                            && gasDrum.getFluidInTank(0).fluid() == nitrogen.fluid()
                            && player.getMainHandItem().is(nitrogenTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == nitrogen.fluid(),
                    "Creative fluid tank failed to fill gas through cap_nozzle");

            // Creative external water bucket on crucible preserves water bucket without consuming it,
            // and pre-filled creative lava tank fills crucible without consuming itself.
            var crucibleHit = new net.minecraft.world.phys.BlockHitResult(
                    cruciblePos.getCenter(), Direction.UP, cruciblePos, false);
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var bucketCrucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    bucketCrucibleRes.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET),
                    "Creative water bucket on crucible unexpectedly consumed the held bucket");

            player.getInventory().setItem(0, lavaTank.copy());
            var lavaCrucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    lavaCrucibleRes.consumesAction()
                            && player.getMainHandItem().is(lavaTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.LAVA
                            && crucible.getContentView().stream()
                                    .anyMatch(s -> (s.material == gregtech.content.material.Materials.Lava
                                                    || s.material == gregtech.content.material.Materials.Obsidian)
                                            && s.amount > 0),
                    "Creative lava tank failed to pour into crucible cleanly");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 60)
    public static void creativeFluidTankSurvivalFilterRoutingAndAntiDupe(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var drumPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var funnelPos = drumPos.north();
        var tapDrumPos = helper.absolutePos(new BlockPos(1, 1, 4));
        var tapPos = tapDrumPos.north();
        var barePipe = verticalPipe(helper, 2, 2);
        var fluidFilteredPipe = verticalPipe(helper, 3, 2);
        var creativeFilteredPipe = verticalPipe(helper, 3, 4);
        var barePipePos = barePipe.getBlockPos();
        var fluidFilteredPipePos = fluidFilteredPipe.getBlockPos();
        var creativeFilteredPipePos = creativeFilteredPipe.getBlockPos();
        var bareSink = FluidNetworkTests.drum(helper, barePipePos.below());
        var survivalSink = FluidNetworkTests.drum(helper, fluidFilteredPipePos.below());
        var creativeSink = FluidNetworkTests.drum(helper, creativeFilteredPipePos.below());
        var itemPipePos = helper.absolutePos(new BlockPos(4, 1, 4));
        var mixerPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var cruciblePos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block itemPipeBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_pipe_medium_brass"));
        Block mixerBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        Block crucibleBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.SmeltingCrucibleBlock)
                .findFirst()
                .orElseThrow();

        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(tapDrumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(itemPipePos, itemPipeBlock.defaultBlockState());
        level.setBlockAndUpdate(mixerPos, mixerBlock.defaultBlockState());
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var tapDrum = (TankBlockEntity) level.getBlockEntity(tapDrumPos);
        var itemPipe = (gregtech.content.transport.pipe.item.ItemPipeBlockEntity) level.getBlockEntity(itemPipePos);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var crucible = (gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        helper.assertTrue(
                drum != null && tapDrum != null && bareSink != null && survivalSink != null
                        && creativeSink != null && itemPipe != null && mixer != null && crucible != null,
                "Creative fluid tank fixture incomplete");

        var fluidFilterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_filter"));
        var itemFilterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_filter"));
        var retrieverItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "item_retriever_cover"));
        helper.assertTrue(
                fluidFilteredPipe.attachCover(Direction.UP, new ItemStack(fluidFilterItem))
                        && creativeFilteredPipe.attachCover(Direction.UP, new ItemStack(fluidFilterItem))
                        && itemPipe.attachCover(Direction.UP, new ItemStack(itemFilterItem))
                        && itemPipe.attachCover(Direction.DOWN, new ItemStack(retrieverItem)),
                "Failed to attach test filter covers");

        var waterTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.WATER, 1000), lookup);
        var lavaTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                FluidAmount.of(Fluids.LAVA, 1000), lookup);
        var creosote = GTFluids.amount("Oil_Creosote", 1000);
        var creosoteTank = gregtech.engine.fluid.CreativeFluidTankData.createStack(creosote, lookup);

        // Anti-dupe: finite crafting fluid ingredients must reject creative fluid tanks.
        helper.assertTrue(
                !new gregtech.content.recipe.FiniteBottleFillingRecipe.ContainerIngredient("Water").test(waterTank)
                        && !new gregtech.content.recipe.QuarterFluidCraftingIngredient("Water").test(waterTank)
                        && !gregtech.content.recipe.CreosoteAxleRecipe.creosote().test(creosoteTank),
                "Finite crafting fluid ingredients unexpectedly accepted gt6ce:creative_fluid_tank");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(true);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

            // 1. Handheld pre-filled creative tank fills funnel, pipe, mixer, crucible without consuming itself,
            //    even when TANKS_REQUIRE_FLUID_TOOLS is enabled; tap stays drain-only.
            player.getInventory().setItem(0, waterTank.copy());
            for (BlockPos target : java.util.List.of(tapPos, funnelPos, barePipePos, mixerPos)) {
                var hit = new net.minecraft.world.phys.BlockHitResult(target.getCenter(), Direction.UP, target, false);
                player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            }
            helper.assertTrue(
                    tapDrum.getFluidInTank(0).isEmpty()
                            && drum.getFluidInTank(0).fluid() == Fluids.WATER
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0)
                            && bareSink.getFluidInTank(0).equals(FluidAmount.of(Fluids.WATER, barePipe.spec().bandwidthPerTank()))
                            && barePipe.getFluidInTank(0).isEmpty()
                            && mixer.getTanksInput()[0].getFluid().fluid() == Fluids.WATER
                            && player.getMainHandItem().is(waterTank.getItem())
                            && gregtech.engine.fluid.CreativeFluidTankData
                                            .read(player.getMainHandItem(), lookup)
                                            .fluid()
                                    == Fluids.WATER,
                    "Pre-filled creative tank failed to fill targets without consuming itself");

            // Drum direct click also works with TANKS_REQUIRE_FLUID_TOOLS=true.
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    drum.getFluidInTank(0).fluid() == Fluids.WATER
                            && drum.getFluidInTank(0).amount() == drum.getTankCapacity(0),
                    "Pre-filled creative tank failed to fill drum directly with TANKS_REQUIRE_FLUID_TOOLS=true");

            player.getInventory().setItem(0, lavaTank.copy());
            var crucibleHit = new net.minecraft.world.phys.BlockHitResult(
                    cruciblePos.getCenter(), Direction.UP, cruciblePos, false);
            var crucibleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, crucibleHit);
            helper.assertTrue(
                    crucibleRes.consumesAction()
                            && crucible.getContentView().stream()
                                    .anyMatch(s -> (s.material == gregtech.content.material.Materials.Lava
                                                    || s.material == gregtech.content.material.Materials.Obsidian)
                                            && s.amount > 0)
                            && player.getMainHandItem().is(lavaTank.getItem()),
                    "Pre-filled creative lava tank failed to fill crucible cleanly");

            // 2. Sampling a creative tank on a filter must not also deliver fluid to a connected receiver.
            player.getInventory().setItem(0, waterTank.copy());
            var sampled = gregtech.content.cover.UtilityCoverInteraction.sample(waterTank);
            helper.assertTrue(
                    sampled.fluid() == Fluids.WATER && sampled.amount() == 1000,
                    "UtilityCoverInteraction.sample did not normalize pre-filled creative tank to 1000 mB");
            var coverHit = new net.minecraft.world.phys.BlockHitResult(
                    fluidFilteredPipePos.getCenter(), Direction.UP, fluidFilteredPipePos, false);
            var coverRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, coverHit);
            var storedFilter = gregtech.content.cover.CoverUtilityBehaviors.fluidFilter(
                    fluidFilteredPipe.getCover(Direction.UP), lookup);
            helper.assertTrue(
                    coverRes.consumesAction()
                            && storedFilter.fluid() == Fluids.WATER
                            && storedFilter.amount() == 1000
                            && survivalSink.getFluidInTank(0).isEmpty(),
                    "Survival click on fluid_filter cover failed to sample or leaked into the drum");

            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var creativeCoverHit = new net.minecraft.world.phys.BlockHitResult(
                    creativeFilteredPipePos.getCenter(), Direction.UP, creativeFilteredPipePos, false);
            var creativeCoverRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeCoverHit);
            var creativeStoredFilter = gregtech.content.cover.CoverUtilityBehaviors.fluidFilter(
                    creativeFilteredPipe.getCover(Direction.UP), lookup);
            helper.assertTrue(
                    creativeCoverRes.consumesAction()
                            && creativeStoredFilter.fluid() == Fluids.WATER
                            && creativeStoredFilter.amount() == 1000
                            && creativeSink.getFluidInTank(0).isEmpty(),
                    "Creative click on fluid_filter cover failed to sample or leaked into the drum");

            // 3. Item filter & retriever covers must reject pre-filled creative tanks.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            for (Direction face : java.util.List.of(Direction.UP, Direction.DOWN)) {
                var itemFilterHit = new net.minecraft.world.phys.BlockHitResult(
                        itemPipePos.getCenter(), face, itemPipePos, false);
                var itemFilterRes = player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, itemFilterHit);
                helper.assertTrue(
                        !itemFilterRes.consumesAction()
                                && gregtech.content.cover.CoverUtilityBehaviors.itemFilter(
                                                itemPipe.getCover(face), lookup)
                                        .isEmpty(),
                        "Item filter/retriever accepted pre-filled creative tank on " + face);
            }
            helper.assertTrue(
                    !gregtech.content.cover.CoverUtilityBehaviors.setItemFilter(
                            new ItemStack(itemFilterItem), waterTank, lookup),
                    "CoverUtilityBehaviors.setItemFilter unexpectedly accepted pre-filled creative tank");
        } finally {
            player.closeContainer();
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 60)
    public static void creativeFluidTankPlacedBehaviorPermissionsAndAutoOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pipe = verticalPipe(helper, 2, 2);
        var sink = FluidNetworkTests.drum(helper, pipe.getBlockPos().below());
        var tankPos = pipe.getBlockPos().above();
        var floorPos = helper.absolutePos(new BlockPos(4, 1, 2));

        Block creativeTankBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));

        level.setBlockAndUpdate(tankPos, creativeTankBlock.defaultBlockState());
        level.setBlockAndUpdate(floorPos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());

        var tank = (gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity) level.getBlockEntity(tankPos);
        helper.assertTrue(tank != null && sink != null, "Placed creative tank fixture incomplete");

        // External fill is always rejected.
        helper.assertTrue(
                tank.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE) == 0
                        && tank.lockedFluid().isEmpty(),
                "Placed creative tank accepted external fill");

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setPos(tankPos.getX() + 0.5, tankPos.getY(), tankPos.getZ() + 0.5);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // Right-clicking an empty placed creative tank with a water bucket must NOT set its fluid; it opens GUI.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var tankHit = new net.minecraft.world.phys.BlockHitResult(tankPos.getCenter(), Direction.NORTH, tankPos, false);
            var openRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    openRes.consumesAction()
                            && tank.lockedFluid().isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu,
                    "Empty creative tank must open GUI rather than accept container right-click setting");

            // Survival player attempting to mutate fluid via C2S packet must be rejected (anti-dupe).
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            new gregtech.network.PacketSetCreativeTankFluid(
                            player.containerMenu.containerId, FluidAmount.of(Fluids.LAVA, 1000))
                    .apply(player);
            helper.assertTrue(
                    tank.lockedFluid().isEmpty(),
                    "Survival player was able to configure placed creative tank via packet");

            // Creative player configuring hazardous hot/acid/power-conducting fluids via packet succeeds without meltdown.
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var acidFluid = BuiltInRegistries.FLUID.stream()
                    .filter(gregtech.engine.fluid.FluidHazards::isAcid)
                    .findFirst()
                    .orElse(Fluids.EMPTY);
            var steam = GTFluids.amount("Steam", 1000);
            helper.assertTrue(acidFluid != Fluids.EMPTY && !steam.isEmpty(), "Acid/steam fluids missing");
            for (var hazardous : java.util.List.of(
                    FluidAmount.of(Fluids.LAVA, 1000), FluidAmount.of(acidFluid, 1000), steam)) {
                new gregtech.network.PacketSetCreativeTankFluid(player.containerMenu.containerId, hazardous)
                        .apply(player);
                gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity.serverTick(
                        level, tankPos, level.getBlockState(tankPos), tank);
                helper.assertTrue(
                        !tank.isRemoved()
                                && level.getBlockState(tankPos).is(creativeTankBlock)
                                && tank.lockedFluid().fluid() == hazardous.fluid(),
                        "Creative tank failed hazard immunity for " + hazardous.fluid());
            }

            // Lock to Water and verify infinite capability drain + auto-output into connected pipe.
            new gregtech.network.PacketSetCreativeTankFluid(
                            player.containerMenu.containerId, FluidAmount.of(Fluids.WATER, 1000))
                    .apply(player);
            player.closeContainer();

            GTFluidHandler cap = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, tankPos, Direction.NORTH);
            GTFluidHandler unsidedCap = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, tankPos, null);
            helper.assertTrue(cap != null && unsidedCap != null, "Creative tank missing GTFluidHandler block capability");
            var sidedInspection = gregtech.engine.fluid.FluidStorageInspection.read(tank, cap);
            var unsidedInspection = gregtech.engine.fluid.FluidStorageInspection.read(tank, unsidedCap);
            helper.assertTrue(
                    cap.getFluidAmountLong(0) == Long.MAX_VALUE
                            && cap.getTankCapacityLong(0) == Long.MAX_VALUE
                            && unsidedCap.getFluidAmountLong(0) == Long.MAX_VALUE
                            && unsidedCap.getTankCapacityLong(0) == Long.MAX_VALUE
                            && sidedInspection.amount() == Long.MAX_VALUE
                            && sidedInspection.capacity() == Long.MAX_VALUE
                            && unsidedInspection.equals(sidedInspection),
                    "Sided and unsided creative tank capabilities must both expose Long.MAX_VALUE amount and capacity");

            // Block entity save/load must preserve custom fluid NBT/components (including 1.20.1 null-lookup load).
            var customFluidTag = new net.minecraft.nbt.CompoundTag();
            customFluidTag.putString("FluidName", "minecraft:water");
            customFluidTag.putInt("Amount", 1000);
            var extraData = new net.minecraft.nbt.CompoundTag();
            extraData.putString("gt_trace", "reload_ok");
            customFluidTag.put("Tag", extraData);
            var customWater = gregtech.bridge.stack.NbtCompat.readFluid(customFluidTag, lookup);
            tank.setLockedFluid(customWater);
            var savedCustom = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(tank, lookup);
            tank.setLockedFluid(FluidAmount.EMPTY);
            gregtech.bridge.stack.NbtCompat.loadBlockEntity(tank, savedCustom, lookup);
            helper.assertTrue(
                    tank.lockedFluid().sameFluid(customWater)
                            && !tank.lockedFluid().sameFluid(FluidAmount.of(Fluids.WATER, 1000)),
                    "Creative tank lost custom fluid NBT/components across block entity save/load");
            tank.setLockedFluid(FluidAmount.of(Fluids.WATER, 1000));
            // Locked tank accepts and voids matching fluid, while still rejecting mismatched fluids.
            helper.assertTrue(
                    cap.isFluidValid(0, FluidAmount.of(Fluids.WATER, 1000))
                            && cap.fill(FluidAmount.of(Fluids.WATER, 2500), GTFluidHandler.FluidAction.EXECUTE) == 2500
                            && !cap.isFluidValid(0, FluidAmount.of(Fluids.LAVA, 1000))
                            && cap.fill(FluidAmount.of(Fluids.LAVA, 1000), GTFluidHandler.FluidAction.EXECUTE) == 0
                            && tank.lockedFluid().fluid() == Fluids.WATER,
                    "Locked creative tank failed matching-fluid voiding or mismatched-fluid rejection");
            var firstDrain = cap.drain(4000, GTFluidHandler.FluidAction.EXECUTE);
            var secondDrain = cap.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(
                    firstDrain.fluid() == Fluids.WATER
                            && firstDrain.amount() == 4000
                            && secondDrain.fluid() == Fluids.WATER
                            && secondDrain.amount() == Integer.MAX_VALUE
                            && tank.lockedFluid().fluid() == Fluids.WATER,
                    "Creative tank did not supply infinite fluid on repeated drains");

            tank.toggleAutoOutput();
            gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity.serverTick(
                    level, tankPos, level.getBlockState(tankPos), tank);
            helper.assertTrue(sink.getFluidInTank(0).isEmpty(), "auto-output only declares supply until tick end");

            // Container extraction rules on locked creative tank:
            // 1) Creative external bucket keeps empty bucket and deduplicates filled water bucket.
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Locked creative tank violated creative external bucket non-consumption/dedup rule");

            // 2) Creative GT6CE wooden bucket still exchanges like survival.
            var emptyWoodBucket = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "wooden_bucket_oak_empty"));
            var waterWoodBucket = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "wooden_bucket_oak_water"));
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(emptyWoodBucket));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(waterWoodBucket) && countItem(player, emptyWoodBucket) == 0,
                    "Locked creative tank failed survival-equivalent exchange for GT6CE wooden bucket in Creative");

            // 3) Survival external bucket consumes empty bucket and yields water bucket.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tankHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 0,
                    "Locked creative tank failed normal bucket exchange in Survival");

            // 4) Clicking non-fluid block with pre-filled creative tank places it with locked fluid preserved.
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            var prefilled = gregtech.engine.fluid.CreativeFluidTankData.createStack(
                    FluidAmount.of(Fluids.LAVA, 1000), lookup);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, prefilled.copy());
            var floorHit = new net.minecraft.world.phys.BlockHitResult(floorPos.getCenter(), Direction.UP, floorPos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, floorHit);
            var placedPos = floorPos.above();
            var placedBe = level.getBlockEntity(placedPos);
            helper.assertTrue(
                    placedBe instanceof gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity placedTank
                            && placedTank.lockedFluid().fluid() == Fluids.LAVA,
                    "Placing pre-filled creative tank on stone failed to preserve its locked fluid");
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(sink.getFluidInTank(0).equals(FluidAmount.of(Fluids.WATER, pipe.spec().bandwidthPerTank()))
                            && pipe.getFluidInTank(0).isEmpty() && tank.getFluidAmountLong(0) == Long.MAX_VALUE,
                    "one auto-output tick must deliver one pipe allowance without consuming the creative supply");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void creativeTankAndOrdinaryTankDirectPlacementBoundaries(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var creativePos = helper.absolutePos(new BlockPos(2, 1, 2));
        var drumPos = helper.absolutePos(new BlockPos(4, 1, 2));
        Block creativeBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "creative_fluid_tank"));
        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block pipeBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_large_steel"));
        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));

        level.setBlockAndUpdate(creativePos, creativeBlock.defaultBlockState());
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        var creativeTank = (gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity)
                level.getBlockEntity(creativePos);
        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(creativeTank != null && drum != null, "Placement fixture incomplete");
        drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE);

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(true);
        try {
            player.initInventoryMenu();
            player.setPos(creativePos.getX() + 0.5, creativePos.getY(), creativePos.getZ() + 2.5);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().selected = 0;

            // 1. Fluid pipe right-clicking empty creative tank places and auto-connects without opening GUI.
            player.getInventory().setItem(0, new ItemStack(pipeBlock.asItem()));
            var creativeEastHit = new net.minecraft.world.phys.BlockHitResult(
                    creativePos.getCenter(), Direction.EAST, creativePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeEastHit);
            var placedPipeState = level.getBlockState(creativePos.east());
            helper.assertTrue(
                    placedPipeState.is(pipeBlock)
                            && placedPipeState.getValue(
                                    gregtech.content.transport.pipe.fluid.FluidPipeBlock.propFor(Direction.WEST))
                            && !(player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu),
                    "Fluid pipe right-clicking empty creative tank must place and auto-connect without opening GUI");
            level.setBlockAndUpdate(creativePos.east(), Blocks.AIR.defaultBlockState());

            // 2. Empty bronze drum right-clicking locked creative tank places directly without filling or opening GUI.
            creativeTank.setLockedFluid(FluidAmount.of(Fluids.WATER, 1000));
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            var creativeUpHit = new net.minecraft.world.phys.BlockHitResult(
                    creativePos.getCenter(), Direction.UP, creativePos, false);
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.getBlockState(creativePos.above()).is(drumBlock)
                            && !(player.containerMenu instanceof gregtech.engine.inventory.menu.CreativeFluidTankMenu),
                    "Empty bronze drum right-clicking locked creative tank must place directly");
            level.setBlockAndUpdate(creativePos.above(), Blocks.AIR.defaultBlockState());

            // 3. Another creative tank (empty or pre-filled) places directly against a locked creative tank.
            player.getInventory().setItem(
                    0, gregtech.engine.fluid.CreativeFluidTankData.createStack(FluidAmount.of(Fluids.LAVA, 1000), lookup));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.getBlockState(creativePos.above()).is(creativeBlock)
                            && level.getBlockEntity(creativePos.above())
                                    instanceof gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity placedCreative
                            && placedCreative.lockedFluid().fluid() == Fluids.LAVA,
                    "Pre-filled creative tank right-clicking another creative tank must place directly");
            level.setBlockAndUpdate(creativePos.above(), Blocks.AIR.defaultBlockState());

            // 4. PortableFluidContainerItem (measuring pot) still fills from locked creative tank instead of placing.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().setItem(0, new ItemStack(measuringPot));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, creativeUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(creativePos.above())
                            && containedFluid(player.getMainHandItem()).fluid() == Fluids.WATER
                            && containedFluid(player.getMainHandItem()).amount() > 0,
                    "Measuring pot right-clicking locked creative tank must fill rather than place");

            // 5. Under default TANKS_REQUIRE_FLUID_TOOLS=true: empty bronze drum & empty creative tank place on drum;
            //    filled bronze drum & vanilla water bucket stay blocked from accidental placement/spilling.
            var drumUpHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(drumBlock),
                    "Empty bronze drum right-clicking ordinary drum must place directly with TANKS_REQUIRE_FLUID_TOOLS=true");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, new ItemStack(creativeBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(creativeBlock),
                    "Empty creative tank right-clicking ordinary drum must place directly with TANKS_REQUIRE_FLUID_TOOLS=true");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, containerWithFluid(new ItemStack(drumBlock.asItem()), Fluids.WATER, 1000));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(drumPos.above()) && drum.getFluidInTank(0).amount() == 2000,
                    "Filled bronze drum right-clicking ordinary drum with TANKS_REQUIRE_FLUID_TOOLS=true must not place");

            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.isEmptyBlock(drumPos.above())
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && drum.getFluidInTank(0).amount() == 2000,
                    "Vanilla water bucket must stay blocked without spilling when TANKS_REQUIRE_FLUID_TOOLS=true");

            // 6. Under TANKS_REQUIRE_FLUID_TOOLS=false: empty bronze drum still places on filled drum, while vanilla
            //    empty bucket still drains directly.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            player.getInventory().setItem(0, new ItemStack(drumBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    level.getBlockState(drumPos.above()).is(drumBlock) && drum.getFluidInTank(0).amount() == 2000,
                    "Empty bronze drum must still place directly on filled drum when TANKS_REQUIRE_FLUID_TOOLS=false");
            level.setBlockAndUpdate(drumPos.above(), Blocks.AIR.defaultBlockState());

            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumUpHit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && drum.getFluidInTank(0).amount() == 1000,
                    "Vanilla bucket must still drain drum directly when TANKS_REQUIRE_FLUID_TOOLS=false");
        } finally {
            player.closeContainer();
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }
}

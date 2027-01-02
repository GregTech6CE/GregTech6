package gregtech.gametest;

import static gregtech.gametest.FilterCoverTestSupport.INVERTED_KEY;
import static gregtech.gametest.FilterCoverTestSupport.countItemEntities;
import static gregtech.gametest.FilterCoverTestSupport.item;
import static gregtech.gametest.FilterCoverTestSupport.place;
import static gregtech.gametest.FilterCoverTestSupport.singleDrop;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Explosion, dynamite, machine overload, and batch-removal cover drop lifecycle regressions.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CoverExplosionLifecycleTests {

    private CoverExplosionLifecycleTests() {}

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void dynamiteBatchRemovalOfControlledShutteredFluidPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "pipe_tiny_steel", true);
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void dynamiteBatchRemovalOfControlledShutteredItemPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "item_pipe_medium_brass", true);
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void fillStyleBatchRemovalOfControlledShutteredPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "pipe_tiny_steel", false);
    }

    private static void runControlledShutteredPipeBatchRemoval(
            GameTestHelper helper, String pipePath, boolean dynamite) {
        var level = helper.getLevel();
        var pipePos = place(helper, 2, 2, pipePath);
        var redstonePos = pipePos.north();
        var pipeBe = level.getBlockEntity(pipePos);
        var controller = item("cover_controller");
        var shutter = item("shutter_cover");
        helper.assertTrue(
                pipeBe instanceof PanelCoverHost host
                        && host.attachCover(Direction.NORTH, new ItemStack(controller))
                        && host.attachCover(Direction.DOWN, new ItemStack(shutter))
                        && host.attachCover(Direction.EAST, new ItemStack(shutter)),
                pipePath + " should accept cover_controller and two shutter_covers");
        level.setBlockAndUpdate(redstonePos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(
                            !((PanelCoverHost) pipeBe).panels().shuttered(Direction.EAST),
                            pipePath + " east shutter should open under powered cover_controller");
                    var box = new AABB(pipePos).inflate(4.0D);
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

                    if (dynamite) {
                        gregtech.content.tool.DynamiteExplosion.detonate(level, pipePos.west(), 100f, 0);
                    } else {
                        level.setBlockAndUpdate(redstonePos, Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pipePos, Blocks.AIR.defaultBlockState());
                    }

                    helper.assertTrue(
                            level.getBlockState(pipePos).isAir(),
                            pipePath + " must stay air after batch removal, found " + level.getBlockState(pipePos));
                    helper.assertTrue(
                            level.getBlockState(redstonePos).isAir(),
                            "north redstone block must be air after batch removal");
                    int pipes = countItemEntities(level, box, item(pipePath));
                    int controllers = countItemEntities(level, box, controller);
                    int shutters = countItemEntities(level, box, shutter);
                    helper.assertTrue(
                            pipes == (dynamite ? 1 : 0) && controllers == 1 && shutters == 2,
                            pipePath
                                    + " batch removal drop mismatch: pipes="
                                    + pipes
                                    + ", controllers="
                                    + controllers
                                    + ", shutters="
                                    + shutters);
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void pressurizedBoilerBreakDestroysCoversWithHost(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var steamFluid = gregtech.content.registry.GTFluids.still("Steam");
        helper.assertTrue(
                steamFluid != null && gregtech.content.registry.GTFluids.isPresent(steamFluid),
                "Steam fluid must be registered");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);

            // 1. Single-block bronze boiler at barometer 5/31 (64,000 L steam): survival wrench break explodes host
            // and destroys attached covers with it (live-or-die-with-host parity rule).
            var boilerPos = place(helper, 2, 2, "steam_boiler_bronze");
            var boilerBe = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
            helper.assertTrue(
                    boilerBe != null
                            && boilerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                            && boilerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                    "steam_boiler_bronze should accept two shutter_covers");
            boilerBe.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
            helper.assertTrue(
                    boilerBe.barometerValue() > 4,
                    "steam_boiler_bronze should be pressurized above 4/31, got " + boilerBe.barometerValue());
            var box = new AABB(boilerPos).inflate(5.0D);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench.copy());
            survival.gameMode.destroyBlock(boilerPos);
            helper.assertTrue(
                    level.getBlockState(boilerPos).isAir(),
                    "pressurized steam_boiler_bronze must be destroyed on survival break");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 0
                            && countItemEntities(level, box, shutter) == 0
                            && survival.getInventory().countItem(item("steam_boiler_bronze")) == 0
                            && countItemEntities(level, box, item("steam_boiler_bronze")) == 0,
                    "pressurized steam_boiler_bronze self-explosion must destroy both host and covers");

            // 2. Large boiler controller (17201) pressurized above 4/31: survival break destroys covers with host.
            var largePos = helper.absolutePos(new BlockPos(2, 1, 2));
            var largeBlock = BuiltInRegistries.BLOCK.stream()
                    .filter(b -> b instanceof gregtech.content.block.machine.OriginalLargeBoilerControllerBlock lb
                            && lb.variant().originalId() == 17201)
                    .findFirst()
                    .orElseThrow();
            level.setBlockAndUpdate(largePos, largeBlock.defaultBlockState());
            var largeBe = (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity)
                    level.getBlockEntity(largePos);
            helper.assertTrue(
                    largeBe != null
                            && largeBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                            && largeBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                    "large boiler 17201 should accept two shutter_covers");
            var largeTag = NbtCompat.saveWithoutMetadata(largeBe, level.registryAccess());
            var steamTank = new gregtech.engine.fluid.FluidTankGT(largeBe.variant().steamCapacity());
            steamTank.setFluid(FluidAmount.of(steamFluid.get(), 1), largeBe.variant().steamCapacity() / 4);
            var steamNbt = new net.minecraft.nbt.CompoundTag();
            steamTank.writeToNBT(steamNbt, level.registryAccess());
            largeTag.put("gt.steam", steamNbt);
            NbtCompat.loadBlockEntity(largeBe, largeTag, level.registryAccess());
            helper.assertTrue(
                    largeBe.barometerValue() > 4,
                    "large boiler 17201 should be pressurized above 4/31, got " + largeBe.barometerValue());
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench.copy());
            survival.gameMode.destroyBlock(largePos);
            helper.assertTrue(
                    level.getBlockState(largePos).isAir(),
                    "pressurized large boiler 17201 must be destroyed on survival break");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 0
                            && countItemEntities(level, box, shutter) == 0
                            && survival.getInventory().countItem(largeBlock.asItem()) == 0
                            && countItemEntities(level, box, largeBlock.asItem()) == 0,
                    "pressurized large boiler self-explosion must destroy both host and covers");
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void externalExplosionAndOverloadFollowHostDropFateForCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var steamFluid = gregtech.content.registry.GTFluids.still("Steam");
        helper.assertTrue(
                steamFluid != null && gregtech.content.registry.GTFluids.isPresent(steamFluid),
                "Steam fluid must be registered");

        // 1. External explosion where host drops (GT dynamite on bronze mixer): covers drop alongside host.
        var mixerPos = place(helper, 2, 2, "mixer_bronze");
        var mixerBe = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        helper.assertTrue(
                mixerBe != null
                        && mixerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && mixerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                "mixer_bronze should accept two shutter_covers");
        var mixerBox = new AABB(mixerPos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, mixerBox).forEach(ItemEntity::discard);
        gregtech.content.tool.DynamiteExplosion.detonate(level, mixerPos.west(), 100f, 0);
        helper.assertTrue(
                level.getBlockState(mixerPos).isAir()
                        && countItemEntities(level, mixerBox, item("mixer_bronze")) == 1
                        && countItemEntities(level, mixerBox, shutter) == 2,
                "external explosion that drops host must also drop attached covers");
        level.getEntitiesOfClass(ItemEntity.class, mixerBox).forEach(ItemEntity::discard);

        // 2. External explosion where host does not drop (GT dynamite on pressurized bronze boiler): covers vanish.
        var boilerPos = place(helper, 2, 2, "steam_boiler_bronze");
        var boilerBe = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boilerBe != null
                        && boilerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && boilerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                "steam_boiler_bronze should accept two shutter_covers");
        boilerBe.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
        gregtech.content.tool.DynamiteExplosion.detonate(level, boilerPos.west(), 100f, 0);
        helper.assertTrue(
                level.getBlockState(boilerPos).isAir()
                        && countItemEntities(level, mixerBox, item("steam_boiler_bronze")) == 0
                        && countItemEntities(level, mixerBox, shutter) == 0,
                "external explosion that yields no host drop must also destroy attached covers");

        // 3. MachineOverload low-power self-destruction (no world explosion entity damage): covers still vanish
        // deterministically and strong-signal neighbor dust still de-powers.
        var overloadPos = place(helper, 1, 2, "mixer_bronze");
        var solidPos = overloadPos.east();
        var dustPos = overloadPos.east(2);
        level.setBlockAndUpdate(solidPos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(dustPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(dustPos, Blocks.REDSTONE_WIRE.defaultBlockState());
        var overloadBe = (BasicMachineBlockEntity) level.getBlockEntity(overloadPos);
        var detector = new ItemStack(item("activity_detector_running"));
        CoverStackData.putBoolean(detector, INVERTED_KEY, true);
        helper.assertTrue(
                overloadBe != null
                        && overloadBe.attachCover(Direction.EAST, detector)
                        && overloadBe.panels().configure(Direction.EAST, true, false)
                        && level.getBlockState(dustPos)
                                        .getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                                == 15,
                "overload fixture strong-signal cover should power dust across solid block");
        var overloadBox = new AABB(overloadPos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, overloadBox).forEach(ItemEntity::discard);
        gregtech.engine.energy.MachineOverload.explode(overloadBe, 0.5F);
        helper.assertTrue(
                level.getBlockState(overloadPos).isAir()
                        && level.getBlockState(dustPos)
                                        .getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                                == 0
                        && countItemEntities(level, overloadBox, item("mixer_bronze")) == 0
                        && countItemEntities(level, overloadBox, item("activity_detector_running")) == 0,
                "machine overload must destroy covers deterministically and de-power 2-block redstone dust");

        // 4. Vanilla level.explode (ExplosionInteraction.BLOCK): pressurized boiler yields no drop -> covers vanish.
        var vanillaBoilerPos = place(helper, 2, 2, "steam_boiler_bronze");
        var vanillaBoiler =
                (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(vanillaBoilerPos);
        helper.assertTrue(
                vanillaBoiler != null
                        && vanillaBoiler.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && vanillaBoiler.attachCover(Direction.EAST, new ItemStack(shutter)),
                "vanilla explosion boiler fixture should accept two shutter_covers");
        vanillaBoiler.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
        var vanillaBox = new AABB(vanillaBoilerPos).inflate(5.0D);
        level.getEntitiesOfClass(ItemEntity.class, vanillaBox).forEach(ItemEntity::discard);
        level.explode(
                null,
                vanillaBoilerPos.getX() + 0.5D,
                vanillaBoilerPos.getY() + 0.5D,
                vanillaBoilerPos.getZ() + 0.5D,
                4.0F,
                net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        helper.assertTrue(
                level.getBlockState(vanillaBoilerPos).isAir()
                        && countItemEntities(level, vanillaBox, item("steam_boiler_bronze")) == 0
                        && countItemEntities(level, vanillaBox, shutter) == 0,
                "vanilla explosion destroying pressurized boiler without host drop must also destroy covers");

        // 5. Same-tick non-explosion getDrops preview must never leak into a subsequent drop-less onBlockExploded.
        var previewPos = place(helper, 4, 2, "mixer_bronze");
        var previewBe = (BasicMachineBlockEntity) level.getBlockEntity(previewPos);
        helper.assertTrue(
                previewBe != null && previewBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "preview-before-explosion fixture should accept shutter_cover");
        var previewState = level.getBlockState(previewPos);
        var previewDrops = previewState.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(previewPos))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, previewBe));
        helper.assertTrue(!previewDrops.isEmpty(), "non-explosion preview should see host drop");
        var previewBox = new AABB(previewPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, previewBox).forEach(ItemEntity::discard);
        var dummyExplosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                previewPos.getX() + 0.5D,
                previewPos.getY() + 0.5D,
                previewPos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        previewState.onBlockExploded(level, previewPos, dummyExplosion);
        helper.assertTrue(
                level.getBlockState(previewPos).isAir() && countItemEntities(level, previewBox, shutter) == 0,
                "non-explosion getDrops preview must not cause covers to pop on a drop-less onBlockExploded");

        // 6. Interleaved getDrops on block B between block A's canDropFromExplosion/getDrops and onBlockExploded
        // must not overwrite block A's explosion drop tracking.
        var posA = place(helper, 1, 4, "mixer_bronze");
        var posB = place(helper, 4, 4, "mixer_bronze");
        var beA = (BasicMachineBlockEntity) level.getBlockEntity(posA);
        var beB = (BasicMachineBlockEntity) level.getBlockEntity(posB);
        helper.assertTrue(
                beA != null && beB != null && beA.attachCover(Direction.UP, new ItemStack(shutter)),
                "interleaved explosion fixture should accept shutter_cover");
        var stateA = level.getBlockState(posA);
        var stateB = level.getBlockState(posB);
        var expA = new net.minecraft.world.level.Explosion(
                level,
                null,
                posA.getX() + 0.5D,
                posA.getY() + 0.5D,
                posA.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        helper.assertTrue(stateA.canDropFromExplosion(level, posA, expA), "block A should allow explosion drops");
        var dropsA = stateA.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(posA))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, beA));
        helper.assertTrue(!dropsA.isEmpty(), "block A should produce explosion drop");
        // Interleave a non-explosion getDrops query on unrelated block B.
        stateB.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(posB))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, beB));
        var boxA = new AABB(posA).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, boxA).forEach(ItemEntity::discard);
        stateA.onBlockExploded(level, posA, expA);
        helper.assertTrue(
                level.getBlockState(posA).isAir() && countItemEntities(level, boxA, shutter) == 1,
                "interleaved getDrops on block B must not clobber block A's explosion cover drop");
        level.getEntitiesOfClass(ItemEntity.class, boxA).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void dynamiteOnLargeBoilerPreservesCalcificationEfficiency(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var largeBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.OriginalLargeBoilerControllerBlock lb
                        && lb.variant().originalId() == 17201)
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(pos, largeBlock.defaultBlockState());
        var boiler =
                (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(boiler != null, "large boiler 17201 missing");
        var cfg = new net.minecraft.nbt.CompoundTag();
        cfg.putInt("gt.efficiency", 8700);
        boiler.loadItemConfig(cfg);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                boiler.efficiency() == 8700 && boiler.attachCover(Direction.NORTH, new ItemStack(shutter)),
                "large boiler 17201 should hold efficiency 8700 and accept shutter_cover");
        var box = new AABB(pos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        gregtech.content.tool.DynamiteExplosion.detonate(level, pos.west(), 100f, 0);
        helper.assertTrue(level.getBlockState(pos).isAir(), "large boiler 17201 should be removed by dynamite");
        var droppedController = singleDrop(helper, pos, largeBlock.asItem(), "dynamite large boiler 17201");
        singleDrop(helper, pos, shutter, "dynamite large boiler 17201 cover");
        var data = gregtech.bridge.stack.BlockEntityData.read(droppedController);
        helper.assertTrue(
                data != null
                        && data.getInt("gt.efficiency") == 8700
                        && !data.contains("gt.heat")
                        && !data.contains("gt.steam")
                        && !data.contains("gt.water")
                        && !data.contains("gt_cover_" + Direction.NORTH.ordinal())
                        && !data.contains("gt.component_covers"),
                "dynamite large boiler drop must preserve gt.efficiency=8700 without runtime/cover tags: " + data);

        var placedPos = helper.absolutePos(new BlockPos(4, 1, 2));
        level.setBlockAndUpdate(placedPos, largeBlock.defaultBlockState());
        largeBlock.setPlacedBy(level, placedPos, level.getBlockState(placedPos), null, droppedController);
        var placedBoiler = (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity)
                level.getBlockEntity(placedPos);
        helper.assertTrue(
                placedBoiler != null && placedBoiler.efficiency() == 8700,
                "re-placed large boiler 17201 must restore efficiency 8700, got "
                        + (placedBoiler == null ? "null" : placedBoiler.efficiency()));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void extraGetDropsDuringExplosionDoesNotClobberCoverDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = level.getBlockEntity(pos);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                be instanceof PanelCoverHost host && host.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");

        var state = level.getBlockState(pos);
        var explosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var emitted = new ArrayList<ItemStack>();
        var box = new AABB(pos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        var emptyDropsProbe = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(pos))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be);
//? if >=1.21.1 {
        /*state.onExplosionHit(level, pos, explosion, (stack, dropPos) -> {
            emitted.add(stack);
            // Extra drops query returning empty during the same explosion must not overwrite the recorded true.
            gregtech.content.cover.CoverHostHooks.drops(state, emptyDropsProbe, List.of());
        });
*///?} else {
        if (state.canDropFromExplosion(level, pos, explosion)) {
            emitted.addAll(state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            Vec3.atCenterOf(pos))
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                    .withOptionalParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be)));
            // Extra drops query returning empty during the same explosion must not overwrite the recorded true.
            gregtech.content.cover.CoverHostHooks.drops(state, emptyDropsProbe, List.of());
        }
        state.onBlockExploded(level, pos, explosion);
//?}
        helper.assertTrue(
                level.getBlockState(pos).isAir()
                        && emitted.size() == 1
                        && countItemEntities(level, box, shutter) == 1,
                "extra getDrops during explosion must not clobber cover drop, emitted="
                        + emitted.size()
                        + ", shutters="
                        + countItemEntities(level, box, shutter));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 40)
    public static void extraCanDropFromExplosionDuringExplosionDoesNotClobberCoverDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");

        // 1. Same host + same Explosion repeated canDropFromExplosion inside drop callback must stay idempotent.
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = level.getBlockEntity(pos);
        helper.assertTrue(
                be instanceof PanelCoverHost host && host.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover on top");
        var state = level.getBlockState(pos);
        var explosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var box = new AABB(pos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
//? if >=1.21.1 {
        /*state.onExplosionHit(level, pos, explosion, (stack, dropPos) -> {
            Block.popResource(level, dropPos, stack);
            state.canDropFromExplosion(level, pos, explosion);
        });
*///?} else {
        if (state.canDropFromExplosion(level, pos, explosion)) {
            for (var drop : state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            Vec3.atCenterOf(pos))
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                    .withOptionalParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be))) {
                Block.popResource(level, pos, drop);
                state.canDropFromExplosion(level, pos, explosion);
            }
        }
        state.onBlockExploded(level, pos, explosion);
//?}
        helper.assertTrue(
                level.getBlockState(pos).isAir()
                        && countItemEntities(level, box, item("mixer_bronze")) == 1
                        && countItemEntities(level, box, shutter) == 1,
                "repeated canDropFromExplosion for same explosion must keep host and cover drop, hosts="
                        + countItemEntities(level, box, item("mixer_bronze"))
                        + ", shutters="
                        + countItemEntities(level, box, shutter));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        // 2. Different Explosion instances remain isolated: a prior recorded probe cannot make a later no-drop blast
        // leak covers.
        var posB = place(helper, 4, 2, "mixer_bronze");
        var beB = level.getBlockEntity(posB);
        helper.assertTrue(
                beB instanceof PanelCoverHost hostB && hostB.attachCover(Direction.UP, new ItemStack(shutter)),
                "second mixer_bronze should accept shutter_cover on top");
        var stateB = level.getBlockState(posB);
        var priorBlast = new net.minecraft.world.level.Explosion(
                level,
                null,
                posB.getX() + 0.5D,
                posB.getY() + 0.5D,
                posB.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var realBlast = new net.minecraft.world.level.Explosion(
                level,
                null,
                posB.getX() + 0.5D,
                posB.getY() + 0.5D,
                posB.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var boxB = new AABB(posB).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, boxB).forEach(ItemEntity::discard);
        stateB.canDropFromExplosion(level, posB, priorBlast);
        Block.getDrops(stateB, level, posB, beB);
        stateB.canDropFromExplosion(level, posB, realBlast);
        stateB.onBlockExploded(level, posB, realBlast);
        helper.assertTrue(
                level.getBlockState(posB).isAir() && countItemEntities(level, boxB, shutter) == 0,
                "different explosion instance must reset prior drop state rather than leak covers, shutters="
                        + countItemEntities(level, boxB, shutter));
        level.getEntitiesOfClass(ItemEntity.class, boxB).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_explosion_lifecycle", timeoutTicks = 60)
    public static void dynamiteOnCraftingTablesPreservesRecoveredFluids(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var shutter = item("shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            verifyDynamiteCraftingTableRefunds(helper, survival, "advanced_crafting_table", false, 2, shutter, lookup);
            verifyDynamiteCraftingTableRefunds(helper, survival, "charging_crafting_table", true, 5, shutter, lookup);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    private static void verifyDynamiteCraftingTableRefunds(
            GameTestHelper helper,
            net.minecraft.server.level.ServerPlayer survival,
            String path,
            boolean withWestShutter,
            int z,
            Item shutter,
            HolderLookup.Provider lookup) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, z));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, path + " entity missing");

        var saved = NbtCompat.saveWithoutMetadata(table, lookup);
        var refunds = new ListTag();
        refunds.add(NbtCompat.saveFluid(FluidAmount.of(Fluids.WATER, 360), lookup));
        saved.put("gt.crafting.refunds", refunds);
        NbtCompat.loadBlockEntityWithComponents(table, saved, lookup);
        // Also populate inventory and toggle a runtime mode to verify only gt.crafting.refunds survives on the item.
        table.items().setStackInSlot(35, new ItemStack(Items.COBBLESTONE, 3));
        table.toggleMode(true, false);
        if (withWestShutter) {
            helper.assertTrue(
                    table.attachCover(Direction.WEST, new ItemStack(shutter)),
                    path + " should accept west shutter_cover");
        }

        var loadedTag = NbtCompat.saveWithoutMetadata(table, lookup);
        helper.assertTrue(
                readRefundWaterAmount(loadedTag, lookup) == 360L,
                path + " fixture failed to load 360 mB refund water: " + loadedTag);

        var box = new AABB(pos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        gregtech.content.tool.DynamiteExplosion.detonate(level, pos.east(), 100f, 0);
        helper.assertTrue(level.getBlockState(pos).isAir(), path + " should be removed by dynamite");

        var droppedTable = singleDrop(helper, pos, block.asItem(), "dynamite " + path);
        int droppedCovers = countItemEntities(level, box, shutter);
        helper.assertTrue(
                droppedCovers == (withWestShutter ? 1 : 0),
                path + " expected " + (withWestShutter ? 1 : 0) + " dropped shutter, got " + droppedCovers);
        var dropData = BlockEntityData.read(droppedTable);
        helper.assertTrue(
                dropData != null
                        && readRefundWaterAmount(dropData, lookup) == 360L
                        && !dropData.contains("Inventory")
                        && !dropData.contains("Modes")
                        && !dropData.contains("gt_cover_" + Direction.WEST.ordinal())
                        && !dropData.contains("gt.component_covers")
                        && !dropData.contains("gt.cover.stopped"),
                path + " dynamite drop must keep only gt.crafting.refunds=360mB water: " + dropData);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        // Place the dropped stack back with a survival player and verify refunds restore cleanly.
        var placedPos = helper.absolutePos(new BlockPos(5, 2, z));
        var floorPos = placedPos.below();
        level.setBlockAndUpdate(floorPos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(placedPos, Blocks.AIR.defaultBlockState());
        var stackToPlace = droppedTable.copy();
        survival.setPos(placedPos.getX() + 0.5D, placedPos.getY() + 1.0D, placedPos.getZ() + 2.0D);
        survival.setItemInHand(InteractionHand.MAIN_HAND, stackToPlace);
        var hit = new BlockHitResult(Vec3.atCenterOf(floorPos).add(0, 0.5D, 0), Direction.UP, floorPos, false);
        var result = survival.gameMode.useItemOn(survival, level, stackToPlace, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(
                result.consumesAction() && level.getBlockState(placedPos).is(block),
                path + " dropped stack should place back cleanly, result=" + result);
        var replaced = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(placedPos);
        helper.assertTrue(replaced != null, path + " replaced entity missing");
        var replacedTag = NbtCompat.saveWithoutMetadata(replaced, lookup);
        helper.assertTrue(
                readRefundWaterAmount(replacedTag, lookup) == 360L
                        && (replaced.modes() & 1) == 0
                        && replaced.items().getStackInSlot(35).isEmpty()
                        && !replaced.hasAttachedCovers(),
                path + " replaced table must restore 360 mB refund without inventory/modes/covers: " + replacedTag);
        level.removeBlock(placedPos, false);
        level.removeBlock(floorPos, false);
    }

    private static long readRefundWaterAmount(CompoundTag tag, HolderLookup.Provider lookup) {
        long total = 0L;
        for (var entry : tag.getList("gt.crafting.refunds", 10)) {
            if (!(entry instanceof CompoundTag compound)) continue;
            var fluid = NbtCompat.readFluid(compound, lookup);
            if (fluid != null && fluid.fluid() == Fluids.WATER) total += fluid.amount();
        }
        return total;
    }

    @GameTest(template = "test_empty", batch = "cover_crucible_explosion", timeoutTicks = 60)
    public static void explodingLargeCrucibleDestroysAttachedCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(3, 2, 3));
        var controller = gregtech.content.registry.GTMultiblocks.findPart(17302).get();
        var wall = gregtech.content.multiblock.LargeMachineParts.block(18002).defaultBlockState();
        level.setBlockAndUpdate(origin, controller.defaultBlockState());
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = 0; y <= 2; y++) {
                    if (x != 0 || z != 0) level.setBlockAndUpdate(origin.offset(x, y, z), wall);
                }
            }
        }
        var crucible = (gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity)
                level.getBlockEntity(origin);
        var shutter = item("shutter_cover");
        helper.assertTrue(crucible != null, "large crucible controller entity missing");
        var box = new AABB(origin).inflate(6.0D);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        crucible.isStructureOk(), "large crucible fixture should form before explosive test"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            crucible.attachCover(Direction.DOWN, new ItemStack(shutter)),
                            "formed large crucible controller should accept shutter_cover on bottom face");
                    long heatPerK = gregtech.engine.machine.crucible.ThermalStep.requiredEnergy(
                            crucible.spec().smeltingThermalMassKg());
                    crucible.insertHeat((1450 - crucible.getTemperature()) * heatPerK, false);
                    var items = BlockCapabilities.itemHandler(level, origin, Direction.UP);
                    helper.assertTrue(
                            items != null && items.insertItem(0, new ItemStack(Items.GUNPOWDER), false).isEmpty(),
                            "formed large crucible should accept gunpowder");
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getBlockState(origin).isAir(),
                        "heated large crucible with gunpowder should self-explode"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            countItemEntities(level, box, shutter) == 0,
                            "exploding large crucible must destroy attached cover with host, got "
                                    + countItemEntities(level, box, shutter));
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }
}

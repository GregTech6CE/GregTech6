package gregtech.gametest;

import static gregtech.gametest.FilterCoverTestSupport.INVERTED_KEY;
import static gregtech.gametest.FilterCoverTestSupport.LOGISTICS_VALUE_KEY;
import static gregtech.gametest.FilterCoverTestSupport.countItemEntities;
import static gregtech.gametest.FilterCoverTestSupport.coverKey;
import static gregtech.gametest.FilterCoverTestSupport.inverted;
import static gregtech.gametest.FilterCoverTestSupport.isFluid;
import static gregtech.gametest.FilterCoverTestSupport.item;
import static gregtech.gametest.FilterCoverTestSupport.place;
import static gregtech.gametest.FilterCoverTestSupport.sameItem;
import static gregtech.gametest.FilterCoverTestSupport.singleDrop;
import static gregtech.gametest.FilterCoverTestSupport.storedFluid;
import static gregtech.gametest.FilterCoverTestSupport.storedItem;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.registry.GTTanks;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
 * Cover drop, host shell placement-policy, removal, harvest, and control-release lifecycle regressions.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CoverDropLifecycleTests {

    private CoverDropLifecycleTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void machineShellDataFollowsThePlacementPolicy(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        for (var path : List.of(
                "advanced_crafting_table", "dust_funnel", "anvil_bronze", "filter_items_fluids",
                "mixer_bronze", "bathing_pot_wood", "hopper_bronze", "zpm_discharger_advanced",
                "drum_steel", "logistics_tank", "small_stainless_steel_tank_main_valve")) {
            var pos = place(helper, 2, 2, path);
            var owner = level.getBlockEntity(pos);
            var state = level.getBlockState(pos);
            helper.assertTrue(owner != null, "missing entity for " + path);
            var expected = new CompoundTag();
            switch (path) {
                case "dust_funnel" -> expected.putInt("gt.mode", 3);
                case "anvil_bronze" -> expected.putLong("gt.durability", 128);
                case "filter_items_fluids" -> {
                    expected.putBoolean("gt.blacklist", true);
                    expected.put("gt.filter_templates", new ListTag());
                }
            }
            if (!expected.isEmpty()) {
                var saved = NbtCompat.saveWithoutMetadata(owner, lookup);
                saved.merge(expected);
                NbtCompat.loadBlockEntityWithComponents(owner, saved, lookup);
            }
            if (owner instanceof gregtech.content.blockentity.energy.ZpmDischargerBlockEntity zpm) {
                zpm.inventory().insertItem(0, gregtech.content.energy.ZpmEnergy.charged(), false);
                expected.put("gt.zpm.inventory", NbtCompat.saveWithoutMetadata(owner, lookup).getCompound("gt.zpm.inventory"));
            }
            if (owner instanceof gregtech.content.blockentity.machine.TankBlockEntity tank) {
                helper.assertTrue(tank.fill(FluidAmount.of(Fluids.WATER, 360), GTFluidHandler.FluidAction.EXECUTE) == 360,
                        "could not fill " + path);
                expected.put("gt.tank", NbtCompat.saveWithoutMetadata(owner, lookup).getCompound("gt.tank"));
            }
            var drops = Block.getDrops(state, level, pos, owner);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(state.getBlock().asItem()), "missing shell for " + path);
            var stack = drops.get(0);
            var kept = BlockEntityData.readOrEmpty(stack);
            kept.remove("id");
            helper.assertTrue(kept.equals(expected) && BlockEntityData.has(stack) != expected.isEmpty(),
                    path + " retained incorrect machine data " + kept + ", expected " + expected);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void brokenHostsDropDetachedCovers(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var iron = new ItemStack(Items.IRON_INGOT);

        var machinePos = place(helper, 1, 2, "mixer_bronze");
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(machinePos);
        helper.assertTrue(
                machine != null && machine.attachCover(Direction.UP, new ItemStack(item("item_filter"))),
                "the machine filter cover did not attach");
        helper.assertFalse(ComponentCoverFallback.uses(machine), "the native machine also ran fallback cover storage");
        var saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        helper.assertTrue(
                saved.contains(coverKey(Direction.UP)) && !saved.contains("gt.component_covers"),
                "native and fallback storage must not both save a machine cover");
        var packet = machine.getUpdatePacket();
        var tracked = packet == null ? null : packet.getTag();
        helper.assertTrue(
                tracked != null && tracked.contains(coverKey(Direction.UP))
                        && !tracked.contains("gt.inventory") && !tracked.contains("gt.energy"),
                "tracking must send the native cover without the machine inventory or power");
        helper.assertTrue(
                CoverUtilityBehaviors.setItemFilter(machine.getCover(Direction.UP), iron, lookup),
                "the machine filter cover did not store its filter");
        CoverStackData.putBoolean(machine.getCover(Direction.UP), INVERTED_KEY, true);
        var machineCover = machine.getCover(Direction.UP).copy();
        helper.getLevel().destroyBlock(machinePos, true);
        var machineDrop = singleDrop(helper, machinePos, item("item_filter"), "the broken machine");
        helper.assertTrue(
                sameItem(machineDrop, CoverStackData.detached(machineCover)),
                "the broken machine dropped " + machineDrop + " instead of " + CoverStackData.detached(machineCover));
        helper.assertTrue(
                storedItem(machineDrop, lookup).is(Items.IRON_INGOT),
                "the broken machine lost the item filter on its dropped cover");
        helper.assertTrue(inverted(machineDrop), "the broken machine lost the blacklist flag on its item filter");

        // Reattaching a crowbar-removed/broken blacklisted filter cover preserves blacklist; non-filter covers strip it.
        var freshMachinePos = place(helper, 2, 2, "mixer_bronze");
        var freshMachine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(freshMachinePos);
        helper.assertTrue(
                freshMachine != null && freshMachine.attachCover(Direction.UP, machineDrop),
                "the removed blacklisted filter cover did not reattach");
        helper.assertTrue(
                inverted(freshMachine.getCover(Direction.UP))
                        && !freshMachine.coverFilterPermits(Direction.UP, iron),
                "reattaching a blacklisted filter cover lost its blacklist behavior");
        var crowbarRemoved = freshMachine.removeCover(Direction.UP);
        helper.assertTrue(
                inverted(crowbarRemoved) && storedItem(crowbarRemoved, lookup).is(Items.IRON_INGOT),
                "crowbar removal lost the blacklist flag or item template");

        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertFalse(
                inverted(CoverStackData.detached(shutter)),
                "detached non-filter cover unexpectedly kept gt.cover.inverted");

        var pipePos = place(helper, 3, 2, "pipe_large_steel");
        var pipe = (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(pipePos);
        helper.assertTrue(
                pipe != null && pipe.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))),
                "the pipe fluid filter cover did not attach");
        helper.assertTrue(
                CoverUtilityBehaviors.setFluidFilter(
                        pipe.getCover(Direction.UP), FluidAmount.of(Fluids.LAVA, 1000), lookup),
                "the pipe fluid filter cover did not store its sample");
        CoverStackData.putBoolean(pipe.getCover(Direction.UP), INVERTED_KEY, true);
        var pipeCover = pipe.getCover(Direction.UP).copy();
        helper.getLevel().destroyBlock(pipePos, true);
        var pipeDrop = singleDrop(helper, pipePos, item("fluid_filter"), "the broken fluid pipe");
        helper.assertTrue(
                sameItem(pipeDrop, CoverStackData.detached(pipeCover)),
                "the broken fluid pipe dropped " + pipeDrop + " instead of " + CoverStackData.detached(pipeCover));
        helper.assertTrue(
                isFluid(storedFluid(pipeDrop, lookup), Fluids.LAVA),
                "the broken fluid pipe lost the fluid sample on its dropped cover");
        helper.assertTrue(inverted(pipeDrop), "the broken fluid pipe lost the blacklist flag on its fluid filter");

        var wirePos = place(helper, 5, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) helper.getLevel().getBlockEntity(wirePos);
        helper.assertTrue(
                wire != null
                        && wire.logisticsCovers()
                                .attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_item"))),
                "the filtered item bus did not attach");
        helper.assertTrue(
                LogisticsCoverInteraction.setItemFilter(
                        wire.logisticsCovers(), Direction.UP, iron),
                "the filtered item bus did not store its filter");
        CoverStackData.putInt(wire.logisticsCovers().get(Direction.UP), LOGISTICS_VALUE_KEY, 7);
        var busCover = wire.logisticsCovers().get(Direction.UP).copy();
        helper.getLevel().destroyBlock(wirePos, true);
        var busDrop = singleDrop(
                helper, wirePos, item("filtered_logistics_import_bus_item"), "the broken logistics wire");
        helper.assertTrue(
                sameItem(busDrop, CoverStackData.detached(busCover)),
                "the broken logistics wire dropped " + busDrop + " instead of " + CoverStackData.detached(busCover));
        helper.assertTrue(
                storedItem(busDrop, lookup).is(Items.IRON_INGOT),
                "the broken logistics wire lost the item filter on its dropped bus");
        helper.assertFalse(
                StackData.readOrEmpty(busDrop).contains(LOGISTICS_VALUE_KEY),
                "the broken logistics wire kept the routing priority on its dropped bus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void coverHostsBindDropAndRemovalLifecycle(GameTestHelper helper) {
        var missing = new ArrayList<String>();
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!"gt6ce".equals(id.getNamespace())
                    || !(block instanceof gregtech.content.cover.CoverHostBlock)) continue;
            try {
                var onDestroyed = block.getClass()
                        .getMethod(
                                "onDestroyedByPlayer",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                Player.class,
                                boolean.class,
                                net.minecraft.world.level.material.FluidState.class);
                var canDropExplosion = block.getClass()
                        .getMethod(
                                "canDropFromExplosion",
                                BlockState.class,
                                net.minecraft.world.level.BlockGetter.class,
                                BlockPos.class,
                                net.minecraft.world.level.Explosion.class);
                var onExploded = block.getClass()
                        .getMethod(
                                "onBlockExploded",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                net.minecraft.world.level.Explosion.class);
                var onRemove = block.getClass()
                        .getMethod(
                                "onRemove",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                BlockState.class,
                                boolean.class);
                var playerDestroy = block.getClass()
                        .getMethod(
                                "playerDestroy",
                                net.minecraft.world.level.Level.class,
                                Player.class,
                                BlockPos.class,
                                BlockState.class,
                                BlockEntity.class,
                                ItemStack.class);
                var getDrops = block.getClass()
                        .getMethod(
                                "getDrops",
                                BlockState.class,
                                net.minecraft.world.level.storage.loot.LootParams.Builder.class);
                if (!gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(onDestroyed.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                canDropExplosion.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                onExploded.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(onRemove.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                playerDestroy.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                getDrops.getDeclaringClass())) {
                    missing.add(id.toString());
                }
            } catch (NoSuchMethodException e) {
                missing.add(id + ":" + e.getMessage());
            }
        }
        helper.assertTrue(
                missing.isEmpty(),
                "CoverHostBlock implementations missing native drop/removal hooks: " + missing);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 100)
    public static void coverRemovalAndDropLifecycleWithoutMixins(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");

        // 1. Same-block state change (rotation) must not detach covers or spawn drops.
        var rotatePos = place(helper, 1, 1, "mixer_bronze");
        var rotateBe = (BasicMachineBlockEntity) level.getBlockEntity(rotatePos);
        helper.assertTrue(
                rotateBe != null && rotateBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");
        var rotateState = level.getBlockState(rotatePos);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(rotatePos).inflate(1.5D)).forEach(ItemEntity::discard);
        level.setBlockAndUpdate(
                rotatePos, rotateState.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        helper.assertTrue(
                level.getBlockEntity(rotatePos) instanceof PanelCoverHost stillHost
                        && stillHost.getCover(Direction.UP).is(shutter),
                "same-block state update must keep attached cover");
        helper.assertTrue(
                level.getEntitiesOfClass(ItemEntity.class, new AABB(rotatePos).inflate(1.5D)).stream()
                        .noneMatch(e -> e.getItem().is(shutter)),
                "same-block state update must not drop attached cover");

        // 2. Non-player block replacement drops attached cover and clears fallback tracking.
        var boilerPos = place(helper, 1, 3, "steam_boiler_bronze");
        var boilerBe = level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boilerBe instanceof PanelCoverHost boilerHost
                        && boilerHost.attachCover(Direction.NORTH, new ItemStack(shutter)),
                "steam_boiler_bronze should accept shutter_cover");
        helper.assertTrue(
                ComponentCoverFallback.active().contains(boilerBe),
                "covered steam_boiler_bronze should be tracked by ComponentCoverFallback");
        level.setBlockAndUpdate(boilerPos, Blocks.AIR.defaultBlockState());
        singleDrop(helper, boilerPos, shutter, "non-player replacement of steam_boiler_bronze");
        helper.assertFalse(
                ComponentCoverFallback.active().contains(boilerBe),
                "non-player replacement must clear ComponentCoverFallback tracking");
        level.getEntitiesOfClass(ItemEntity.class, new AABB(boilerPos).inflate(2.0D)).forEach(ItemEntity::discard);

        // 3. Survival bare-hand break (cannot harvest tool-required host) still drops detached cover to world.
        var wrongToolPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var wrongToolBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.BookShelfBlock shelf
                        && !shelf.variant().metal()
                        && b.defaultBlockState().requiresCorrectToolForDrops())
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(wrongToolPos, wrongToolBlock.defaultBlockState());
        var wrongToolBe = level.getBlockEntity(wrongToolPos);
        helper.assertTrue(
                wrongToolBe instanceof PanelCoverHost wrongToolHost
                        && wrongToolHost.attachCover(Direction.UP, new ItemStack(shutter)),
                "BookShelfBlock for wrong-tool break should accept shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            survival.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertFalse(
                    level.getBlockState(wrongToolPos).canHarvestBlock(level, wrongToolPos, survival),
                    "bare hand must not harvest axe-only BookShelfBlock");
            helper.assertTrue(survival.gameMode.destroyBlock(wrongToolPos), "bare-hand break should remove block");
            singleDrop(helper, wrongToolPos, shutter, "wrong-tool survival break");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(wrongToolPos).inflate(2.0D)).stream()
                            .noneMatch(e -> e.getItem().is(wrongToolBlock.asItem())),
                    "wrong-tool survival break must not drop BookShelfBlock");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(wrongToolPos).inflate(2.0D))
                    .forEach(ItemEntity::discard);

            // 4. Portable tank with fluid + cover: survival wrench break preserves fluid and strips cover NBT.
            var filledTankPos = place(helper, 3, 3, "drum_bronze");
            var filledTank =
                    (gregtech.content.blockentity.machine.TankBlockEntity) level.getBlockEntity(filledTankPos);
            helper.assertTrue(
                    filledTank != null
                            && filledTank.fill(FluidAmount.of(Fluids.WATER, 2000), FluidAction.EXECUTE) == 2000
                            && filledTank.attachCover(Direction.UP, new ItemStack(shutter)),
                    "filled drum_bronze should accept water and shutter_cover");
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            helper.assertTrue(survival.gameMode.destroyBlock(filledTankPos), "wrench break should remove drum_bronze");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 1,
                    "wrench break should auto-collect detached shutter_cover from drum_bronze");
            ItemStack collectedDrum = ItemStack.EMPTY;
            for (int i = 0; i < survival.getInventory().getContainerSize(); i++) {
                var stack = survival.getInventory().getItem(i);
                if (stack.is(item("drum_bronze"))) collectedDrum = stack;
            }
            helper.assertTrue(!collectedDrum.isEmpty(), "wrench break should collect drum_bronze");
            var drumData = gregtech.bridge.stack.BlockEntityData.read(collectedDrum);
            helper.assertTrue(drumData != null && drumData.contains("gt.tank"), "drum_bronze drop must keep fluid NBT");
            helper.assertFalse(
                    drumData.contains("gt_cover_" + Direction.UP.ordinal())
                            || drumData.contains("gt.battery_cover_0")
                            || drumData.contains("gt.logistics.cover.0")
                            || drumData.contains("gt.component_covers")
                            || drumData.contains("gt.cover.stopped"),
                    "drum_bronze drop must strip cover NBT keys: " + drumData);
            var syntheticDrop = new ItemStack(item("drum_bronze"));
            var expectedTag = drumData.copy();
            expectedTag.putString("addon:setting", "keep");
            var syntheticTag = expectedTag.copy();
            syntheticTag.putString("gt_cover_0", "x");
            syntheticTag.putString("gt.component_covers", "x");
            syntheticTag.putBoolean("gt.cover.stopped", true);
            syntheticTag.putString("gt.battery_cover_0", "x");
            syntheticTag.putString("gt.logistics.cover.0", "x");
            gregtech.bridge.stack.BlockEntityData.write(syntheticDrop, syntheticTag);
            gregtech.content.cover.CoverDrops.capture(
                    GTTanks.DRUM_BRONZE.get().defaultBlockState(), level, filledTank, List.of(syntheticDrop));
            var cleanedTag = gregtech.bridge.stack.BlockEntityData.read(syntheticDrop);
            helper.assertTrue(
                    expectedTag.equals(cleanedTag),
                    "CoverDrops.capture must strip only cover keys: " + cleanedTag);

            // 5. Laser converters produce a clean shell even when covered.
            var laserPos = helper.absolutePos(new BlockPos(5, 1, 1));
            var laserBlock = BuiltInRegistries.BLOCK.stream()
                    .filter(b -> b instanceof gregtech.content.block.energy.LaserConverterBlock)
                    .findFirst()
                    .orElseThrow();
            level.setBlockAndUpdate(laserPos, laserBlock.defaultBlockState());
            var laserBe = level.getBlockEntity(laserPos);
            helper.assertTrue(
                    laserBe instanceof PanelCoverHost laserHost
                            && laserHost.attachCover(Direction.UP, new ItemStack(shutter)),
                    "LaserConverterBlock should accept shutter_cover");
            var laserDrops = Block.getDrops(
                    level.getBlockState(laserPos), level, laserPos, laserBe, survival, wrench);
            helper.assertTrue(
                    laserDrops.size() == 1 && !gregtech.bridge.stack.BlockEntityData.has(laserDrops.get(0)),
                    "Laser converter must not write runtime data to its shell");
            level.setBlockAndUpdate(laserPos, Blocks.AIR.defaultBlockState());
            level.getEntitiesOfClass(ItemEntity.class, new AABB(laserPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 6. FreshCFoamBlock hardening drops attached cover cleanly.
            var foamPos = place(helper, 5, 3, "cfoam_fresh");
            var foamBe = (gregtech.content.blockentity.CFoamBlockEntity) level.getBlockEntity(foamPos);
            helper.assertTrue(
                    foamBe != null && foamBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "cfoam_fresh should accept shutter_cover");
            helper.assertTrue(foamBe.dry(), "cfoam_fresh should harden to cfoam");
            singleDrop(helper, foamPos, shutter, "hardening cfoam_fresh");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(foamPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 7. Orphan onDestroyedByPlayer(willHarvest=true) without playerDestroy flushes on tick post.
            var orphanPos = place(helper, 1, 5, "mixer_bronze");
            var orphanBe = (BasicMachineBlockEntity) level.getBlockEntity(orphanPos);
            helper.assertTrue(
                    orphanBe != null && orphanBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "orphan mixer_bronze should accept shutter_cover");
            var orphanState = level.getBlockState(orphanPos);
            helper.assertTrue(
                    orphanState.onDestroyedByPlayer(
                            level, orphanPos, survival, true, level.getFluidState(orphanPos)),
                    "direct onDestroyedByPlayer should remove block");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(orphanPos).inflate(2.0D)).isEmpty(),
                    "detached cover should be staged until playerDestroy or tick flush");
            gregtech.content.cover.ComponentCoverFallbackEvents.onLevelTickPost(level);
            singleDrop(helper, orphanPos, shutter, "stale harvest safety flush");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(orphanPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 8. Creative player break drops attached cover to world.
            var creativePos = place(helper, 3, 5, "mixer_bronze");
            var creativeBe = (BasicMachineBlockEntity) level.getBlockEntity(creativePos);
            helper.assertTrue(
                    creativeBe != null && creativeBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "creative mixer_bronze should accept shutter_cover");
            var creative = ToolParityRegressionTests.survivalPlayer(helper);
            try {
                creative.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                helper.assertTrue(creative.gameMode.destroyBlock(creativePos), "creative break should remove block");
                singleDrop(helper, creativePos, shutter, "creative break of mixer_bronze");
                level.getEntitiesOfClass(ItemEntity.class, new AABB(creativePos).inflate(2.0D))
                        .forEach(ItemEntity::discard);
            } finally {
                creative.discard();
            }

            // 9. Chunk unload (setRemoved) clears tracking without dropping covers; NBT retains cover.
            var unloadPos = place(helper, 5, 5, "steam_boiler_bronze");
            var unloadBe =
                    (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(unloadPos);
            helper.assertTrue(
                    unloadBe != null && unloadBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "unload steam_boiler_bronze should accept shutter_cover");
            helper.assertTrue(
                    ComponentCoverFallback.active().contains(unloadBe),
                    "covered steam_boiler_bronze should be tracked before unload");
            var savedBeforeUnload = NbtCompat.saveWithoutMetadata(unloadBe, level.registryAccess());
            level.getEntitiesOfClass(ItemEntity.class, new AABB(unloadPos).inflate(2.0D))
                    .forEach(ItemEntity::discard);
            unloadBe.setRemoved();
            helper.assertFalse(
                    ComponentCoverFallback.active().contains(unloadBe),
                    "setRemoved must stop tracking without dropping covers");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(unloadPos).inflate(2.0D)).stream()
                            .noneMatch(e -> e.getItem().is(shutter)),
                    "setRemoved must not drop covers");
            var reloadedBoiler = gregtech.content.multiblock.MachineDefinition.finish(
                    new gregtech.content.blockentity.machine.BoilerTankBlockEntity(
                            unloadPos, level.getBlockState(unloadPos)));
            NbtCompat.loadBlockEntity(reloadedBoiler, savedBeforeUnload, level.registryAccess());
            helper.assertTrue(
                    reloadedBoiler.getCover(Direction.UP).is(shutter),
                    "cover NBT must survive chunk unload/reload");

            // 10. EnchantmentHarvestMixin smelts player-mined oak logs, while never smelting detached covers.
            var fireTool = GTToolHelper.displayTool(GTToolType.WRENCH);
            gregtech.bridge.stack.EnchantmentCompat.upgradeAll(
                    fireTool,
                    java.util.Map.of(ResourceLocation.parse("minecraft:fire_aspect"), 3),
                    level.registryAccess());
            var logPos = helper.absolutePos(new BlockPos(2, 1, 5));
            level.setBlockAndUpdate(logPos, Blocks.OAK_LOG.defaultBlockState());
            var smeltedLog = Block.getDrops(
                    level.getBlockState(logPos), level, logPos, null, survival, fireTool);
            helper.assertTrue(
                    smeltedLog.size() == 1 && smeltedLog.get(0).is(Items.CHARCOAL),
                    "EnchantmentHarvestMixin must still smelt oak logs with Fire Aspect III: " + smeltedLog);

            var smeltPos = place(helper, 4, 5, "mixer_bronze");
            var smeltBe = (BasicMachineBlockEntity) level.getBlockEntity(smeltPos);
            helper.assertTrue(smeltBe != null, "smelt fixture mixer_bronze missing");
            gregtech.content.cover.CoverDrops.beginPlayerHarvest(survival, smeltBe);
            gregtech.content.cover.CoverDrops.dropCover(smeltBe, new ItemStack(Items.OAK_LOG));
            gregtech.content.cover.CoverDrops.enterPlayerDestroy(level, smeltPos, smeltBe, survival);
            var endToEndDrops = Block.getDrops(
                    level.getBlockState(smeltPos), level, smeltPos, smeltBe, survival, fireTool);
            helper.assertTrue(
                    endToEndDrops.size() == 2
                            && endToEndDrops.get(0).is(item("mixer_bronze"))
                            && endToEndDrops.get(1).is(Items.OAK_LOG),
                    "end-to-end Block.getDrops with Fire Aspect III must not smelt detached cover: " + endToEndDrops);

            gregtech.content.cover.CoverDrops.beginPlayerHarvest(survival, smeltBe);
            gregtech.content.cover.CoverDrops.dropCover(smeltBe, new ItemStack(Items.OAK_LOG));
            gregtech.content.cover.CoverDrops.enterPlayerDestroy(level, smeltPos, smeltBe, survival);
            var combined = gregtech.content.cover.CoverDrops.appendHarvestDrops(
                    level, smeltPos, smeltBe, survival, List.of(new ItemStack(Items.OAK_LOG)));
            var afterSmelt = gregtech.content.tool.EnchantmentHarvest.smelt(level, fireTool, combined);
            helper.assertTrue(
                    afterSmelt.size() == 2
                            && afterSmelt.get(0).is(Items.CHARCOAL)
                            && afterSmelt.get(1).is(Items.OAK_LOG),
                    "Fire Aspect III must smelt base drop but leave appended detached cover untouched: " + afterSmelt);

            // 11. Replacing a covered fluid pipe next to another fluid pipe must not trigger mid-onRemove neighbor crash.
            var adjPipeA = place(helper, 2, 3, "pipe_large_steel");
            var adjPipeB = place(helper, 3, 3, "pipe_large_steel");
            var pipeABe = (FluidPipeBlockEntity) level.getBlockEntity(adjPipeA);
            helper.assertTrue(
                    pipeABe != null && pipeABe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "adjacent pipe_large_steel should accept shutter_cover");
            level.setBlockAndUpdate(adjPipeA, Blocks.AIR.defaultBlockState());
            singleDrop(helper, adjPipeA, shutter, "replacing covered fluid pipe next to neighbor pipe");
            helper.assertTrue(
                    level.getBlockEntity(adjPipeB) instanceof FluidPipeBlockEntity,
                    "neighbor fluid pipe should remain intact");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(adjPipeA).inflate(2.0D)).forEach(ItemEntity::discard);

            // 12. Breaking a BasicMachineBlockEntity with a strong-signal cover notifies 2-block-away redstone dust.
            var strongPos = place(helper, 1, 2, "mixer_bronze");
            var solidPos = strongPos.east();
            var dustPos = strongPos.east(2);
            level.setBlockAndUpdate(solidPos, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(dustPos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(dustPos, Blocks.REDSTONE_WIRE.defaultBlockState());
            var strongBe = (BasicMachineBlockEntity) level.getBlockEntity(strongPos);
            var detector = new ItemStack(item("activity_detector_running"));
            CoverStackData.putBoolean(detector, INVERTED_KEY, true);
            helper.assertTrue(
                    strongBe != null
                            && strongBe.attachCover(Direction.EAST, detector)
                            && strongBe.panels().configure(Direction.EAST, true, false)
                            && strongBe.getStrongRedstoneSignal(Direction.EAST) == 15,
                    "strong inverted activity_detector_running should emit 15 on EAST");
            helper.assertTrue(
                    level.getBlockState(dustPos).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                            == 15,
                    "solid neighbor should conduct strong cover signal to redstone dust");
            level.setBlockAndUpdate(strongPos, Blocks.AIR.defaultBlockState());
            helper.assertTrue(
                    level.getBlockState(dustPos).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER) == 0,
                    "removing strong-signal covered host must de-power redstone dust across solid neighbor");
            singleDrop(helper, strongPos, item("activity_detector_running"), "strong-signal mixer_bronze removal");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(strongPos).inflate(2.0D)).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void automatedBottleCrateStacksWithManualBottleCrate(GameTestHelper helper) {
        var level = helper.getLevel();
        var manualPos = place(helper, 1, 1, "bottle_crate");
        var autoPos = place(helper, 5, 5, "bottle_crate");
        var manualCrate =
                (gregtech.content.blockentity.inventory.BottleCrateBlockEntity) level.getBlockEntity(manualPos);
        var autoCrate = (gregtech.content.blockentity.inventory.BottleCrateBlockEntity) level.getBlockEntity(autoPos);
        helper.assertTrue(manualCrate != null && autoCrate != null, "bottle crates missing");

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            // Manual crate: player right-click center cell (slot 4) with one glass bottle.
            survival.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            var centerHit = new BlockHitResult(
                    new Vec3(manualPos.getX() + 0.5D, manualPos.getY() + 0.375D, manualPos.getZ() + 0.5D),
                    Direction.UP,
                    manualPos,
                    false);
            TestGameCompat.useItemOn(
                    level.getBlockState(manualPos),
                    survival.getMainHandItem(),
                    level,
                    survival,
                    InteractionHand.MAIN_HAND,
                    centerHit);
            helper.assertTrue(
                    manualCrate.items().getStackInSlot(4).is(Items.GLASS_BOTTLE),
                    "manual right-click should place glass bottle into center slot 4");

            // Automated crate: insert glass bottle via top item capability into slot 4 (no cover ever attached).
            var topHandler = BlockCapabilities.itemHandler(level, autoPos, Direction.UP);
            helper.assertTrue(
                    topHandler != null && topHandler.insertItem(4, new ItemStack(Items.GLASS_BOTTLE), false).isEmpty(),
                    "top item capability should insert glass bottle into center slot 4");
            var savedAuto = NbtCompat.saveWithoutMetadata(autoCrate, level.registryAccess());
            helper.assertFalse(
                    savedAuto.contains("gt.component_covers"),
                    "capability access on uncovered bottle crate must not allocate gt.component_covers: " + savedAuto);

            // Harvest both with a diamond axe via real destroyBlock.
            var axe = new ItemStack(Items.DIAMOND_AXE);
            var manualBox = new AABB(manualPos).inflate(2.0D);
            var autoBox = new AABB(autoPos).inflate(2.0D);
            level.getEntitiesOfClass(ItemEntity.class, manualBox).forEach(ItemEntity::discard);
            level.getEntitiesOfClass(ItemEntity.class, autoBox).forEach(ItemEntity::discard);
            survival.setItemInHand(InteractionHand.MAIN_HAND, axe.copy());
            helper.assertTrue(survival.gameMode.destroyBlock(manualPos), "diamond axe should break manual crate");
            survival.setItemInHand(InteractionHand.MAIN_HAND, axe.copy());
            helper.assertTrue(survival.gameMode.destroyBlock(autoPos), "diamond axe should break auto crate");

            var manualDrop = singleDrop(helper, manualPos, item("bottle_crate"), "manual bottle_crate");
            var autoDrop = singleDrop(helper, autoPos, item("bottle_crate"), "automated bottle_crate");
            var autoData = gregtech.bridge.stack.BlockEntityData.read(autoDrop);
            helper.assertTrue(
                    autoData != null && !autoData.contains("gt.component_covers"),
                    "automated bottle_crate drop must not contain gt.component_covers: " + autoData);
            helper.assertTrue(
                    StackCompat.mergeable(manualDrop, autoDrop),
                    "manual and automated bottle crates with identical contents must stack");
            level.getEntitiesOfClass(ItemEntity.class, manualBox).forEach(ItemEntity::discard);
            level.getEntitiesOfClass(ItemEntity.class, autoBox).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void previewGetDropsBeforePlayerDestroyDoesNotConsumeStagedCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                be != null && be.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            var state = level.getBlockState(pos);
            helper.assertTrue(
                    state.onDestroyedByPlayer(level, pos, survival, true, level.getFluidState(pos)),
                    "onDestroyedByPlayer should remove mixer_bronze and stage cover");

            // Simulate an external listener previewing Block.getDrops before formal playerDestroy.
            var preview = Block.getDrops(state, level, pos, be, survival, wrench);
            helper.assertTrue(
                    preview.stream().noneMatch(s -> s.is(shutter)),
                    "non-settling getDrops preview must not hand out staged covers: " + preview);

            // Formal settlement must still deliver the cover once (auto-collected or popped), never 0 or 2.
            var box = new AABB(pos).inflate(2.0D);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            state.getBlock().playerDestroy(level, survival, pos, state, be, wrench);
            gregtech.content.cover.ComponentCoverFallbackEvents.onLevelTickPost(level);
            int totalShutters = survival.getInventory().countItem(shutter) + countItemEntities(level, box, shutter);
            int totalMixers = survival.getInventory().countItem(item("mixer_bronze"))
                    + countItemEntities(level, box, item("mixer_bronze"));
            helper.assertTrue(
                    totalShutters == 1 && totalMixers == 1,
                    "formal playerDestroy after preview must yield 1 mixer and 1 shutter, got mixers="
                            + totalMixers
                            + ", shutters="
                            + totalShutters);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void directDropResourcesWithoutPlayerDestroyDropsCoverOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var directPos = place(helper, 1, 2, "mixer_bronze");
        var directBe = (BasicMachineBlockEntity) level.getBlockEntity(directPos);
        var orphanPos = place(helper, 5, 2, "mixer_bronze");
        var orphanBe = (BasicMachineBlockEntity) level.getBlockEntity(orphanPos);
        helper.assertTrue(
                directBe != null
                        && orphanBe != null
                        && directBe.attachCover(Direction.UP, new ItemStack(shutter))
                        && orphanBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "direct and orphan mixer_bronze fixtures should accept shutter_cover");

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        survival.getInventory().clearContent();
        survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);

        var directState = level.getBlockState(directPos);
        var directBox = new AABB(directPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, directBox).forEach(ItemEntity::discard);
        helper.assertTrue(
                directState.onDestroyedByPlayer(level, directPos, survival, true, level.getFluidState(directPos)),
                "direct removal should remove mixer_bronze and stage cover");
        directState.getBlock().destroy(level, directPos, directState);
        Block.dropResources(directState, level, directPos, directBe, survival, wrench);

        var orphanState = level.getBlockState(orphanPos);
        var orphanBox = new AABB(orphanPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, orphanBox).forEach(ItemEntity::discard);
        helper.assertTrue(
                orphanState.onDestroyedByPlayer(level, orphanPos, survival, true, level.getFluidState(orphanPos)),
                "orphan removal should remove mixer_bronze and stage cover");

        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        int totalMixers = survival.getInventory().countItem(item("mixer_bronze"))
                                + countItemEntities(level, directBox, item("mixer_bronze"));
                        int directShutters = survival.getInventory().countItem(shutter)
                                + countItemEntities(level, directBox, shutter);
                        int orphanShutters = countItemEntities(level, orphanBox, shutter);
                        helper.assertTrue(
                                totalMixers == 1 && directShutters == 1,
                                "direct dropResources without playerDestroy must yield 1 mixer and 1 shutter, got mixers="
                                        + totalMixers
                                        + ", shutters="
                                        + directShutters);
                        helper.assertTrue(
                                orphanShutters == 1,
                                "orphan onDestroyedByPlayer without settlement must flush exactly 1 shutter, got "
                                        + orphanShutters);
                    } finally {
                        survival.discard();
                        level.getEntitiesOfClass(ItemEntity.class, directBox).forEach(ItemEntity::discard);
                        level.getEntitiesOfClass(ItemEntity.class, orphanBox).forEach(ItemEntity::discard);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 60)
    public static void breakingUniversalExtenderResetsAdjacentMachineControl(GameTestHelper helper) {
        var level = helper.getLevel();
        var extenderBlock = (gregtech.content.block.misc.SourceExtenderBlock)
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "universal_extender"));
        var northFacing = extenderBlock
                .defaultBlockState()
                .setValue(gregtech.content.block.misc.SourceExtenderBlock.FACING, Direction.NORTH);

        // 1. Universal extender with unpowered redstone_machine_switch stops mixer to its north.
        var mixerPos = place(helper, 1, 2, "mixer_bronze");
        var switchExtPos = helper.absolutePos(new BlockPos(1, 1, 3));
        level.setBlockAndUpdate(switchExtPos, northFacing);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var switchExt = (gregtech.content.block.misc.ExtenderBlockEntity) level.getBlockEntity(switchExtPos);
        var machineSwitch = item("redstone_machine_switch");
        helper.assertTrue(
                mixer != null
                        && switchExt != null
                        && switchExt.attachCover(Direction.UP, new ItemStack(machineSwitch)),
                "switch universal_extender fixture should accept redstone_machine_switch");

        // 2. Universal extender with powered redstone_selector sets LV motor mode to 15.
        var motorPos = place(helper, 4, 2, "electric_motor_lv");
        var selExtPos = helper.absolutePos(new BlockPos(4, 1, 3));
        level.setBlockAndUpdate(selExtPos, northFacing);
        var motor = (gregtech.content.blockentity.energy.EnergyNodeBlockEntity) level.getBlockEntity(motorPos);
        var selExt = (gregtech.content.block.misc.ExtenderBlockEntity) level.getBlockEntity(selExtPos);
        var selector = item("redstone_selector");
        helper.assertTrue(
                motor != null && selExt != null && selExt.attachCover(Direction.UP, new ItemStack(selector)),
                "selector universal_extender fixture should accept redstone_selector");
        level.setBlockAndUpdate(selExtPos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertFalse(
                            mixer.machineControl(null).enabled(),
                            "unpowered redstone_machine_switch on extender should stop north mixer");
                    helper.assertTrue(
                            motor.machineControl(null).mode() == 15,
                            "powered redstone_selector on extender should set north motor mode to 15, got "
                                    + motor.machineControl(null).mode());
                    var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
                    survival.getInventory().clearContent();
                    survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    var switchBox = new AABB(switchExtPos).inflate(2.0D);
                    var selBox = new AABB(selExtPos).inflate(2.0D);
                    level.getEntitiesOfClass(ItemEntity.class, switchBox).forEach(ItemEntity::discard);
                    level.getEntitiesOfClass(ItemEntity.class, selBox).forEach(ItemEntity::discard);
                    helper.assertTrue(
                            survival.gameMode.destroyBlock(switchExtPos),
                            "wrench should break switch universal_extender");
                    helper.assertTrue(
                            survival.gameMode.destroyBlock(selExtPos),
                            "wrench should break selector universal_extender");
                    int switches = survival.getInventory().countItem(machineSwitch)
                            + countItemEntities(level, switchBox, machineSwitch);
                    int selectors = survival.getInventory().countItem(selector)
                            + countItemEntities(level, selBox, selector);
                    helper.assertTrue(
                            switches == 1 && selectors == 1,
                            "breaking both extenders must yield exactly 1 switch and 1 selector, got "
                                    + switches
                                    + ", "
                                    + selectors);
                    level.getEntitiesOfClass(ItemEntity.class, switchBox).forEach(ItemEntity::discard);
                    level.getEntitiesOfClass(ItemEntity.class, selBox).forEach(ItemEntity::discard);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(
                                mixer.machineControl(null).enabled(),
                                "north mixer must re-enable after removing controlling universal_extender");
                        var mixerTag = NbtCompat.saveWithoutMetadata(mixer, level.registryAccess());
                        helper.assertFalse(
                                mixerTag.getBoolean("gt.control_stopped"),
                                "mixer NBT must not keep gt.control_stopped=true after extender removal: " + mixerTag);
                        helper.assertTrue(
                                motor.machineControl(null).mode() == 0,
                                "north motor mode must reset to 0 after removing selector universal_extender, got "
                                        + motor.machineControl(null).mode());
                    } finally {
                        survival.discard();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 80)
    public static void burningWoodenPipePreservesDrainIntakeBatch(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipePos = helper.absolutePos(new BlockPos(3, 2, 3));
        var sourcePos = pipePos.west();
        var drumPos = pipePos.east();

        for (var side : Direction.values()) {
            if (side != Direction.EAST) level.setBlockAndUpdate(sourcePos.relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(sourcePos, Blocks.LAVA.defaultBlockState());
        var woodPipe = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_medium_wood"));
        level.setBlockAndUpdate(
                pipePos,
                woodPipe.defaultBlockState()
                        .setValue(gregtech.content.transport.pipe.fluid.FluidPipeBlock.WEST, true)
                        .setValue(gregtech.content.transport.pipe.fluid.FluidPipeBlock.EAST, true));
        level.setBlockAndUpdate(drumPos, GTTanks.DRUM_STEEL.get().defaultBlockState());

        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pipePos);
        var drum = (gregtech.content.blockentity.machine.TankBlockEntity) level.getBlockEntity(drumPos);
        var drainItem = item(gregtech.content.cover.CoverAttachmentBehaviors.DRAIN);
        helper.assertTrue(
                pipe != null
                        && drum != null
                        && level.getFluidState(sourcePos).isSource()
                        && pipe.attachCover(Direction.WEST, new ItemStack(drainItem)),
                "wood pipe lava drain fixture should initialize cleanly");
        var box = new AABB(pipePos).inflate(3.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getBlockState(pipePos).isAir(),
                        "wooden pipe should burn down after intaking lava"))
                .thenExecute(() -> {
                    helper.assertFalse(
                            level.getFluidState(sourcePos).isSource(),
                            "lava source should have been drained into the cover batch");
                    helper.assertTrue(
                            drum.getFluidInTank(0).isEmpty(),
                            "drum should receive 0 mB when wooden pipe burns on lava intake");
                    var droppedDrain = singleDrop(helper, pipePos, drainItem, "burned wooden pipe drain cover");
                    var tag = StackData.read(droppedDrain);
                    long storedAmount = tag == null ? 0L : tag.getCompound("gt.cover.intake").getLong("Amount");
                    helper.assertTrue(
                            storedAmount == 1000L,
                            "dropped drain cover must preserve 1000 mB intake batch on mid-dispatch burn, got "
                                    + storedAmount
                                    + " ("
                                    + tag
                                    + ")");
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }
}

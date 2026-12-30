package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.inventory.BlockContents;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Real host reloads, retained capabilities and cover admission. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRuntimeTests {
    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void liveEngineReloadRebindsTheNativeFace(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("engine_steam_bronze")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var engine = level.getBlockEntity(pos);
        var input = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(input != null && input.getTanks() == 1, "Rear steam input missing");
        var saved = NbtCompat.saveWithoutMetadata(engine, level.registryAccess());
        saved.putInt("fc_fluidOut", saved.getInt("fc_fluidIn"));
        saved.putInt("fc_fluidIn", 0);
        NbtCompat.loadBlockEntity(engine, saved, level.registryAccess());
        helper.assertTrue(input.getTanks() == 0, "A retained input must not switch to the water tank");
        var output = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(output != null && output.getTanks() == 1, "A fresh query must see the water outlet");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void craftingTableHostsRespectCoverAdmission(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (String id : List.of("advanced_crafting_table", "charging_crafting_table")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var table = level.getBlockEntity(pos);
            helper.assertTrue(ComponentCoverFallback.eligible(table) && ComponentCoverFallback.uses(table)
                            && CoverAdmission.allowCovers(table, Direction.DOWN) && !CoverAdmission.allowCovers(table, Direction.UP),
                    "Wrong cover ownership or vertical faces: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void liveTableReloadPublishesSlotsAndShutterTogether(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var side = Direction.DOWN;
        var sample = new ItemStack(Items.COBBLESTONE);
        for (String id : List.of("advanced_crafting_table", "charging_crafting_table")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
            var shutter = new ItemStack(Mc.item(Mc.gregtechId("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(table.attachCover(side, shutter), "Cannot install shutter: " + id);
            var saved = NbtCompat.saveWithoutMetadata(table, level.registryAccess());
            saved.putInt("Modes", saved.getInt("Modes") | 1);
            table.removeCover(side);
            var held = BlockCapabilities.itemHandler(table, side);
            helper.assertTrue(held != null && held.getSlots() == 53 && held.insertItem(1, sample, true).isEmpty(),
                    "Expected an open table before reload: " + id);
            var notifications = new ArrayList<Boolean>();
//? if >=1.21.1 {
            /*// NeoForge forbids querying the cache from its own invalidation callback.
            var cache = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
                    net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, level, pos, side,
                    () -> !table.isRemoved(),
                    () -> notifications.add((table.modes() & 1) != 0 && table.panels().shuttered(side)));
            helper.assertTrue(cache.getCapability() != null, "Missing native capability: " + id);
*///?} else {
            table.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side)
                    .addListener(ignored -> {
                        var fresh = BlockCapabilities.itemHandler(table, side);
                        notifications.add(fresh != null && fresh.getSlots() == 37
                                && !fresh.insertItem(1, sample, true).isEmpty());
                    });
//?}
            NbtCompat.loadBlockEntity(table, saved, level.registryAccess());
            helper.assertTrue(notifications.equals(List.of(true)), "Published a partial reload: " + id + " " + notifications);
//? if >=1.21.1 {
            /*var fresh = cache.getCapability();
*///?} else {
            var fresh = BlockCapabilities.itemHandler(table, side);
//?}
            helper.assertTrue(held.getSlots() == 0 && fresh != null && fresh.getSlots() == 37
                            && !fresh.insertItem(1, sample, true).isEmpty(), "Wrong restored face: " + id);
            table.removeCover(side);
            helper.assertTrue(fresh.insertItem(1, sample, true).isEmpty(), "Restored face never reopened: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void machinePortsCloseBeforeCoverDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("mixer_bronze")).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var filter = Mc.item(Mc.gregtechId("item_filter"));
        helper.assertTrue(machine.attachCover(Direction.UP, new ItemStack(filter)), "Cannot install filter");
        var held = BlockCapabilities.itemHandler(machine, null);
        helper.assertTrue(held != null && held.getSlots() > 0, "The installed machine must expose its inventory");
        var slotsAtDrop = new ArrayList<Integer>();
        Consumer<EntityJoinLevelEvent> observe = event -> {
            if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item
                    && item.blockPosition().equals(pos) && item.getItem().is(filter)) slotsAtDrop.add(held.getSlots());
        };
//? if >=1.21.1 {
        /*var bus = NeoForge.EVENT_BUS;
        bus.addListener(EntityJoinLevelEvent.class, observe);
*///?} else {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, EntityJoinLevelEvent.class, observe);
//?}
        try {
            level.removeBlock(pos, false);
        } finally {
            bus.unregister(observe);
        }
        helper.assertTrue(slotsAtDrop.equals(List.of(0)), "Expected one cover drop after port closure: " + slotsAtDrop);
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void passiveMachineKeepsCoversAcrossUnloadAndDropsOnceWhenReplaced(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var filter = Mc.item(Mc.gregtechId("fluid_filter"));
        helper.assertTrue(drum.attachCover(Direction.UP, new ItemStack(filter)), "Cannot install filter");
        drum.onChunkUnloaded();
        drum.setRemoved();
        drum.clearRemoved();
        drum.onLoad();
        helper.assertTrue(drum.getCover(Direction.UP).is(filter)
                        && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                "A chunk unload detached the cover");
        level.removeBlock(pos, false);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos), item -> item.getItem().is(filter));
        helper.assertTrue(drum.getCover(Direction.UP).isEmpty() && drops.size() == 1 && drops.get(0).getItem().getCount() == 1,
                "A passive machine must detach its cover exactly once");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void castingDropsCloseAllSlotsBeforeTheFirstSpawn(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (String id : List.of("mold_ceramic", "mold_basin_ceramic")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var casting = level.getBlockEntity(pos);
            var lookup = level.registryAccess();
            var tag = NbtCompat.saveWithoutMetadata(casting, lookup);
            tag.putLong("gt.temperature", 1L);
            var item = new ItemStack(Items.IRON_INGOT);
            int slots = casting instanceof MoldBlockEntity ? 2 : 1;
            if (casting instanceof MoldBlockEntity) {
                var outputs = new ListTag();
                for (int slot = 0; slot < slots; slot++) {
                    var entry = new CompoundTag();
                    entry.putByte("Slot", (byte) slot);
                    entry.put("Item", NbtCompat.saveItem(item, lookup));
                    outputs.add(entry);
                }
                tag.put("gt.mold.solid_outputs", outputs);
            } else {
                tag.put("gt.basin.solid_output", NbtCompat.saveItem(item, lookup));
            }
            NbtCompat.loadBlockEntity(casting, tag, lookup);
            var held = BlockCapabilities.itemHandler(casting, null);
            helper.assertTrue(held != null && held.extractItem(0, 1, true).is(Items.IRON_INGOT),
                    "No extractable casting before replacement: " + id);
            var drops = new ArrayList<Boolean>();
            Consumer<EntityJoinLevelEvent> observe = event -> {
                if (event.getLevel() != level || !(event.getEntity() instanceof ItemEntity entity)
                        || !entity.getItem().is(Items.IRON_INGOT)
                        || !new AABB(pos).inflate(0.25).contains(entity.position())) return;
                boolean empty = casting instanceof MoldBlockEntity mold ? !mold.hasSolidOutput()
                        : ((MoldBasinBlockEntity) casting).getSolidOutput().isEmpty();
                drops.add(empty && held.getSlots() == 0 && held.extractItem(0, 1, false).isEmpty());
                if (drops.size() == 1) ((BlockContents) casting).dropContents();
            };
//? if >=1.21.1 {
            /*var bus = NeoForge.EVENT_BUS;
            bus.addListener(EntityJoinLevelEvent.class, observe);
*///?} else {
            var bus = MinecraftForge.EVENT_BUS;
            bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, EntityJoinLevelEvent.class, observe);
//?}
            try {
                level.removeBlock(pos, false);
            } finally {
                bus.unregister(observe);
            }
            helper.assertTrue(drops.size() == slots && !drops.contains(false), "Reentrant casting drops: " + id + " " + drops);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void drumAndCreativeTankWithdrawDirectCoverAndToolAccessTogether(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var water = FluidAmount.of(Fluids.WATER, 1000);
        for (String id : List.of("drum_steel", "creative_fluid_tank")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var entity = level.getBlockEntity(pos);
            var direct = (GTFluidHandler) entity;
            var host = (PanelCoverHost) entity;
            var tools = (FluidToolTarget) entity;
            if (entity instanceof CreativeFluidTankBlockEntity creative) {
                creative.setLockedFluid(water);
                var state = entity.getBlockState();
                var drops = CoverDrops.capture(state, level, entity, Block.getDrops(state, level, pos, entity));
                helper.assertTrue(drops.size() == 1 && CreativeFluidTankData.read(drops.get(0), level.registryAccess()).equals(water),
                        "The creative tank drop lost its locked fluid");
            } else helper.assertTrue(direct.fill(water, FluidAction.EXECUTE) == 1000, "Cannot fill drum");
            var held = List.of(direct, host.componentFluids(Direction.UP), tools.fluidToolHandler(Direction.UP, false),
                    BlockCapabilities.fluidHandler(entity, null), BlockCapabilities.fluidHandler(entity, Direction.NORTH));
            for (var view : held) helper.assertTrue(view.drain(1000, FluidAction.SIMULATE).equals(water), "No water: " + id);
            entity.onChunkUnloaded();
            helper.assertTrue(host.componentFluids(Direction.UP) == null && tools.fluidToolHandler(Direction.UP, true) == null,
                    "Suspended tank published a new handle: " + id);
            for (var view : held) {
                helper.assertTrue(view.getTanks() == 0 && view.getFluidInTank(0).isEmpty() && view.getTankCapacityLong(0) == 0
                                && view.getFluidAmountLong(0) == 0 && !view.isFluidValid(0, water)
                                && view.fill(water, FluidAction.EXECUTE) == 0 && view.drain(water, FluidAction.SIMULATE).isEmpty()
                                && view.drain(1000, FluidAction.EXECUTE).isEmpty(),
                        "Suspended tank remained accessible: " + id);
            }
            entity.onLoad();
            for (var view : held) helper.assertTrue(view.drain(1000, FluidAction.SIMULATE).equals(water), "Lost water: " + id);
            level.removeBlock(pos, false);
            for (var view : held) helper.assertTrue(view.getTanks() == 0 && view.drain(water, FluidAction.EXECUTE).isEmpty(),
                    "Removed tank still supplied fluid: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void retainedDrumPortFollowsFaceUnloadAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var bottom = BlockCapabilities.fluidHandler(drum, Direction.DOWN);
        var tap = drum.fluidToolHandler(Direction.DOWN, false);
        var funnel = drum.fluidToolHandler(Direction.UP, true);
        var water = FluidAmount.of(Fluids.WATER, 250);
        helper.assertTrue(bottom != null && bottom.fill(water, FluidAction.SIMULATE) == 250 && drum.getFluidInTank(0).isEmpty()
                        && bottom.fill(water, FluidAction.EXECUTE) == 250, "The drum must fill once");
        var saved = NbtCompat.saveWithoutMetadata(drum, level.registryAccess());
        helper.assertTrue(!saved.contains("gt.machine") && saved.contains("gt.tank"), "Duplicated drum save");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.EXECUTE).isEmpty(), "The automatic outlet must close a retained face");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.SIMULATE).amount() == 250, "Opening the face must restore access");
        drum.onChunkUnloaded();
        helper.assertTrue(bottom.getTanks() == 0 && bottom.fill(water, FluidAction.EXECUTE) == 0, "Suspended drum still accessible");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).isEmpty() && tap.drain(250, FluidAction.EXECUTE).isEmpty()
                        && funnel.fill(water, FluidAction.EXECUTE) == 0 && drum.fluidToolHandler(Direction.UP, true) == null,
                "Suspended drum still accessible through a tool");
        drum.onLoad();
        var fresh = BlockCapabilities.fluidHandler(drum, Direction.DOWN);
        helper.assertTrue(fresh != null && fresh.getFluidInTank(0).amount() == 250,
                "A fresh native capability query must work after same-instance reload");
        helper.assertTrue(bottom.getFluidInTank(0).amount() == 250, "Unloading lost the stored water");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).amount() == 250 && funnel.fill(water, FluidAction.SIMULATE) == 250,
                "A retained tool did not resume on reload");
        NbtCompat.loadBlockEntity(drum, new CompoundTag(), level.registryAccess());
        helper.assertTrue(bottom.getFluidInTank(0).isEmpty(), "A missing tank on full reload retained old fluid");
        saved.getCompound("gt.tank").putLong("Capacity", Long.MAX_VALUE);
        NbtCompat.loadBlockEntity(drum, saved, level.registryAccess());
        helper.assertTrue(drum.getTankCapacityLong(0) == drum.spec().capacity()
                        && bottom.drain(250, FluidAction.EXECUTE).amount() == 250, "Reload must restore only the contents");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(bottom.fill(water, FluidAction.EXECUTE) == 0 && funnel.fill(water, FluidAction.EXECUTE) == 0
                        && drum.getFluidInTank(0).isEmpty()
                        && ((TankBlockEntity) level.getBlockEntity(pos)).getFluidInTank(0).isEmpty(),
                "A retired port must not address a replacement");
        helper.succeed();
    }
}

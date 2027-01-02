package gregtech.gametest;

import static gregtech.gametest.FilterCoverTestSupport.INVERTED_KEY;
import static gregtech.gametest.FilterCoverTestSupport.click;
import static gregtech.gametest.FilterCoverTestSupport.coverKey;
import static gregtech.gametest.FilterCoverTestSupport.inverted;
import static gregtech.gametest.FilterCoverTestSupport.item;
import static gregtech.gametest.FilterCoverTestSupport.mockPlayer;
import static gregtech.gametest.FilterCoverTestSupport.northHit;
import static gregtech.gametest.FilterCoverTestSupport.place;
import static gregtech.gametest.FilterCoverTestSupport.storedItem;
import static gregtech.gametest.FilterCoverTestSupport.useScrewdriver;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.EventBusBridge;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.cover.ComponentCoverEvents;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestSyncCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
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
/*import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Cover tool-grid targeting, host admission, fallback capability gating, load/sync, and zero-mixin
 * {@code CoverHostBlock} world contract regressions.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CoverHostInteractionTests {

    private CoverHostInteractionTests() {}

    // ── Screwdriver, crowbar & panel grids ──────────────────────────────────────

    @GameTest(template = "test_empty")
    public static void screwdriverSelectsTankPumpsFromTheFront(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "pump-grid", GameType.SURVIVAL);
        try {
            var tool = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            for (var pos : List.of(place(helper, 1, 2, "drum_steel"), place(helper, 3, 2, "creative_fluid_tank"))) {
                var tank = (PanelCoverHost) level.getBlockEntity(pos);
                helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "a bare tank showed a cover grid");
                for (var side : List.of(Direction.NORTH, Direction.WEST, Direction.SOUTH))
                    helper.assertTrue(tank.attachCover(side, new ItemStack(item("compact_electric_pump_lv"))),
                            "pump did not attach on " + side);
                helper.assertTrue(CoverPlacement.coverGrid(level, pos, player), "missing screwdriver grid");
                int wear = tool.getDamageValue();
                helper.assertTrue(useScrewdriver(player, northHit(pos, .125, .5))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.WEST)) == 1
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 0
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.SOUTH)) == 0
                                && tool.getDamageValue() == wear + 10,
                        "edge must toggle only the side pump and charge once");
                helper.assertTrue(useScrewdriver(player, northHit(pos, .875, .875))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.SOUTH)) == 1
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 0,
                        "corner did not select the back pump");
                helper.assertTrue(useScrewdriver(player, northHit(pos, .5, .5))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 1,
                        "center did not select the front pump");
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void emptyScrewdriverCellsStillOperateTheMachine(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "machine-grid", GameType.SURVIVAL);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
            var pos = place(helper, 1, 2, "mixer_bronze");
            var mixer = (BasicMachineBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(mixer.attachCover(Direction.NORTH, new ItemStack(item("item_filter")))
                            && mixer.attachCover(Direction.WEST, new ItemStack(item("cover_controller"))),
                    "mixer covers did not attach");
            helper.assertTrue(useScrewdriver(player, northHit(pos, .125, .5))
                            && inverted(mixer.getCover(Direction.WEST)),
                    "the controller must not forward the already-selected edge a second time");
            helper.assertTrue(useScrewdriver(player, northHit(pos, .875, .5))
                            && !inverted(mixer.getCover(Direction.NORTH))
                            && NbtCompat.saveWithoutMetadata(mixer, level.registryAccess())
                                    .getCompound("gt.machine_tools").getByte("mode") == 1,
                    "empty edge must change machine mode, not the front filter");

            var hopperPos = place(helper, 3, 2, "hopper_bronze");
            var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
            byte mode = hopper.getMode();
            helper.assertTrue(hopper.attachCover(Direction.UP, new ItemStack(item("shutter_cover")))
                            && useScrewdriver(player, northHit(hopperPos, .5, .875))
                            && inverted(hopper.getCover(Direction.UP)) && hopper.getMode() == mode,
                    "the top cover must take precedence over the hopper");
            helper.assertTrue(useScrewdriver(player, northHit(hopperPos, .5, .5)) && hopper.getMode() != mode,
                    "empty center must still cycle hopper mode");

            var hammerPos = place(helper, 5, 2, "auto_hammer_bronze");
            var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);
            var strike = hammer.strikeMode();
            helper.assertTrue(!CoverPlacement.coverGrid(level, hammerPos, player)
                            && useScrewdriver(player, northHit(hammerPos, .5, .5)) && hammer.strikeMode() != strike,
                    "bare auto-hammer must still cycle strike mode");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void directCoverClicksUseTheSameScrewdriverGrid(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var level = helper.getLevel();
        var tool = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        for (var pos : List.of(place(helper, 1, 2, "item_pipe_medium_brass"), place(helper, 3, 2, "mixer_bronze"))) {
            var host = (PanelCoverHost) level.getBlockEntity(pos);
            helper.assertTrue(host.attachCover(Direction.NORTH, new ItemStack(item("item_filter")))
                            && host.attachCover(Direction.WEST, new ItemStack(item("item_filter"))),
                    "filters did not attach");
            helper.assertTrue(click(player, northHit(pos, .125, .5), tool)
                            && inverted(host.getCover(Direction.WEST)) && !inverted(host.getCover(Direction.NORTH)),
                    "direct block use toggled the wrong filter");
            helper.assertTrue(host.attachCover(Direction.EAST, new ItemStack(item("compact_robot_arm_lv"))),
                    "robot arm did not attach");
            int slot = ComponentCoverRuntime.slot(host.getCover(Direction.EAST));
            player.setShiftKeyDown(true);
            helper.assertTrue(click(player, northHit(pos, .875, .5), tool)
                            && ComponentCoverRuntime.slot(host.getCover(Direction.EAST)) == slot - 1,
                    "sneaking must decrement the selected robot arm slot exactly once");
            player.setShiftKeyDown(false);
        }
        var pos = place(helper, 5, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        helper.assertTrue(covers.attach(Direction.SOUTH, new ItemStack(item("filtered_logistics_import_bus_item")))
                        && CoverPlacement.coverGrid(level, pos, player)
                        && click(player, northHit(pos, .875, .875), tool)
                        && LogisticsCoverInteraction.value(covers.get(Direction.SOUTH)) == 1,
                "the logistics-only grid must select the rear bus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void pipeCrowbarReturnsCoverWithoutToolWear(GameTestHelper helper) {
        Player player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        var crowbar = GTToolHelper.displayTool(GTToolType.CROWBAR);
        int damage = crowbar.getDamageValue();
        var itemPipe = place(helper, 1, 2, "item_pipe_medium_brass");
        var fluidPipe = place(helper, 3, 2, "pipe_large_steel");
        for (BlockPos pos : List.of(itemPipe, fluidPipe)) {
            var host = (gregtech.content.cover.PipeCoverHost) helper.getLevel().getBlockEntity(pos);
            var filter = new ItemStack(item(pos.equals(itemPipe) ? "item_filter" : "fluid_filter"));
            helper.assertTrue(host.attachCover(Direction.UP, filter), "filter attaches to the pipe");
            int count = player.getInventory().countItem(filter.getItem());
            helper.assertTrue(click(player, pos, Direction.UP, crowbar) && host.getCover(Direction.UP).isEmpty(),
                    "a crowbar removes the pipe cover");
            helper.assertTrue(player.getInventory().countItem(filter.getItem()) == count + 1
                            && crowbar.getDamageValue() == damage,
                    "the cover is returned to the player without wearing the crowbar");
        }
        helper.succeed();
    }

    // ── Fallback hosts, facing, load/sync & legacy vessels ──────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void gtBlockEntityFluidCapabilityAndFallbackShutterCover(GameTestHelper helper) {
        var level = helper.getLevel();
        var dumpPos = place(helper, 1, 2, "ender_garbage_dump");
        var dump = level.getBlockEntity(dumpPos);
        helper.assertTrue(
                dump instanceof gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity
                        && dump instanceof gregtech.bridge.blockentity.GTBlockEntity
                        && !(dump instanceof gregtech.content.cover.PanelCoverHost),
                "ender_garbage_dump must be a plain GTBlockEntity without cover host ownership");
        var garbage = gregtech.content.world.GarbageData.get(level);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        garbage.trash(water);
        try {
            var openDump = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, dumpPos, Direction.UP);
            helper.assertTrue(
                    openDump != null && openDump.drain(water, FluidAction.SIMULATE).amount() == 1000,
                    "ender_garbage_dump did not expose drainable water capability on UP");
            helper.assertFalse(
                    gregtech.content.cover.CoverAdmission.allowCovers(dump, Direction.UP),
                    "ender_garbage_dump unexpectedly bypassed CoverAdmission");
            helper.assertFalse(
                    CoverPlacement.canPlace(level, dumpPos, Direction.UP, new ItemStack(item("shutter_cover"))),
                    "ender_garbage_dump unexpectedly accepted shutter_cover preview");
        } finally {
            var cleanup = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, dumpPos, Direction.DOWN);
            if (cleanup != null) cleanup.drain(water, FluidAction.EXECUTE);
        }

        // A cached handler must consult the current shutter, even when it predates the cover.
        var boilerPos = place(helper, 3, 2, "steam_boiler_bronze");
        var boiler = level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boiler instanceof gregtech.content.blockentity.machine.BoilerTankBlockEntity
                        && boiler instanceof gregtech.content.cover.PanelCoverHost,
                "steam_boiler_bronze did not bind its GTBlockEntity fallback cover host");
        var boilerHost = (gregtech.content.cover.PanelCoverHost) boiler;
        var openBoiler = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                openBoiler != null && openBoiler.fill(water, FluidAction.SIMULATE) == 1000,
                "steam_boiler_bronze did not accept water on NORTH before shutter");
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertTrue(
                boilerHost.attachCover(Direction.NORTH, shutter) && boilerHost.panels().shuttered(Direction.NORTH),
                "shutter_cover did not close on steam_boiler_bronze NORTH");
        var shuttered = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                shuttered != null
                        && shuttered.fill(water, FluidAction.SIMULATE) == 0
                        && openBoiler.fill(water, FluidAction.SIMULATE) == 0,
                "shutter_cover on NORTH did not block fluid fill on steam_boiler_bronze");
        var otherSide = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.SOUTH);
        helper.assertTrue(
                otherSide != null && otherSide.fill(water, FluidAction.SIMULATE) == 1000,
                "shutter_cover on NORTH unexpectedly blocked fluid fill on SOUTH");
        boilerHost.removeCover(Direction.NORTH);
        var reopened = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                reopened != null && reopened.fill(water, FluidAction.SIMULATE) == 1000,
                "removing shutter_cover did not restore fluid fill on NORTH");
//? if <1.21.1 {
        var gt = (gregtech.bridge.blockentity.GTBlockEntity) boiler;
        var fluid = net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER;
        var north = gt.getCapability(fluid, Direction.NORTH);
        var south = gt.getCapability(fluid, Direction.SOUTH);
        helper.assertTrue(north.isPresent() && north == gt.getCapability(fluid, Direction.NORTH),
                "the same source should reuse its derived capability");
        gt.invalidateBlockCapability(Direction.NORTH);
        helper.assertTrue(!north.isPresent() && south.isPresent() && gt.getCapability(fluid, Direction.NORTH).isPresent(),
                "invalidating one source must retire only its derived capability");
//?}
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void panelItemFallbackRespectsHopperGrid(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "panel-grid", GameType.SURVIVAL);
        try {
            player.setShiftKeyDown(true);
            var pos = place(helper, 1, 2, "hopper_bronze");
            var hopper = (PanelCoverHost) level.getBlockEntity(pos);
            var west = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(.125, 1, .5), Direction.UP, pos, false);
            for (String id : List.of("panel_wood", "panel_concrete_red")) {
                var panel = new ItemStack(item(id), 2);
                player.setItemInHand(InteractionHand.MAIN_HAND, panel);
                helper.assertTrue(CoverPlacement.coverGrid(level, pos, player)
                                && !CoverPlacement.canPlace(level, pos, Direction.WEST, panel)
                                && CoverPlacement.canPlace(level, pos, Direction.UP, panel),
                        id + " must only fit on top of a hopper");
                player.gameMode.useItemOn(player, level, panel, InteractionHand.MAIN_HAND, west);
                helper.assertTrue(!hopper.hasAttachedCovers() && panel.getCount() == 2,
                        id + " attached to the top after the west edge was refused");
                var up = new UseOnContext(player, InteractionHand.MAIN_HAND, northHit(pos, .5, .875));
                helper.assertTrue(panel.getItem().useOn(up).consumesAction()
                                && hopper.getCover(Direction.UP).is(panel.getItem()) && panel.getCount() == 1,
                        id + " item use must install exactly one panel on the selected top face");
                hopper.removeCover(Direction.UP);
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void advancedCraftingTableCoversFollowFacing(GameTestHelper helper) {
        checkTableCovers(helper, "advanced_crafting_table", 1, Direction.NORTH);
        checkTableCovers(helper, "advanced_crafting_table", 3, Direction.EAST);
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void chargingCraftingTableCoversFollowFacing(GameTestHelper helper) {
        checkTableCovers(helper, "charging_crafting_table", 1, Direction.NORTH);
        checkTableCovers(helper, "charging_crafting_table", 3, Direction.EAST);
        helper.succeed();
    }

    private static void checkTableCovers(GameTestHelper helper, String path, int x, Direction front) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(x, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        var left = front.getCounterClockWise();
        var right = front.getClockWise();
        var allowed = List.of(Direction.DOWN, left, right);
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        for (var side : Direction.values()) {
            helper.assertTrue(CoverPlacement.canPlace(level, pos, side, shutter) == allowed.contains(side),
                    path + " facing " + front + ": wrong preview on " + side);
            if (!allowed.contains(side))
                helper.assertFalse(table.attachCover(side, shutter), path + " accepted a shutter on " + side);
        }

        // Automation slot 0 is output-only; slot 1 is the first storage slot.
        var stack = new ItemStack(Items.COBBLESTONE);
        var cached = BlockCapabilities.itemHandler(level, pos, left);
        helper.assertTrue(cached != null && cached.insertItem(1, stack, true).isEmpty(), path + " not open on " + left);
        helper.assertTrue(table.attachCover(left, shutter), path + " failed to attach on " + left);
        var gated = BlockCapabilities.itemHandler(level, pos, left);
        var other = BlockCapabilities.itemHandler(level, pos, right);
        helper.assertTrue(gated != null && gated.insertItem(1, stack, true).getCount() == 1
                        && cached.insertItem(1, stack, true).getCount() == 1,
                path + " shutter failed to gate fresh and cached handlers on " + left);
        helper.assertTrue(other != null && other.insertItem(1, stack, true).isEmpty(), path + " also blocked " + right);
        helper.assertTrue(table.attachCover(right, shutter), path + " failed to attach on " + right);

        var player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, shutter.copy());
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, -0.5D, 0), Direction.DOWN, pos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(event));
        helper.assertTrue(event.isCanceled() && player.getMainHandItem().isEmpty() && table.panels().shuttered(Direction.DOWN),
                path + " did not install the bottom shutter on right click");

        var loaded = (AdvancedCraftingTableBlockEntity) reloadOnce(helper, table, coverKey(left));
        try {
            for (var side : Direction.values())
                helper.assertTrue(loaded.panels().shuttered(side) == allowed.contains(side),
                        path + " facing " + front + ": wrong shutter state after reload on " + side);
            table.removeCover(left);
            helper.assertTrue(cached.insertItem(1, stack, true).isEmpty(), path + " stayed closed after removal");
            // A detached machine cannot borrow the open table's port at the same position.
            loaded.setLevel(level);
            helper.assertTrue(loaded.componentItems(left) == null, path + " exposed a port before placement");
            level.setBlockEntity(loaded);
            var restored = loaded.componentItems(left);
            helper.assertTrue(restored != null && restored.insertItem(1, stack, true).getCount() == 1,
                    path + " lost the item gate after reload on " + left);
            loaded.removeCover(left);
            helper.assertTrue(restored.insertItem(1, stack, true).isEmpty() && cached.getSlots() == 0,
                    path + " did not reopen only the replacement's port");
        } finally {
            if (level.getBlockEntity(pos) == loaded) level.removeBlockEntity(pos);
            else loaded.setRemoved();
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fullLoadReadsEachCoverOnceAndPartialUpdatesPreserveSlots(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var boiler = level.getBlockEntity(place(helper, 1, 2, "steam_boiler_bronze"));
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertTrue(((PanelCoverHost) boiler).attachCover(Direction.NORTH, shutter), "boiler accepts shutter");
        var partial = NbtCompat.getUpdateTag(boiler, lookup);
        helper.assertFalse(partial.contains(coverKey(Direction.NORTH)) || partial.contains("gt.component_covers"),
                "ordinary machine updates must not duplicate the cover sync");
        var loaded = reloadOnce(helper, boiler, coverKey(Direction.NORTH));
        try {
            var host = (PanelCoverHost) loaded;
            helper.assertTrue(host.panels().shuttered(Direction.NORTH), "shutter survives full load");
            NbtCompat.loadBlockEntityWithComponents(loaded, partial, lookup);
            helper.assertTrue(host.panels().shuttered(Direction.NORTH), "partial update retained the shutter");
            var empty = new CompoundTag();
            empty.putBoolean("gt.component_covers", true);
            ComponentCoverFallback.read(loaded, empty, lookup);
            helper.assertTrue(host.getCover(Direction.NORTH).isEmpty(), "authoritative empty sync cleared the shutter");
        } finally {
            loaded.setRemoved();
        }

        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(place(helper, 3, 2, "logistics_wire"));
        var bus = new ItemStack(item("filtered_logistics_import_bus_item"));
        helper.assertTrue(wire.logisticsCovers().attach(Direction.UP, bus), "wire accepts bus");
        var restored = (LogisticsWireBlockEntity) reloadOnce(helper, wire, "gt.logistics.cover." + Direction.UP.ordinal());
        try {
            helper.assertTrue(restored.logisticsCovers().get(Direction.UP).is(bus.getItem()), "logistics slot survived");
            helper.assertTrue(ComponentCoverFallback.active().contains(restored), "logistics-only host tracked after load");
            restored.setRemoved();
            helper.assertFalse(ComponentCoverFallback.active().contains(restored), "removal cleared tracking");
            restored.clearRemoved();
            helper.assertTrue(ComponentCoverFallback.active().contains(restored), "revival restored tracking");
        } finally {
            restored.setRemoved();
        }
        helper.succeed();
    }

    private static BlockEntity reloadOnce(GameTestHelper helper, BlockEntity original, String key) {
        class CountingTag extends CompoundTag {
            int reads;

            @Override
            public CompoundTag getCompound(String name) {
                if (key.equals(name)) reads++;
                return super.getCompound(name);
            }
        }
        var tag = new CountingTag();
        var loaded = TestSyncCompat.reload(original, tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded != null && tag.reads == 1, "expected one read of " + key + ", got " + tag.reads);
        return loaded;
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void legacyVesselCoversAreSilentlyDiscardedWithoutDecoratingFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 1, 2, "bathing_pot_wood");
        var pot = (ProcessingToolBlockEntity) level.getBlockEntity(pos);
        var face = Direction.NORTH;
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var open = BlockCapabilities.fluidHandler(level, pos, face);
        helper.assertTrue(open != null && open == pot.resolveGTFluidCapability(face)
                        && open.fill(water, FluidAction.SIMULATE) == 1000,
                "empty vessel must expose the machine port without a cover wrapper");
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertFalse(pot.attachCover(face, shutter), "new covers on vessels are forbidden");
        var lookup = level.registryAccess();
        var legacy = NbtCompat.saveWithoutMetadata(pot, lookup);
        legacy.putBoolean("gt.component_covers", true);
        legacy.put(coverKey(face), NbtCompat.saveItem(shutter, lookup));
        NbtCompat.loadBlockEntityWithComponents(pot, legacy, lookup);
        helper.assertTrue(pot.getCover(face).isEmpty(), "legacy cover NBT on disallowed vessel must be silently discarded");
        var resaved = NbtCompat.saveWithoutMetadata(pot, lookup);
        helper.assertFalse(resaved.contains("gt.component_covers") || resaved.contains(coverKey(face)),
                "disallowed vessel must not re-save discarded cover NBT");
        var afterLoad = BlockCapabilities.fluidHandler(level, pos, face);
        helper.assertTrue(afterLoad == open && afterLoad.fill(water, FluidAction.SIMULATE) == 1000,
                "vessel fluid port must stay unwrapped after loading legacy cover NBT");
        var player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
        helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "disallowed vessel must not show screwdriver grid");
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.CROWBAR));
        helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "disallowed vessel must not show crowbar grid");
        var chestPos = helper.absolutePos(new BlockPos(3, 1, 2));
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = level.getBlockEntity(chestPos);
        helper.assertTrue(chest != null && !(chest instanceof PanelCoverHost), "vanilla chests are not GT cover hosts");
        helper.succeed();
    }

    // ── Zero-mixin cover host contracts ─────────────────────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void setLevelSendBlockUpdatedDoesNotRecurseOnForeignOrGtHost(GameTestHelper helper) {
        var level = helper.getLevel();

        // 1. Foreign (non-GT) EntityBlock calling sendBlockUpdated inside setLevel before chunk.blockEntities.put
        var foreignPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var chestState = Blocks.CHEST.defaultBlockState();
        level.setBlockAndUpdate(foreignPos, chestState);
        var foreignChunk = level.getChunkAt(foreignPos);
        foreignChunk.removeBlockEntity(foreignPos);
        var foreignDepth = new int[] {0};
        var foreignBe = new net.minecraft.world.level.block.entity.ChestBlockEntity(foreignPos, chestState) {
            @Override
            public void setLevel(net.minecraft.world.level.Level world) {
                super.setLevel(world);
                foreignDepth[0]++;
                if (foreignDepth[0] > 4) throw new AssertionError("re-entrant setLevel recursion on foreign block");
                world.sendBlockUpdated(foreignPos, chestState, chestState, Block.UPDATE_ALL);
                chestState.getSignal(world, foreignPos, Direction.NORTH);
                chestState.isFaceSturdy(world, foreignPos, Direction.UP);
                // Assert inside setLevel before LevelChunk#setBlockEntity puts foreignBe into blockEntities:
                // on unpatched global mixins, sendBlockUpdated lazily creates a second vanilla ChestBlockEntity here.
                helper.assertFalse(
                        foreignChunk.getBlockEntities().containsKey(foreignPos),
                        "foreign sendBlockUpdated/signal query created a block entity during setLevel");
            }
        };
        foreignChunk.setBlockEntity(foreignBe);
        helper.assertTrue(foreignDepth[0] == 1, "foreign setLevel should run once, ran " + foreignDepth[0]);
        helper.assertTrue(
                foreignChunk.getBlockEntities().get(foreignPos) == foreignBe,
                "foreign block entity was replaced during setLevel");

        // 2. GT cover host calling sendBlockUpdated/getSignal/isFaceSturdy inside setLevel before put
        var gtPos = place(helper, 3, 1, "steam_boiler_bronze");
        var boilerState = level.getBlockState(gtPos);
        var gtChunk = level.getChunkAt(gtPos);
        gtChunk.removeBlockEntity(gtPos);
        var gtDepth = new int[] {0};
        var gtBe = new gregtech.content.blockentity.machine.BoilerTankBlockEntity(gtPos, boilerState) {
            @Override
            public void setLevel(net.minecraft.world.level.Level world) {
                super.setLevel(world);
                gtDepth[0]++;
                if (gtDepth[0] > 4) throw new AssertionError("re-entrant setLevel recursion on GT cover host");
                world.sendBlockUpdated(gtPos, boilerState, boilerState, Block.UPDATE_ALL);
                boilerState.getSignal(world, gtPos, Direction.NORTH);
                boilerState.getDirectSignal(world, gtPos, Direction.NORTH);
                boilerState.isFaceSturdy(world, gtPos, Direction.UP);
                helper.assertFalse(
                        gtChunk.getBlockEntities().containsKey(gtPos),
                        "GT cover host sendBlockUpdated/signal query created a block entity during setLevel");
            }
        };
        gtChunk.setBlockEntity(MachineDefinition.finish(gtBe));
        helper.assertTrue(gtDepth[0] == 1, "GT cover host setLevel should run once, ran " + gtDepth[0]);
        helper.assertTrue(
                gtChunk.getBlockEntities().get(gtPos) == gtBe,
                "GT cover host block entity was replaced during setLevel");

        // 3. Read-only collision queries through Level and PathNavigationRegion must not promote pendingBlockEntities
        gtChunk.removeBlockEntity(gtPos);
        var pendingTag = new net.minecraft.nbt.CompoundTag();
        pendingTag.putString("id", "DUMMY");
        pendingTag.putInt("x", gtPos.getX());
        pendingTag.putInt("y", gtPos.getY());
        pendingTag.putInt("z", gtPos.getZ());
        gtChunk.setBlockEntityNbt(pendingTag);
        boilerState.getCollisionShape(level, gtPos);
        helper.assertFalse(
                gtChunk.getBlockEntities().containsKey(gtPos),
                "Level collision query promoted pending block entity");
        helper.assertTrue(
                gtChunk.getBlockEntityNbt(gtPos) != null,
                "Level collision query consumed pending block entity tag");

        var navRegion = new net.minecraft.world.level.PathNavigationRegion(
                level, gtPos.offset(-1, -1, -1), gtPos.offset(1, 1, 1));
        net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getFloorLevel(navRegion, gtPos.above());
        helper.assertFalse(
                gtChunk.getBlockEntities().containsKey(gtPos),
                "PathNavigationRegion collision query promoted pending block entity");
        helper.assertTrue(
                gtChunk.getBlockEntityNbt(gtPos) != null,
                "PathNavigationRegion collision query consumed pending block entity tag");

        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void everyAdmittedCoverHostImplementsCoverHostBlockWithDynamicShape(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var missingHost = new ArrayList<String>();
        var missingDynamic = new ArrayList<String>();
        var orphanedHost = new ArrayList<String>();
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            if (!"gt6ce".equals(id.getNamespace())) continue;
            Block block = entry.getValue();
            if (!(block instanceof net.minecraft.world.level.block.EntityBlock entityBlock)) continue;
            BlockState state = block.defaultBlockState();
            BlockEntity be = entityBlock.newBlockEntity(pos, state);
            if (be == null) continue;
            boolean supports = be instanceof gregtech.content.blockentity.CoveredBlockEntity covered
                    && covered.supportsCovers();
            if (supports) {
                if (!(block instanceof gregtech.content.cover.CoverHostBlock)) missingHost.add(id.getPath());
                if (!block.hasDynamicShape()) missingDynamic.add(id.getPath());
            } else if (block instanceof gregtech.content.cover.CoverHostBlock) {
                orphanedHost.add(id.getPath());
            }
        }
        helper.assertTrue(missingHost.isEmpty(), "admitted cover hosts missing CoverHostBlock: " + missingHost);
        helper.assertTrue(missingDynamic.isEmpty(), "admitted cover hosts missing dynamicShape(): " + missingDynamic);
        helper.assertTrue(orphanedHost.isEmpty(), "non-cover blocks still implementing CoverHostBlock: " + orphanedHost);

        // Verify solid hosts retain isSolid()/blocksMotion() after enabling dynamicShape()
        for (var solidId : List.of("mixer_bronze", "steam_boiler_bronze", "canner_galvanized_steel")) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", solidId));
            helper.assertTrue(block != Blocks.AIR, "missing expected solid fixture " + solidId);
            BlockState state = block.defaultBlockState();
            helper.assertTrue(state.isSolid(), solidId + " must stay solid after enabling dynamicShape()");
            helper.assertTrue(state.blocksMotion(), solidId + " must block motion after enabling dynamicShape()");
        }
        // Verify non-solid pipe hosts stay non-solid
        for (var nonSolidId : List.of("item_pipe_medium_brass", "pipe_medium_steel")) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", nonSolidId));
            helper.assertTrue(block != Blocks.AIR, "missing expected non-solid fixture " + nonSolidId);
            helper.assertFalse(block.defaultBlockState().isSolid(), nonSolidId + " should remain non-solid");
        }
        // Verify refused non-signal GT EntityBlocks are no longer forced to isSignalSource() == true
        Block refusedBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "ender_garbage_dump"));
        helper.assertTrue(refusedBlock != Blocks.AIR, "missing refused fixture ender_garbage_dump");
        helper.assertFalse(
                refusedBlock.defaultBlockState().isSignalSource(),
                "ender_garbage_dump must not report isSignalSource() without cover support");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void coverHostCollisionSupportSignalAndWalkWorkWithoutGlobalMixins(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipePos = place(helper, 1, 1, "item_pipe_medium_brass");
        var pipeState = level.getBlockState(pipePos);
        var pipe = (gregtech.content.transport.pipe.item.ItemPipeBlockEntity) level.getBlockEntity(pipePos);
        helper.assertTrue(pipe != null, "missing pipe block entity");

        helper.assertFalse(
                pipeState.isFaceSturdy(level, pipePos, Direction.UP),
                "bare item pipe top face should not be sturdy");
        double bareMaxY = pipeState.getCollisionShape(level, pipePos).max(Direction.Axis.Y);
        helper.assertTrue(bareMaxY < 1.0D, "bare item pipe collision should stay below y=1, got " + bareMaxY);

        helper.assertTrue(
                pipe.attachCover(Direction.UP, new ItemStack(item("shutter_cover"))),
                "attaching shutter cover to pipe top failed");
        helper.assertTrue(
                pipeState.getCollisionShape(level, pipePos).max(Direction.Axis.Y) == 1.0D,
                "2-arg getCollisionShape must include attached cover without CoverCollisionMixin");
        helper.assertTrue(
                pipeState.isFaceSturdy(level, pipePos, Direction.UP),
                "isFaceSturdy must return true on solid-covered pipe face without CoverCollisionMixin");

        // Redstone signal via PanelCover on non-BasicMachine cover host
        var boilerPos = place(helper, 3, 2, "steam_boiler_bronze");
        var boilerState = level.getBlockState(boilerPos);
        var boiler = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        helper.assertTrue(boiler != null, "missing boiler block entity");
        helper.assertTrue(boilerState.isSignalSource(), "cover host must report isSignalSource");
        level.setBlockAndUpdate(boilerPos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.assertTrue(
                boiler.attachCover(Direction.SOUTH, new ItemStack(item("redstone_conductor_cover_accept"))),
                "attaching redstone accept cover failed");
        helper.assertTrue(
                boiler.attachCover(Direction.NORTH, new ItemStack(item("redstone_conductor_cover_emit"))),
                "attaching redstone emit cover failed");
        boiler.panels().afterTick();
        helper.assertTrue(
                boilerState.getSignal(level, boilerPos, Direction.SOUTH) == 15,
                "weak redstone signal from cover failed without CoverSignalMixin");

        // Asphalt cover walk boost via Block.stepOn without CoverWalkMixin
        var asphaltPos = place(helper, 5, 2, "steam_boiler_bronze");
        var asphaltState = level.getBlockState(asphaltPos);
        var asphaltBoiler =
                (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(asphaltPos);
        helper.assertTrue(asphaltBoiler != null, "missing asphalt boiler");
        helper.assertTrue(
                asphaltBoiler.attachCover(Direction.UP, new ItemStack(item("panel_asphalt"))),
                "attaching asphalt panel failed");
        var walker = mockPlayer(helper);
        walker.setOnGround(true);
        walker.setDeltaMovement(0.1D, 0.0D, 0.0D);
        asphaltState.getBlock().stepOn(level, asphaltPos, asphaltState, walker);
        helper.assertTrue(
                walker.getDeltaMovement().x > 0.1D,
                "asphalt cover walk boost failed without CoverWalkMixin, dx=" + walker.getDeltaMovement().x);

        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void bottleCrateAndCantileverScaffoldKeepWrenchFullSelection(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = mockPlayer(helper);
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);

        // 1. gt6ce:bottle_crate (default outline 0..6/16, collision 0..10/16)
        var cratePos = place(helper, 1, 1, "bottle_crate");
        var crateState = level.getBlockState(cratePos);
        var crateFrom = new Vec3(cratePos.getX() - 0.5D, cratePos.getY() + 0.5D, cratePos.getZ() + 0.5D);
        var crateTo = new Vec3(cratePos.getX() + 1.5D, cratePos.getY() + 0.5D, cratePos.getZ() + 0.5D);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var bareCrateHit = level.clip(new net.minecraft.world.level.ClipContext(
                crateFrom,
                crateTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                bareCrateHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS,
                "bare-hand mid-height ray must miss bottle_crate default outline");

        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var wrenchCrateHit = level.clip(new net.minecraft.world.level.ClipContext(
                crateFrom,
                crateTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                wrenchCrateHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                        && wrenchCrateHit.getBlockPos().equals(cratePos),
                "wrench mid-height ray must hit bottle_crate full selection");
        helper.assertTrue(
                crateState
                                .getCollisionShape(
                                        level,
                                        cratePos,
                                        net.minecraft.world.phys.shapes.CollisionContext.of(player))
                                .max(Direction.Axis.Y)
                        == 10.0D / 16.0D,
                "bottle_crate physical collision must remain 10/16 high while holding wrench");

        // 2. gt6ce:scaffold_lead[design=0] (cantilever ledge outline 10..16/16, collision 14..16/16)
        var scaffoldPos = helper.absolutePos(new BlockPos(3, 1, 1));
        Block scaffoldBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "scaffold_lead"));
        helper.assertTrue(
                scaffoldBlock instanceof gregtech.content.block.tool.ScaffoldBlock,
                "missing scaffold_lead fixture");
        var scaffoldState = scaffoldBlock
                .defaultBlockState()
                .setValue(gregtech.content.block.tool.ScaffoldBlock.DESIGN, 0);
        level.setBlockAndUpdate(scaffoldPos, scaffoldState);
        var scaffoldFrom = new Vec3(scaffoldPos.getX() - 0.5D, scaffoldPos.getY() + 0.5D, scaffoldPos.getZ() + 0.5D);
        var scaffoldTo = new Vec3(scaffoldPos.getX() + 1.5D, scaffoldPos.getY() + 0.5D, scaffoldPos.getZ() + 0.5D);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var bareScaffoldHit = level.clip(new net.minecraft.world.level.ClipContext(
                scaffoldFrom,
                scaffoldTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                bareScaffoldHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS,
                "bare-hand mid-height ray must miss cantilever scaffold default outline");

        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var wrenchScaffoldHit = level.clip(new net.minecraft.world.level.ClipContext(
                scaffoldFrom,
                scaffoldTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                wrenchScaffoldHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                        && wrenchScaffoldHit.getBlockPos().equals(scaffoldPos),
                "wrench mid-height ray must hit cantilever scaffold full selection");
        var scaffoldCollision = scaffoldState.getCollisionShape(
                level, scaffoldPos, net.minecraft.world.phys.shapes.CollisionContext.of(player));
        helper.assertTrue(
                scaffoldCollision.min(Direction.Axis.Y) == 14.0D / 16.0D
                        && scaffoldCollision.max(Direction.Axis.Y) == 1.0D,
                "cantilever scaffold physical collision must remain 14..16/16 while holding wrench");

        helper.succeed();
    }

    // ── Mass storage, barrels, canisters & disallowed host admission ────────────

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageFrontCoversHideDisplayAndBlockPanelClicks(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = new ItemStack(item("shutter_cover"));
        var itemFilter = new ItemStack(item("item_filter"));
        var decorative = new ItemStack(item("crafting_table_cover"));
        var itemBarrelBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.inventory.ItemBarrelBlock)
                .findFirst()
                .orElseThrow();
        var massStorageBlocks = List.of(
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel")),
                BuiltInRegistries.BLOCK.get(
                        ResourceLocation.fromNamespaceAndPath("gt6ce", "logistics_mass_storage_steel")),
                itemBarrelBlock);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var interactPlayer = mockPlayer(helper);
        for (var block : massStorageBlocks) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertTrue(
                    be instanceof gregtech.content.blockentity.inventory.MassStorageBlockEntity store
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.NORTH, itemFilter)
                            && store.attachCover(Direction.UP, shutter.copy())
                            && store.attachCover(Direction.NORTH, itemFilter.copy()),
                    block + " must accept functional covers");
            var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) be;
            var front = store.getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            // Non-opaque cover on front: face remains visible, but front panel click is blocked.
            helper.assertTrue(
                    front == Direction.NORTH && store.hasCoverOn(front) && store.isFaceVisible(),
                    block + " non-opaque front cover must keep face visible and mark front covered");
            var centerFront = new BlockHitResult(
                    new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ()), front, pos, false);
            interactPlayer.setShiftKeyDown(false);
            interactPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 4));
            var coveredUse = ((gregtech.content.block.inventory.MassStorageBlock) block)
                    .useBlock(store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
            helper.assertTrue(
                    coveredUse == net.minecraft.world.InteractionResult.PASS && store.stored() == 0,
                    block + " must ignore front deposit while front face is covered");

            // Opaque cover on front: hides front display and still blocks front panel click.
            store.removeCover(front);
            helper.assertTrue(
                    !store.hasCoverOn(front) && store.isFaceVisible() && store.attachCover(front, decorative.copy()),
                    block + " must accept opaque cover on front");
            helper.assertFalse(
                    store.isFaceVisible(),
                    block + " opaque front cover must hide front item/numeral display");

            // Removing front cover restores visibility and front panel deposit.
            store.removeCover(front);
            helper.assertTrue(
                    !store.hasCoverOn(front) && store.isFaceVisible(),
                    block + " removing front cover must restore front visibility");
            var uncoveredUse = ((gregtech.content.block.inventory.MassStorageBlock) block)
                    .useBlock(store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
            helper.assertTrue(
                    uncoveredUse.consumesAction() && store.stored() == 4,
                    block + " must accept front deposit once front cover is removed");

            // Logistics cover on front of LogisticsMassStorageBlockEntity also blocks front panel click.
            if (store instanceof gregtech.content.logistics.LogisticsCoverHost logistics) {
                var bus = new ItemStack(item("generic_logistics_storage_bus"));
                helper.assertTrue(
                        logistics.logisticsCovers().attach(front, bus)
                                && store.hasCoverOn(front)
                                && store.isFaceVisible(),
                        block + " logistics front cover must mark front covered without hiding display");
                interactPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
                var busBlocked = ((gregtech.content.block.inventory.MassStorageBlock) block)
                        .useBlock(
                                store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
                helper.assertTrue(
                        busBlocked == net.minecraft.world.InteractionResult.PASS && store.stored() == 4,
                        block + " must ignore front deposit while logistics cover occupies front face");
                logistics.logisticsCovers().remove(front);
            }
            store.removeCover(Direction.UP);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageAutomaticOutputRespectsBottomCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var storagePos = helper.absolutePos(new BlockPos(2, 2, 2));
        var belowPos = storagePos.below();
        var storageBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel"));
        level.setBlockAndUpdate(belowPos, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(storagePos, storageBlock.defaultBlockState());
        var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) level.getBlockEntity(storagePos);
        var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(belowPos);
        helper.assertTrue(store != null && barrel != null, "missing mass storage or vanilla barrel fixture");

        helper.assertTrue(store.insert(new ItemStack(Items.IRON_INGOT, 4)) == 4, "failed to load iron ingots");
        store.toggleAutoOutput();
        var closedShutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(closedShutter, INVERTED_KEY, true);
        helper.assertTrue(
                store.attachCover(Direction.DOWN, closedShutter) && store.isCoverShuttered(Direction.DOWN),
                "closed shutter must seal bottom face of mass storage");
        var bottomCap = gregtech.bridge.capability.BlockCapabilities.itemHandler(level, storagePos, Direction.DOWN);
        helper.assertTrue(
                bottomCap != null && bottomCap.extractItem(0, 4, true).isEmpty(),
                "closed bottom shutter must block simulated bottom capability extraction");

        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 4 && barrel.getItem(0).isEmpty(),
                "closed bottom shutter must block automatic output into container below");

        // Opening the shutter restores automatic output into the barrel below.
        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && !store.isCoverShuttered(Direction.DOWN),
                "configuring shutter should open bottom face");
        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 0 && barrel.getItem(0).is(Items.IRON_INGOT) && barrel.getItem(0).getCount() == 4,
                "opening bottom shutter must restore automatic output into container below");

        // Verify the drop-into-air ejection path also honors a closed bottom shutter.
        level.removeBlock(belowPos, false);
        var dropBox = new AABB(belowPos).inflate(1.0);
        level.getEntitiesOfClass(ItemEntity.class, dropBox).forEach(ItemEntity::discard);
        helper.assertTrue(store.insert(new ItemStack(Items.IRON_INGOT, 3)) == 3, "failed to reload iron ingots");
        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && store.isCoverShuttered(Direction.DOWN),
                "re-closing shutter must seal bottom face before air ejection");
        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 3
                        && level.getEntitiesOfClass(ItemEntity.class, dropBox, e -> e.getItem().is(Items.IRON_INGOT))
                                .isEmpty(),
                "closed bottom shutter must block air ejection below");

        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && !store.isCoverShuttered(Direction.DOWN),
                "re-opening shutter must allow air ejection");
        store.tickAutomaticOutput();
        var dropped = level.getEntitiesOfClass(ItemEntity.class, dropBox, e -> e.getItem().is(Items.IRON_INGOT));
        helper.assertTrue(
                store.stored() == 0 && dropped.size() == 1 && dropped.get(0).getItem().getCount() == 3,
                "opening bottom shutter must restore air ejection below");
        dropped.forEach(ItemEntity::discard);
        store.removeCover(Direction.DOWN);
        level.removeBlock(storagePos, false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageToolsBypassItemFilterWithoutOverwritingSample(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = (gregtech.content.block.inventory.MassStorageBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(store != null, "missing mass storage fixture");
        var front = store.getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
        var filter = new ItemStack(item("item_filter"));
        helper.assertTrue(store.attachCover(front, filter), "failed to attach front item filter");

        var player = mockPlayer(helper);
        player.setShiftKeyDown(false);
        var frontHit = new BlockHitResult(
                new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ()), front, pos, false);

        // Set iron ingot as filter sample via the real RightClickBlock cover event path.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
        var sampleEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(sampleEvent));
        helper.assertTrue(
                sampleEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "iron ingot click must configure front item filter sample");

        // Monkey wrench must not overwrite filter sample and must reach host mode toggle.
        var monkeyWrench = GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH);
        player.setItemInHand(InteractionHand.MAIN_HAND, monkeyWrench);
        var monkeyEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(monkeyEvent));
        helper.assertTrue(
                !monkeyEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "monkey wrench must bypass item filter without overwriting its iron ingot sample");
        var monkeyUse = block.useBlock(store.getBlockState(), level, pos, player, InteractionHand.MAIN_HAND, frontHit);
        helper.assertTrue(
                monkeyUse.consumesAction() && store.autoOutput(),
                "monkey wrench must still toggle mass storage auto-output");

        // Wire cutter must not overwrite filter sample and must reach host overflow toggle.
        var wireCutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        player.setItemInHand(InteractionHand.MAIN_HAND, wireCutter);
        var cutterEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(cutterEvent));
        helper.assertTrue(
                !cutterEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "wire cutter must bypass item filter without overwriting its iron ingot sample");
        var cutterUse = block.useBlock(store.getBlockState(), level, pos, player, InteractionHand.MAIN_HAND, frontHit);
        helper.assertTrue(
                cutterUse.consumesAction() && store.emitsOverflow(),
                "wire cutter must still toggle mass storage overflow");

        // Screwdriver keeps cover configuration priority (toggles filter invert instead of host filter-reset).
        boolean wasInverted = inverted(store.getCover(front));
        var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        player.setItemInHand(InteractionHand.MAIN_HAND, screwdriver);
        var screwEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(screwEvent));
        helper.assertTrue(
                screwEvent.isCanceled()
                        && inverted(store.getCover(front)) != wasInverted
                        && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT)
                        && !store.resetsFilter(),
                "screwdriver must still prioritize toggling filter mode over host filter-reset");

        store.removeCover(front);
        level.removeBlock(pos, false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void fluidBarrelsAndCanistersAcceptOnlyDecorativeCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var shutter = new ItemStack(item("shutter_cover"));
        var fluidFilter = new ItemStack(item("fluid_filter"));
        var crafting = new ItemStack(item("crafting_table_cover"));
        var blank = new ItemStack(item("blank_cover"));
        var warning = new ItemStack(item("warning_cover"));
        helper.assertTrue(
                gregtech.content.cover.CoverAdmission.isDecorative(crafting)
                        && gregtech.content.cover.CoverAdmission.isDecorative(blank)
                        && gregtech.content.cover.CoverAdmission.isDecorative(warning)
                        && !gregtech.content.cover.CoverAdmission.isDecorative(shutter),
                "decorative cover classification mismatch");

        var plasticCanisterBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.TankBlock tank
                        && tank.spec().type() == gregtech.engine.machine.TankSpec.TankType.PLASTIC_CANISTER)
                .findFirst()
                .orElseThrow();
        for (var block : List.of(
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel")),
                plasticCanisterBlock)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertTrue(
                    be instanceof PanelCoverHost host
                            && !gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && !gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, fluidFilter)
                            && !CoverPlacement.canPlace(level, pos, Direction.UP, shutter)
                            && !host.attachCover(Direction.UP, shutter.copy()),
                    block + " must refuse functional covers");
            var host = (PanelCoverHost) be;
            for (var decorative : List.of(crafting, blank, warning)) {
                helper.assertTrue(
                        gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, decorative)
                                && CoverPlacement.canPlace(level, pos, Direction.UP, decorative)
                                && host.attachCover(Direction.UP, decorative.copy()),
                        block + " must preview and attach decorative cover " + decorative);
                host.removeCover(Direction.UP);
            }
            level.removeBlock(pos, false);
        }
        for (var path : List.of("drum_steel", "logistics_tank")) {
            var tankPos = place(helper, 2, 2, path);
            var be = level.getBlockEntity(tankPos);
            helper.assertTrue(
                    be instanceof PanelCoverHost host
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.NORTH, blank)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.SOUTH, warning)
                            && host.attachCover(Direction.UP, shutter.copy())
                            && host.attachCover(Direction.NORTH, blank.copy())
                            && host.attachCover(Direction.SOUTH, warning.copy()),
                    path + " must accept both functional and decorative covers");
            var host = (PanelCoverHost) be;
            host.removeCover(Direction.UP);
            host.removeCover(Direction.NORTH);
            host.removeCover(Direction.SOUTH);
            level.removeBlock(tankPos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void disallowedHostsRefuseCoversAndKeepDynamicShapeAndLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var shutter = new ItemStack(item("shutter_cover"));
        var decorative = new ItemStack(item("crafting_table_cover"));
        var chestBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "chest_steel"));
        var zpmBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.energy.ZpmModuleBlock)
                .findFirst()
                .orElseThrow();
        var portalBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.misc.DungeonPortalBlock)
                .findFirst()
                .orElseThrow();
        var disallowedBlocks = List.of(
                chestBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.inventory.LootChestBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.energy.ChemicalBatteryBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.energy.PowerCellBlock)
                        .findFirst()
                        .orElseThrow(),
                zpmBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.FluidSpringBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.RockBlock)
                        .findFirst()
                        .orElseThrow(),
                gregtech.content.registry.GTSandwich.SANDWICH_BLOCK.get(),
                portalBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.misc.PileBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "bathing_pot_wood")));
        for (var block : disallowedBlocks) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertFalse(
                    block instanceof gregtech.content.cover.CoverHostBlock,
                    block + " must not implement CoverHostBlock");
            helper.assertTrue(be != null, block + " must create its BlockEntity");
            if (!(be instanceof gregtech.content.blockentity.machine.MachineBlockEntity)) {
                helper.assertFalse(be instanceof PanelCoverHost, block + " BE must not implement PanelCoverHost");
            }
            helper.assertFalse(
                    gregtech.content.cover.CoverAdmission.allowAnyCover(be)
                            || CoverPlacement.canPlace(level, pos, Direction.UP, shutter)
                            || CoverPlacement.canPlace(level, pos, Direction.UP, decorative),
                    block + " must refuse all covers");
            level.removeBlock(pos, false);
        }

        // Signal-emitting non-cover blocks retain isSignalSource() after leaving CoveredBlock.
        var sandwichBlock = gregtech.content.registry.GTSandwich.SANDWICH_BLOCK.get();
        helper.assertTrue(
                sandwichBlock.defaultBlockState().isSignalSource()
                        && portalBlock.defaultBlockState().isSignalSource(),
                "SandwichBlock and DungeonPortalBlock must remain redstone signal sources");

        // SandwichBlock retains dynamicShape() so 2-arg and 3-arg collision queries match live entity height.
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, sandwichBlock.defaultBlockState());
        var sandwichState = level.getBlockState(pos);
        var sandwich = (gregtech.content.blockentity.misc.SandwichBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(sandwich != null, "missing sandwich fixture");
        double defaultHeight = sandwich.sizePixels() / 16.0;
        helper.assertTrue(
                sandwichState.getCollisionShape(level, pos).max(Direction.Axis.Y) == defaultHeight
                        && sandwichState
                                        .getCollisionShape(
                                                level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                                        .max(Direction.Axis.Y)
                                == defaultHeight,
                "default sandwich 2-arg and 3-arg collision shapes must both match entity height");
        sandwich.seedBase(new ItemStack(item("toast")));
        double toastHeight = sandwich.sizePixels() / 16.0;
        helper.assertTrue(
                toastHeight < defaultHeight
                        && sandwichState.getCollisionShape(level, pos).max(Direction.Axis.Y) == toastHeight
                        && sandwichState
                                        .getCollisionShape(
                                                level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                                        .max(Direction.Axis.Y)
                                == toastHeight,
                "single-toast sandwich 2-arg and 3-arg collision shapes must both match updated entity height");
        level.removeBlock(pos, false);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5)).forEach(ItemEntity::discard);

        // Decoupled blocks still settle native loot and preserve portable device payloads (MetalChest, ZpmModule).
        level.setBlockAndUpdate(pos, zpmBlock.defaultBlockState());
        var zpmBe = (gregtech.content.blockentity.energy.ZpmModuleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(zpmBe != null, "missing zpm fixture");
        zpmBe.initializeDungeonEnergy(true);
        var zpmDrops = net.minecraft.world.level.block.Block.getDrops(
                level.getBlockState(pos), level, pos, zpmBe);
        helper.assertTrue(
                zpmDrops.size() == 1
                        && zpmDrops.get(0).is(zpmBlock.asItem())
                        && zpmBe.energy() > 0
                        && gregtech.content.energy.ZpmEnergy.stored(zpmDrops.get(0)) == zpmBe.energy(),
                "ZpmModuleBlock getDrops must preserve stored energy via native loot table: " + zpmDrops);
        level.removeBlock(pos, false);

        level.setBlockAndUpdate(pos, chestBlock.defaultBlockState());
        var chestDrops = net.minecraft.world.level.block.Block.getDrops(
                level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
        helper.assertTrue(
                chestDrops.size() == 1 && chestDrops.get(0).is(chestBlock.asItem()),
                "MetalChestBlock getDrops must settle shell via native loot table: " + chestDrops);
        level.removeBlock(pos, false);

        // Harvesting a PileBlock defers onRemove's fallback spill so playerDestroy rolls the loot table once.
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var platePile = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "plate_pile"));
            level.setBlockAndUpdate(pos, platePile.defaultBlockState());
            var pileBe = (gregtech.content.blockentity.misc.PileBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(
                    pileBe != null && pileBe.add(new ItemStack(item("plate_iron"), 4)) == 4,
                    "failed to seed plate_pile");
            var pileState = level.getBlockState(pos);
            var box = new AABB(pos).inflate(1.5);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            helper.assertTrue(
                    pileState.onDestroyedByPlayer(level, pos, survival, true, level.getFluidState(pos)),
                    "survival break of plate_pile must succeed");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, box).isEmpty() && !pileBe.isEmpty(),
                    "harvesting break of plate_pile must defer spill from onRemove to getDrops");
            platePile.playerDestroy(level, survival, pos, pileState, pileBe, ItemStack.EMPTY);
            var pileDrops = level.getEntitiesOfClass(
                    ItemEntity.class, box, e -> e.getItem().is(item("plate_iron")));
            helper.assertTrue(
                    pileDrops.size() == 1 && pileDrops.get(0).getItem().getCount() == 4,
                    "playerDestroy must drop pile contents through loot table once: " + pileDrops);
            pileDrops.forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void pileBlockSneakingStillRoutesAllowBlockUse(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var platePile = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "plate_pile"));
        level.setBlockAndUpdate(pos, platePile.defaultBlockState());
        var pile = (gregtech.content.blockentity.misc.PileBlockEntity) level.getBlockEntity(pos);
        var plateItem = new ItemStack(item("plate_iron"));
        helper.assertTrue(pile != null && pile.canAccept(plateItem), "empty plate pile must accept plate_iron");
        var player = mockPlayer(helper);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, plateItem.copy());
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        var baseContext = EventBusBridge.rightClickBlock(event);
        var allowed = new boolean[] {false};
        ComponentCoverEvents.use(new gregtech.platform.BlockRightClickContext() {
            @Override
            public net.minecraft.world.level.Level level() {
                return baseContext.level();
            }

            @Override
            public net.minecraft.world.entity.player.Player player() {
                return baseContext.player();
            }

            @Override
            public InteractionHand hand() {
                return baseContext.hand();
            }

            @Override
            public BlockPos pos() {
                return baseContext.pos();
            }

            @Override
            public BlockHitResult hitVec() {
                return baseContext.hitVec();
            }

            @Override
            public ItemStack itemStack() {
                return baseContext.itemStack();
            }

            @Override
            public boolean isCanceled() {
                return baseContext.isCanceled();
            }

            @Override
            public void cancel(net.minecraft.world.InteractionResult result) {
                baseContext.cancel(result);
            }

            @Override
            public boolean isBlockUseDenied() {
                return baseContext.isBlockUseDenied();
            }

            @Override
            public void allowBlockUse() {
                allowed[0] = true;
                baseContext.allowBlockUse();
            }

            @Override
            public void denyBlockUse() {
                baseContext.denyBlockUse();
            }

            @Override
            public void denyItemUse() {
                baseContext.denyItemUse();
            }
        });
        helper.assertTrue(
                !event.isCanceled() && allowed[0],
                "sneaking right-click on PileBlockEntity must still call allowBlockUse()");
        level.removeBlock(pos, false);
        helper.succeed();
    }
}

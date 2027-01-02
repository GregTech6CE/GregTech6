package gregtech.gametest;

import static gregtech.gametest.FilterCoverTestSupport.item;
import static gregtech.gametest.FilterCoverTestSupport.northHit;
import static gregtech.gametest.FilterCoverTestSupport.place;

import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.data.GregTechTags;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolClickTests {
    private ToolClickTests() {}

    @GameTest(template = "test_empty")
    public static void filteredBusYieldsToOffhandCutter(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        var face = Direction.NORTH;
        helper.assertTrue(covers.attach(face, new ItemStack(item("filtered_logistics_import_bus_item"))), "bus");
        var hit = northHit(pos, .5, .5);
        var breaks = new ArrayList<EquipmentSlot>();
        var player = TestGameCompat.serverPlayer(level, "bus-cutter", GameType.SURVIVAL, null, breaks::add);
        try {
            var cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
            player.setItemInHand(InteractionHand.OFF_HAND, cutter);
            var bus = covers.get(face);
            int wear = cutter.getDamageValue();
            var preview = CoverPlacement.preview(player, hit);
            helper.assertTrue(preview.hand() == InteractionHand.OFF_HAND && preview.coverGrid()
                            && CoverPlacement.validSelection(player, hit, preview)
                            && CoverPlacement.quotaFaces(level, pos) == 1 << face.ordinal(),
                    "north center offers the off-hand quota action");
            var main = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(main == InteractionResult.PASS && LogisticsCoverInteraction.targetStackSize(bus) == 0
                            && LogisticsCoverInteraction.itemFilter(bus, level.registryAccess()).isEmpty()
                            && cutter.getDamageValue() == wear, "neither preview nor the empty main hand acts");
            boolean direct = TestGameCompat.useItemOn(level.getBlockState(pos), cutter, level, player,
                    InteractionHand.OFF_HAND, hit);
            helper.assertTrue(direct && LogisticsCoverInteraction.targetStackSize(bus) == 1
                    && cutter.getDamageValue() == wear + 1, "direct offhand changes quota and pays once");
            helper.assertTrue(click(player, hit) == InteractionHand.OFF_HAND
                            && LogisticsCoverInteraction.targetStackSize(bus) == 2 && cutter.getDamageValue() == wear + 2,
                    "a full click must reach the second hand exactly once");
            cutter.setDamageValue(cutter.getMaxDamage() - 1);
            helper.assertTrue(click(player, hit) == InteractionHand.OFF_HAND && player.getOffhandItem().isEmpty()
                            && breaks.equals(List.of(EquipmentSlot.OFFHAND))
                            && LogisticsCoverInteraction.targetStackSize(bus) == 3 && !wire.canLogistics(face),
                    "last point pays for one quota change and broadcasts only OFFHAND: " + breaks);
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void samplesAndReservedCellsPrecedePocketConnections(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        var hit = northHit(pos, .5, .5);
        var player = TestGameCompat.serverPlayer(level, "bus-sample", GameType.SURVIVAL);
        try {
            var cutter = GTToolHelper.displayTool(GTToolType.POCKET_WIRE_CUTTER);
            player.setItemInHand(InteractionHand.OFF_HAND, cutter);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
            helper.assertTrue(covers.attach(Direction.NORTH, new ItemStack(item("filtered_logistics_import_bus_item")))
                            && covers.attach(Direction.WEST, new ItemStack(item("filtered_logistics_import_bus_fluid"))),
                    "item and fluid bus fixture");
            var bus = covers.get(Direction.NORTH);
            int wear = cutter.getDamageValue();
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(CoverPlacement.preview(player, hit).hand() == InteractionHand.MAIN_HAND
                                && click(player, hit) == InteractionHand.MAIN_HAND
                                && LogisticsCoverInteraction.itemFilter(bus, level.registryAccess()).is(Items.IRON_INGOT)
                                && player.getMainHandItem().getCount() == 2 && cutter.getDamageValue() == wear
                                && LogisticsCoverInteraction.targetStackSize(bus) == 0,
                        "a valid sample owns both initial and repeated clicks");
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var west = northHit(pos, .125, .5);
            helper.assertTrue(!CoverPlacement.validSelection(player, west, CoverPlacement.preview(player, west))
                            && click(player, west) == InteractionHand.OFF_HAND
                            && !wire.canLogistics(Direction.WEST) && cutter.getDamageValue() == wear,
                    "fluid bus vetoes the cutter without charging it");
            var east = northHit(pos, .875, .5);
            helper.assertTrue(CoverPlacement.validSelection(player, east, CoverPlacement.preview(player, east))
                            && click(player, east) == InteractionHand.OFF_HAND
                            && wire.canLogistics(Direction.EAST) && cutter.getDamageValue() == wear + 1,
                    "an uncovered cell still belongs to the wire");
            helper.assertTrue(click(player, hit) == InteractionHand.OFF_HAND
                            && LogisticsCoverInteraction.targetStackSize(bus) == 1 && cutter.getDamageValue() == wear + 2,
                    "pocket cutter uses its active identity");
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.WIRE_CUTTER));
            helper.assertTrue(CoverPlacement.preview(player, hit).hand() == InteractionHand.MAIN_HAND
                            && click(player, hit) == InteractionHand.MAIN_HAND
                            && LogisticsCoverInteraction.targetStackSize(bus) == 2
                            && player.getMainHandItem().getDamageValue() == 1 && cutter.getDamageValue() == wear + 2,
                    "the main cutter pays instead when both hands can act");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void invalidFluidSamplesYieldButRepeatedBucketsDoNot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "logistics_wire");
        var covers = ((LogisticsWireBlockEntity) level.getBlockEntity(pos)).logisticsCovers();
        var face = Direction.NORTH;
        helper.assertTrue(covers.attach(face, new ItemStack(item("filtered_logistics_import_bus_fluid"))), "fluid bus");
        var bus = covers.get(face);
        var hit = northHit(pos, .5, .5);
        var player = TestGameCompat.serverPlayer(level, "fluid-sample", GameType.SURVIVAL);
        try {
            var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
            player.setItemInHand(InteractionHand.OFF_HAND, screwdriver);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(click(player, hit) == InteractionHand.MAIN_HAND
                                && player.getMainHandItem().is(Items.WATER_BUCKET)
                                && LogisticsCoverInteraction.fluidFilter(bus, level.registryAccess()).fluid()
                                        == net.minecraft.world.level.material.Fluids.WATER
                                && LogisticsCoverInteraction.value(bus) == 0, "repeat sample is not a bucket pour");
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
            var preview = CoverPlacement.preview(player, hit);
            helper.assertTrue(preview.hand() == InteractionHand.OFF_HAND && CoverPlacement.validSelection(player, hit, preview)
                            && click(player, hit) == InteractionHand.OFF_HAND && screwdriver.getDamageValue() == 1
                            && LogisticsCoverInteraction.value(bus) == 1, "a non-fluid cannot claim the filter");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void offhandCoverChecksPowerAndHostPriority(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "drum_steel");
        var host = (PanelCoverHost) level.getBlockEntity(pos);
        var hit = northHit(pos, .125, .5);
        var breaks = new ArrayList<EquipmentSlot>();
        var player = TestGameCompat.serverPlayer(level, "pump-offhand", GameType.SURVIVAL, null, breaks::add);
        var electric = GTElectricItems.ELECTRIC_SCREWDRIVER.get();
        var battery = ElectricToolAssembly.SCREWDRIVER.defaultBattery();
        try {
            helper.assertTrue(host.attachCover(Direction.WEST, new ItemStack(item("compact_electric_pump_lv"))), "pump");
            var pump = host.getCover(Direction.WEST);
            var charged = electric.assembledCharged(Materials.Bronze, battery);
            long energy = electric.getEnergyStored(charged, GregTechTags.Energy.EU);
            player.setItemInHand(InteractionHand.OFF_HAND, charged);
            var preview = CoverPlacement.preview(player, hit);
            helper.assertTrue(preview.hand() == InteractionHand.OFF_HAND && CoverPlacement.validSelection(player, hit, preview),
                    "charged screwdriver can adjust the side pump");
            player.getAbilities().mayBuild = false;
            helper.assertTrue(!CoverPlacement.validSelection(player, hit, preview)
                            && player.gameMode.useItemOn(player, level, charged, InteractionHand.OFF_HAND, hit)
                                    == InteractionResult.FAIL
                            && ComponentCoverRuntime.visual(pump) == 0
                            && electric.getEnergyStored(charged, GregTechTags.Energy.EU) == energy,
                    "permission is checked again, not cached in the preview");
            player.getAbilities().mayBuild = true;
            helper.assertTrue(click(player, hit) == InteractionHand.OFF_HAND && ComponentCoverRuntime.visual(pump) == 1
                            && electric.getEnergyStored(charged, GregTechTags.Energy.EU) == energy - 1000,
                    "only the offhand electric tool pays the ten-point pump cost");
            player.setItemInHand(InteractionHand.OFF_HAND, electric.assembled(Materials.Bronze, battery, 0L));
            helper.assertTrue(!CoverPlacement.preview(player, hit).coverGrid() && click(player, hit) == null
                            && ComponentCoverRuntime.visual(pump) == 1, "empty battery cannot adjust or claim the pump");

            var crowbar = GTToolHelper.displayTool(GTToolType.CROWBAR);
            player.setItemInHand(InteractionHand.OFF_HAND, crowbar);
            var center = northHit(pos, .5, .5);
            helper.assertTrue(!CoverPlacement.validSelection(player, center, CoverPlacement.preview(player, center))
                            && CoverPlacement.validSelection(player, hit, CoverPlacement.preview(player, hit))
                            && click(player, hit) == InteractionHand.OFF_HAND && host.getCover(Direction.WEST).isEmpty()
                            && crowbar.getDamageValue() == 1, "only the occupied cell offers removal");

            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
            wrench.setDamageValue(wrench.getMaxDamage() - 1);
            player.setItemInHand(InteractionHand.OFF_HAND, wrench);
            helper.assertTrue(click(player, center) == InteractionHand.OFF_HAND && player.getOffhandItem().isEmpty()
                            && breaks.equals(List.of(EquipmentSlot.OFFHAND)),
                    "the tank's stack-only tool callback broadcasts the actual hand");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void emptyHandMenuAndPocketAdjustmentKeepTheirGestures(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "pocket-hopper", GameType.SURVIVAL);
        try {
            var hopperPos = place(helper, 4, 2, "hopper_bronze");
            var hopper = (PanelCoverHost) level.getBlockEntity(hopperPos);
            helper.assertTrue(hopper.attachCover(Direction.UP, new ItemStack(item("shutter_cover"))), "top shutter");
            var hopperHit = northHit(hopperPos, .5, .875);
            var pocket = GTToolHelper.displayTool(GTToolType.POCKET_SCREWDRIVER);
            player.setItemInHand(InteractionHand.OFF_HAND, pocket);
            helper.assertTrue(CoverPlacement.preview(player, hopperHit).hand() == InteractionHand.MAIN_HAND
                            && click(player, hopperHit) == InteractionHand.MAIN_HAND
                            && player.containerMenu != player.inventoryMenu && pocket.getDamageValue() == 0,
                    "empty-hand hopper menu has priority over the offhand grid");
            player.closeContainer();
            player.setShiftKeyDown(true);
            helper.assertTrue(CoverPlacement.preview(player, hopperHit).hand() == InteractionHand.OFF_HAND
                            && click(player, hopperHit) == InteractionHand.OFF_HAND && pocket.getDamageValue() == 1
                            && FilterCoverTestSupport.inverted(hopper.getCover(Direction.UP)),
                    "when secondary use skips the menu the shutter owns the pocket screwdriver");
            var east = northHit(hopperPos, .875, .5);
            helper.assertTrue(CoverPlacement.validSelection(player, east, CoverPlacement.preview(player, east))
                            && click(player, east) == InteractionHand.OFF_HAND
                            && player.getOffhandItem() == pocket && pocket.getDamageValue() == 2,
                    "empty cell reaches the hopper adjustment, not a pocket mode switch");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void crowbarOnlyRemovesACoverOnAnOccupiedCell(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "battery_box_lv");
        var box = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        var battery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        helper.assertTrue(box.installBattery(new ItemStack(battery)), "battery installed");
        var player = TestGameCompat.serverPlayer(level, "box-crowbar", GameType.SURVIVAL);
        try {
            var tool = GTToolHelper.displayTool(GTToolType.CROWBAR);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            helper.assertTrue(click(player, northHit(pos, .5, .5)) == InteractionHand.MAIN_HAND
                            && box.batteryInventory().getStackInSlot(0).isEmpty()
                            && player.getInventory().countItem(battery) == 1,
                    "a missing cover must not intercept the battery removal tool");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    /** Reproduce vanilla's hand loop around the real loader event, block use and item use paths. */
    private static InteractionHand click(ServerPlayer player, BlockHitResult hit) {
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            var result = player.gameMode.useItemOn(player, player.level(), stack, hand, hit);
            if (result.consumesAction() || result == InteractionResult.FAIL) return hand;
            if (!stack.isEmpty() && player.gameMode.useItem(player, player.level(), stack, hand).consumesAction())
                return hand;
        }
        return null;
    }
}

package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.blockentity.energy.ChemicalBatteryBlockEntity;
import gregtech.content.blockentity.energy.PowerCellBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.item.PowerCellItem;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class BlockLootModifierTests {
    private BlockLootModifierTests() {}

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void globalModifierAddsOneUnmodifiedByproduct(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = Mc.block(Mc.gregtechId("heat_exchanger_main"));
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var owner = level.getBlockEntity(pos);
        var normal = Block.getDrops(state, level, pos, owner);
        // NeoForge's built-in add_table rolls the test receiver's wooden-hoe branch.
        var modified = Block.getDrops(state, level, pos, owner, null, new ItemStack(Items.WOODEN_HOE));
        helper.assertTrue(
                normal.size() == 1
                        && modified.size() == 2
                        && modified.stream()
                                .anyMatch(drop -> drop.is(block.asItem())
                                        && BlockEntityData.readOrEmpty(drop).contains("gt.eff"))
                        && modified.stream().anyMatch(drop -> drop.is(Items.APPLE) && !BlockEntityData.has(drop)),
                "modifier result lost, repeated or contaminated with block data: " + modified);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void stackedDrumsInheritOnlyOneTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = Mc.block(Mc.gregtechId("drum_steel"));
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var tank = (TankBlockEntity) level.getBlockEntity(pos);
        var hoe = new ItemStack(Items.WOODEN_HOE);
        var bare = Block.getDrops(state, level, pos, tank, null, hoe);
        helper.assertTrue(
                bare.size() == 1 && bare.get(0).getCount() == 3, "expected one stack of three empty drums: " + bare);
        helper.assertTrue(
                tank.fill(FluidAmount.of(Fluids.WATER, 360), GTFluidHandler.FluidAction.EXECUTE) == 360, "fill drum");
        var drops = Block.getDrops(state, level, pos, tank, null, hoe);
        helper.assertTrue(
                drops.size() == 2
                        && drops.get(0).getCount() == 1
                        && BlockEntityData.readOrEmpty(drops.get(0))
                                        .getCompound("gt.tank")
                                        .getLong("Amount")
                                == 360
                        && drops.get(1).getCount() == 2
                        && !BlockEntityData.has(drops.get(1))
                        && drops.stream()
                                .allMatch(s -> s.is(block.asItem())
                                        && s.getHoverName().getString().equals("Bonus drum")),
                "stack split must preserve the loot function but only one tank: " + drops);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void modifierCannotDuplicateBatteryCharge(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var hoe = new ItemStack(Items.WOODEN_HOE);
        var battery = (ChemicalBatteryItem) Mc.item(Mc.gregtechId("battery_lead_acid_lv"));
        var cell = (PowerCellItem) Mc.item(Mc.gregtechId("power_cell_hydrogen"));
        var empty = Mc.item(Mc.gregtechId("power_cell_empty"));
        // The modifier appends one named power cell and one chemical battery in both cases.
        level.setBlockAndUpdate(pos, battery.getBlock().defaultBlockState());
        var placedBattery = (ChemicalBatteryBlockEntity) level.getBlockEntity(pos);
        placedBattery.setCharge(1024);
        var batteries = Block.getDrops(placedBattery.getBlockState(), level, pos, placedBattery, null, hoe);
        helper.assertTrue(
                batteries.size() == 3
                        && batteries.get(0).is(battery)
                        && battery.stored(batteries.get(0)) == 1024
                        && batteries.get(1).is(cell)
                        && batteries.get(2).is(battery)
                        && battery.stored(batteries.get(2)) == 0,
                "chemical battery charge repeated or by-product modified: " + batteries);
        level.setBlockAndUpdate(pos, cell.getBlock().defaultBlockState());
        var placedCell = (PowerCellBlockEntity) level.getBlockEntity(pos);
        for (long charge : new long[] {1024, 0}) {
            placedCell.setCharge(charge);
            var cells = Block.getDrops(placedCell.getBlockState(), level, pos, placedCell, null, hoe);
            helper.assertTrue(
                    cells.size() == 3
                            && (charge == 0
                                    ? cells.get(0).is(empty)
                                    : cells.get(0).is(cell) && cell.stored(cells.get(0)) == charge)
                            && cells.get(1).is(empty)
                            && cells.get(1).getHoverName().getString().equals("Bonus cell")
                            && cells.get(2).is(battery)
                            && battery.stored(cells.get(2)) == 0,
                    "power cell charge repeated or bonus lost: " + cells);
        }
        helper.succeed();
    }
}

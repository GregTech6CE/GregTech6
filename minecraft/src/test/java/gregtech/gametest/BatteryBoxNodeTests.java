package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.PowerCellItem;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.engine.inventory.NativeItemInventories;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class BatteryBoxNodeTests {
    private BatteryBoxNodeTests() {}

    @GameTest(template = "test_empty", batch = "battery_box_node")
    public static void batteryBoxSlotsAndEnergyRoundTrip(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("battery_box_lv"));
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var box = (EnergyNodeBlockEntity) level.getBlockEntity(pos);
        var automation = NativeItemInventories.at(level, pos, Direction.SOUTH);
        helper.assertTrue(automation != null && automation.getSlots() == 4, "LV box exposes four automation slots");
        var player = TestGameCompat.mockPlayer(helper);
        var menu = box.batteryMenu().createMenu(1, player.getInventory(), player);
        var battery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        var pair = new ItemStack(battery, 2);
        helper.assertTrue(automation.insertItem(2, pair, true).getCount() == 1 && !menu.getSlot(2).hasItem(),
                "simulated insertion reports room for one battery and leaves the menu slot empty");
        helper.assertTrue(automation.insertItem(2, pair, false).getCount() == 1 && menu.getSlot(2).getItem().is(battery),
                "committed automation insertion populates the same menu slot");

        EnergyNodeBlockEntity.serverTick(level, pos, state, box);
        var eu = GregTechTags.Energy.EU;
        long voltage = box.spec().inputRate();
        helper.assertTrue(box.doEnergyInjection(eu, Direction.NORTH, voltage, 1, true) == 0,
                "the output face rejects input");
        helper.assertTrue(box.doEnergyInjection(eu, Direction.SOUTH, voltage, 1, false) == 1 && box.stored() == 0,
                "simulated injection leaves the buffer empty");
        helper.assertTrue(box.doEnergyInjection(eu, Direction.SOUTH, voltage, 1, true) == 1,
                "the input face accepts a working-buffer packet");
        var charged = new ItemStack(battery);
        battery.setCharge(charged, voltage * 5);
        menu.getSlot(2).set(charged);
        helper.assertTrue(battery.stored(automation.getStackInSlot(2)) == voltage * 5,
                "automation sees the cell replaced through the menu");
        box.machineControl(null).setMode(3);
        box.machineControl(null).setEnabled(false);
        var saved = NbtCompat.saveWithoutMetadata(box, level.registryAccess());
        helper.assertTrue(saved.getLong("gt.buffer") == voltage && saved.getInt("gt.battery_mode") == 3,
                "the existing buffer and mode keys preserve the node state");

        var restoredPos = pos.east();
        level.setBlockAndUpdate(restoredPos, state);
        var restored = (EnergyNodeBlockEntity) level.getBlockEntity(restoredPos);
        NbtCompat.loadBlockEntity(restored, saved, level.registryAccess());
        var slots = restored.batteryInventory();
        helper.assertTrue(slots.getSlots() == 4 && slots.getStackInSlot(0).isEmpty()
                        && slots.getStackInSlot(1).isEmpty() && slots.getStackInSlot(3).isEmpty(),
                "loading preserves all vacant slot positions");
        helper.assertTrue(slots.getStackInSlot(2).is(battery) && slots.getStackInSlot(2).getCount() == 1
                        && restored.getEnergyStored(eu, null) == voltage * 5,
                "the charged cell returns to its original slot and supplies the capacitor readout");
        var control = restored.machineControl(null);
        helper.assertTrue(control.progress() == voltage && control.mode() == 3 && !control.enabled(),
                "loading restores the separate working buffer, output mode and stopped state");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "battery_box_node")
    public static void batteryBoxNotifiesOnlyForChangedState(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("battery_box_lv")).defaultBlockState();
        var box = MachineDefinition.finish(new CountingBox(pos, state));
        level.setBlockAndUpdate(pos, state);
        level.setBlockEntity(box);
        var control = box.machineControl(null);
        int before = box.changes;
        EnergyNodeBlockEntity.serverTick(level, pos, state, box);
        control.setEnabled(true);
        control.setMode(16);
        helper.assertTrue(box.changes == before, "an idle tick and unchanged controls leave the box clean");
        control.setMode(3);
        control.setEnabled(false);
        helper.assertTrue(box.changes == before + 2, "changing mode and stopping both mark the box");

        var cell = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LEAD_ACID, 1);
        var charged = new ItemStack(cell);
        long voltage = box.spec().inputRate();
        cell.setCharge(charged, 4 * voltage);
        box.installBattery(charged);
        before = box.changes;
        box.batteryEnergy().tick(1, level, pos);
        helper.assertTrue(box.changes > before && box.stored() > 0
                        && cell.stored(box.batteryInventory().getStackInSlot(0)) < 4 * voltage,
                "an in-place cell discharge marks the working buffer and inventory");
        var player = TestGameCompat.mockPlayer(helper);
        var menu = box.batteryMenu().createMenu(1, player.getInventory(), player);
        var slot = menu.getSlot(0);
        before = box.changes;
        cell.setCharge(slot.getItem(), 2 * voltage);
        slot.setChanged();
        helper.assertTrue(box.changes > before && cell.stored(box.batteryInventory().getStackInSlot(0)) == 2 * voltage,
                "marking a live menu slot after changing the same battery notifies its box");
        var update = NbtCompat.getUpdateTag(box, level.registryAccess());
        helper.assertTrue(update.getLong("gt.buffer") == box.stored() && update.getInt("gt.battery_mode") == 3
                        && update.contains("gt.batteries"), "the update retains the full battery data");

        var depleted = BuiltInRegistries.ITEM.stream()
                .filter(item -> item instanceof PowerCellItem power && power.spec().filled())
                .map(item -> (PowerCellItem) item).findFirst().orElseThrow();
        var oldCell = new ItemStack(depleted);
        depleted.setCharge(oldCell, 0);
        box.batteryInventory().setStackInSlot(0, oldCell);
        before = box.changes;
        long oldBuffer = box.stored();
        box.batteryEnergy().tick(21, level, pos);
        var replacement = BuiltInRegistries.ITEM.get(Mc.gregtechId(depleted.spec().emptyId()));
        helper.assertTrue(box.changes > before && box.stored() == oldBuffer
                        && box.batteryInventory().getStackInSlot(0).is(replacement),
                "replacing a depleted cell marks the inventory even when no energy moved");
        helper.succeed();
    }

    private static final class CountingBox extends EnergyNodeBlockEntity {
        private int changes;

        CountingBox(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        protected void onInventoryChanged() {
            super.onInventoryChanged();
            changes++;
        }
    }
}

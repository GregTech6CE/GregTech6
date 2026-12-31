package gregtech.gametest;

import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.inventory.menu.SlotFluid;
import gregtech.engine.machine.MachineInspection;
import gregtech.network.PacketSyncFluids;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeDisplayTests {
    @GameTest(template = "test_empty")
    public static void recipeMenuUsesLiveSlotsAndInspectionReturnsCopies(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "centrifuge_titanium"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var player = GameTestPlayers.menuPlayer(helper);
        try {
            var sent = new ArrayList<PacketSyncFluids>();
            var menu = new BasicMachineContainerMenu(1, player.getInventory(), machine) {
                @Override protected void sendFluidUpdate(PacketSyncFluids packet) {
                    sent.add(packet);
                }
            };
            player.containerMenu = menu;
            menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 4));
            machine.inventory().setStackInSlot(machine.inputSlots(), new ItemStack(Items.DIAMOND, 2));
            MachineInspection view = ProtocolSlot.INSPECTION.find(machine, null);
            var snapshot = view.inspectionItems();
            helper.assertTrue(snapshot.inputs().get(0).is(Items.IRON_INGOT)
                            && snapshot.outputs().get(0).is(Items.DIAMOND),
                    "Inspection did not follow the live menu's input/output order");
            snapshot.inputs().get(0).shrink(1);
            snapshot.outputs().get(0).shrink(1);
            helper.assertTrue(menu.getSlot(0).getItem().getCount() == 4
                            && menu.getSlot(machine.inputSlots()).getItem().getCount() == 2,
                    "Changing an inspection stack changed the machine");

            menu.broadcastChanges();
            sent.clear();
            machine.getTanksOutput()[0].setFluid(FluidAmount.of(Fluids.WATER, 3_000_000_000L));
            menu.broadcastChanges();
            menu.broadcastChanges();
            int output = machine.getTanksInput().length;
            helper.assertTrue(sent.size() == 1 && sent.get(0).amount() == 3_000_000_000L
                            && sent.get(0).fluid().equals(view.getFluidInTank(output))
                            && sent.get(0).capacity() == machine.fluidOutputDisplayCapacity(0)
                            && sent.get(0).capacity() == view.fluidDisplayCapacity(output)
                            && menu.getSlot(sent.get(0).slotIndex()) instanceof SlotFluid slot
                            && !slot.isInput() && slot.tankIndex() == 0,
                    "Expected one full long amount delta for the first output using the display threshold");
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.succeed();
    }
}

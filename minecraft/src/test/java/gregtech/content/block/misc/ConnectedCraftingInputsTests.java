package gregtech.content.block.misc;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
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
public final class ConnectedCraftingInputsTests {
    private static final String BATCH = "connected_crafting";

    @GameTest(template = "test_empty", batch = BATCH)
    public static void aliasedReservationsReturnExtractOnlyItems(GameTestHelper helper) {
        var storage = new GTItemStackHandler(1) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        };
        var iron = new ItemStack(Items.IRON_INGOT);
        storage.setStackInSlot(0, iron.copy());
        var inputs = new ConnectedCraftingInputs(List.of(GTItemHandlers.range(storage, 0, 1), GTItemHandlers.range(storage, 0, 1)), List.of());
        helper.assertTrue(!inputs.take(iron).isEmpty() && !inputs.take(iron).isEmpty(), "two views both report the same iron");
        var refunds = new ArrayList<ItemStack>();
        boolean crafted = inputs.commit(() -> true, refunds::add, fluid -> helper.fail("unexpected fluid"));
        helper.assertTrue(!crafted && storage.getStackInSlot(0).isEmpty()
                && refunds.size() == 1 && refunds.get(0).is(Items.IRON_INGOT) && refunds.get(0).getCount() == 1,
                "cancel without awarding a result and return the single extracted item");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void aliasedReservationsUseIndependentStock(GameTestHelper helper) {
        var first = new GTItemStackHandler(1);
        var second = new GTItemStackHandler(1);
        var iron = new ItemStack(Items.IRON_INGOT);
        first.setStackInSlot(0, iron.copy());
        second.setStackInSlot(0, iron.copy());
        var inputs = new ConnectedCraftingInputs(List.of(first, GTItemHandlers.range(first, 0, 1), second), List.of());
        inputs.take(iron);
        inputs.take(iron);
        boolean crafted = inputs.commit(() -> true, item -> helper.fail("unexpected item"), fluid -> helper.fail("unexpected fluid"));
        helper.assertTrue(crafted && first.getStackInSlot(0).isEmpty() && second.getStackInSlot(0).isEmpty(),
                "use the independent source when the second view is exhausted");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void unrelatedSavedRefundAllowsRefill(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        var drum = (TankBlockEntity) level.getBlockEntity(pos.east());
        helper.assertTrue(drum.fill(FluidAmount.of(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 1000,
                "the adjacent drum must hold one lava bucket");

        var lookup = level.registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(table, lookup);
        var credits = new ListTag();
        credits.add(NbtCompat.saveFluid(FluidAmount.of(Fluids.WATER, 1), lookup));
        saved.put("gt.crafting.refunds", credits);
        NbtCompat.loadBlockEntity(table, saved, lookup);

        var inputs = table.connectedInputs();
        helper.assertTrue(inputs.refill(new ItemStack(Items.LAVA_BUCKET), new ItemStack(Items.BUCKET)),
                "a saved water credit must allow a bucket to refill from the adjacent lava drum");
        helper.assertTrue(inputs.commit(() -> true, item -> helper.fail("unexpected item"), fluid -> helper.fail("unexpected refund"))
                && drum.getFluidInTank(0).isEmpty(), "the confirmed refill must debit exactly one bucket from the drum");
        var after = NbtCompat.saveWithoutMetadata(table, lookup);
        var retained = after.getList("gt.crafting.refunds", 10);
        var water = NbtCompat.readFluid(retained.getCompound(0), lookup);
        helper.assertTrue(retained.size() == 1 && water.fluid() == Fluids.WATER && water.amount() == 1,
                "saving the table after the lava refill must retain its one millibucket of water");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void shortFluidDrainRecoversActualTransfers(GameTestHelper helper) {
        var tank = new GTFluidTank(1000) {
            @Override public FluidAmount drain(FluidAmount request, FluidAction action) {
                var offer = action.execute() ? request.withAmount(Math.min(360, request.amountInt())) : request;
                return super.drain(offer, action);
            }
            @Override public int fill(FluidAmount fluid, FluidAction action) {
                return super.fill(fluid.withAmount(Math.min(80, fluid.amountInt())), action);
            }
        };
        tank.setFluid(FluidAmount.of(Fluids.WATER, 1000));
        var inventory = new GTItemStackHandler(1);
        inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var inputs = new ConnectedCraftingInputs(List.of(inventory), List.of(tank));
        inputs.take(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(inputs.refill(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.BUCKET)), "bucket refill previews successfully");
        var refunds = new ArrayList<FluidAmount>();
        boolean crafted = inputs.commit(() -> true, item -> helper.fail("item should return to source"), refunds::add);
        helper.assertTrue(!crafted && inventory.getStackInSlot(0).getCount() == 1, "failed refill also returns earlier item debits");
        helper.assertTrue(tank.getFluidAmount() == 720 && refunds.size() == 1 && refunds.get(0).fluid() == Fluids.WATER
                && refunds.get(0).amount() == 280, "refund exactly what the source did not take back");
        helper.succeed();
    }
}

package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.amount;
import static gregtech.gametest.FluidNetworkTests.drum;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static gregtech.gametest.FluidNetworkTests.water;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverStackData;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** An intake can collect a whole batch without turning its host pipe into a tank. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidIntakeTests {
    private FluidIntakeTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 30)
    public static void drainCollectsAnEntireSourceThroughANarrowerPipe(GameTestHelper helper) {
        var inlet = pipe(helper, 2, 2, "pipe_medium_steel", WEST, EAST);
        var outlet = drum(helper, inlet.getBlockPos().east());
        var source = attachDrain(helper, inlet);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isEmptyBlock(source), "the source was collected"))
                .thenExecute(() -> checkDelivery(helper, inlet, outlet, 600, 400))
                .thenWaitUntil(1, () -> checkDelivery(helper, inlet, outlet, 1000, 0))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 30)
    public static void blockedDrainKeepsItsBatchAcrossRemovalAndItemSave(GameTestHelper helper) {
        var original = pipe(helper, 2, 1, "pipe_medium_steel", WEST, EAST);
        var blocked = drum(helper, original.getBlockPos().east());
        int capacity = blocked.getTankCapacity(0);
        helper.assertTrue(blocked.fill(water(capacity), EXECUTE) == capacity, "outlet starts full");
        var source = attachDrain(helper, original);
        var replacement = pipe(helper, 2, 4, "pipe_medium_steel", WEST, EAST);
        var outlet = drum(helper, replacement.getBlockPos().east());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isEmptyBlock(source), "the source was collected"))
                .thenExecute(() -> {
                    checkDelivery(helper, original, blocked, capacity, 1000);
                    var lookup = helper.getLevel().registryAccess();
                    var saved = (CompoundTag) NbtCompat.saveItem(original.removeCover(WEST), lookup);
                    helper.assertTrue(replacement.attachCover(WEST, NbtCompat.readItem(saved, lookup)),
                            "the saved drain attaches to a different pipe with no water source");
                    helper.assertTrue(blocked.drain(capacity, EXECUTE).amount() == capacity, "original outlet reopens");
                })
                .thenWaitUntil(1, () -> checkDelivery(helper, replacement, outlet, 600, 400))
                .thenWaitUntil(1, () -> checkDelivery(helper, replacement, outlet, 1000, 0))
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(amount(blocked) == 0 && amount(outlet) == 1000,
                        "neither pipe can deliver a second copy of the collected water"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 50)
    public static void inputPumpDrawsOneBucketEveryTwentyTicksAndForwardsTheRemainder(GameTestHelper helper) {
        var inlet = pipe(helper, 2, 2, "pipe_medium_steel", WEST, EAST);
        var supply = drum(helper, inlet.getBlockPos().west());
        var outlet = drum(helper, inlet.getBlockPos().east());
        helper.assertTrue(supply.fill(water(2000), EXECUTE) == 2000, "two pump operations available");
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "LV input pump attaches");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(amount(supply) < 2000, "the pump started"))
                .thenExecute(() -> {
                    helper.assertTrue(amount(supply) == 1000, "the first operation drew exactly one bucket");
                    checkDelivery(helper, inlet, outlet, 600, 400);
                })
                .thenWaitUntil(1, () -> checkDelivery(helper, inlet, outlet, 1000, 0))
                .thenWaitUntil(19, () -> helper.assertTrue(amount(supply) == 0, "the second bucket was drawn"))
                .thenExecute(() -> checkDelivery(helper, inlet, outlet, 1600, 400))
                .thenWaitUntil(1, () -> checkDelivery(helper, inlet, outlet, 2000, 0))
                .thenSucceed();
    }

    private static BlockPos attachDrain(GameTestHelper helper, FluidPipeBlockEntity inlet) {
        var level = helper.getLevel();
        var source = inlet.getBlockPos().west();
        // Enclose a single vanilla source so neither rain nor flowing water can refill the fixture.
        for (Direction side : Direction.values()) {
            if (side != EAST) level.setBlockAndUpdate(source.relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(source, Blocks.WATER.defaultBlockState());
        helper.assertTrue(level.getFluidState(source).isSource(), "one ordinary source block");
        var drain = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", CoverAttachmentBehaviors.DRAIN)));
        helper.assertTrue(inlet.attachCover(WEST, drain), "drain attaches");
        return source;
    }

    private static void checkDelivery(
            GameTestHelper helper, FluidPipeBlockEntity inlet, TankBlockEntity outlet, int received, int pending) {
        helper.assertTrue(outlet.getFluidInTank(0).equals(water(received)), "outlet should contain " + received + " mB");
        var saved = NbtCompat.saveWithoutMetadata(inlet, helper.getLevel().registryAccess());
        helper.assertTrue(inlet.getTankCapacity(0) == 0 && amount(inlet) == 0
                        && inlet.drain(1000, SIMULATE).isEmpty() && !saved.contains("gt.tank.0"),
                "the host pipe neither stores nor exposes the attachment's inventory");
        var cover = CoverStackData.readOrEmpty(inlet.getCover(WEST));
        helper.assertTrue(pending == 0 ? !cover.contains("gt.cover.intake")
                        : cover.getCompound("gt.cover.intake").getLong("Amount") == pending,
                "the attachment should retain exactly " + pending + " mB");
    }
}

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
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.blockentity.machine.TankTestAccess;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverDisplayInfo;
import gregtech.content.cover.CoverStackData;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.ItemMaterialRegistry;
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

/** Drains own collected blocks; pumps leave all unspent fluid in the source. */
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
                    var drain = original.removeCover(WEST);
                    checkStoredItem(helper, drain, 1000);
                    var saved = (CompoundTag) NbtCompat.saveItem(drain, lookup);
                    helper.assertTrue(replacement.attachCover(WEST, NbtCompat.readItem(saved, lookup)),
                            "the saved drain attaches to a different pipe with no water source");
                    helper.assertTrue(blocked.drain(capacity, EXECUTE).amount() == capacity, "original outlet reopens");
                })
                .thenWaitUntil(1, () -> checkDelivery(helper, replacement, outlet, 600, 400))
                .thenWaitUntil(1, () -> checkDelivery(helper, replacement, outlet, 1000, 0))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(amount(blocked) == 0 && amount(outlet) == 1000,
                            "neither pipe can deliver a second copy of the collected water");
                    checkStoredItem(helper, replacement.removeCover(WEST), 0);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 30)
    public static void collectedDrainCanFinishDeliveryOnADrum(GameTestHelper helper) {
        var inlet = pipe(helper, 2, 1, "pipe_medium_steel", WEST);
        var source = attachDrain(helper, inlet);
        var target = drum(helper, helper.absolutePos(new BlockPos(2, 2, 4)));
        int capacity = target.getTankCapacity(0);
        target.fill(water(capacity - 350), EXECUTE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isEmptyBlock(source), "the source was collected"))
                .thenExecute(() -> helper.assertTrue(target.attachCover(WEST, inlet.removeCover(WEST)),
                        "the filled drain attaches to a drum"))
                .thenWaitUntil(1, () -> {
                    helper.assertTrue(amount(target) == capacity, "the drum received only its remaining space");
                    checkStoredItem(helper, target.getCover(WEST), 650);
                    target.drain(capacity, EXECUTE);
                })
                .thenWaitUntil(1, () -> {
                    helper.assertTrue(amount(target) == 650, "the drum received the remainder once");
                    checkStoredItem(helper, target.removeCover(WEST), 0);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 50)
    public static void inputPumpSpendsOneBucketPerPeriodWithoutPreDraining(GameTestHelper helper) {
        var inlet = pipe(helper, 2, 2, "pipe_medium_steel", WEST, EAST);
        var supply = drum(helper, inlet.getBlockPos().west());
        var outlet = drum(helper, inlet.getBlockPos().east());
        helper.assertTrue(supply.fill(water(2000), EXECUTE) == 2000, "two pump operations available");
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "LV input pump attaches");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(amount(supply) < 2000, "the pump started"))
                .thenExecute(() -> {
                    helper.assertTrue(amount(supply) == 1400, "the unspent 400 mB stayed in the source");
                    checkDelivery(helper, inlet, outlet, 600, 0);
                })
                .thenWaitUntil(1, () -> {
                    helper.assertTrue(amount(supply) == 1000, "the first period spent exactly one bucket");
                    checkDelivery(helper, inlet, outlet, 1000, 0);
                })
                .thenWaitUntil(19, () -> helper.assertTrue(amount(supply) == 400, "the second period started"))
                .thenExecute(() -> checkDelivery(helper, inlet, outlet, 1600, 0))
                .thenWaitUntil(1, () -> {
                    helper.assertTrue(amount(supply) == 0, "two periods spent exactly two buckets");
                    checkDelivery(helper, inlet, outlet, 2000, 0);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void blockedPumpOnlyDrawsWhatTheReceiverAccepts(GameTestHelper helper) {
        var inlet = pipe(helper, 2, 2, "pipe_medium_steel", WEST, EAST);
        var supply = drum(helper, inlet.getBlockPos().west());
        var outlet = drum(helper, inlet.getBlockPos().east());
        int capacity = outlet.getTankCapacity(0);
        supply.fill(water(2000), EXECUTE);
        outlet.fill(water(capacity), EXECUTE);
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "LV input pump attaches");
        helper.startSequence()
                .thenIdle(24)
                .thenExecute(() -> {
                    helper.assertTrue(amount(supply) == 2000, "a full outlet leaves the source untouched");
                    checkDelivery(helper, inlet, outlet, capacity, 0);
                    supply.toggleSoftHammerState();
                    outlet.drain(250, EXECUTE);
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    helper.assertTrue(amount(supply) == 2000 && amount(outlet) == capacity - 250,
                            "a sealed source cannot be pumped");
                    supply.toggleSoftHammerState();
                })
                .thenWaitUntil(1, () -> {
                    helper.assertTrue(amount(supply) == 1750, "only the newly accepted 250 mB left the source");
                    checkDelivery(helper, inlet, outlet, capacity, 0);
                    helper.assertTrue(StackCompat.sameItem(inlet.removeCover(WEST), pump),
                            "the detached pump stacks with an unused pump");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void pumpProbesTheExactDebitOfAnOutputOnlyTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var inlet = pipe(helper, 2, "pipe_medium_steel", WEST, EAST);
        var pos = inlet.getBlockPos().west();
        var state = drum(helper, pos).getBlockState();
        var source = new TankBlockEntity(pos, state) {
            @Override
            public int fill(FluidAmount fluid, FluidAction action) {
                return 0;
            }

            @Override
            public FluidAmount drain(FluidAmount fluid, FluidAction action) {
                return super.drain(fluid.withAmount(fluid.amount() / 125 * 125), action);
            }
        };
        var chunk = level.getChunkAt(pos);
        chunk.removeBlockEntity(pos);
        source.seal();
        chunk.setBlockEntity(source);
        TankTestAccess.stock(source).setFluid(water(1000));
        var outlet = inlet.getBlockPos().east();
        level.setBlockAndUpdate(outlet, Blocks.CAULDRON.defaultBlockState());
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "the pump faces a quantized source");
        helper.runAfterDelay(24, () -> {
            helper.assertTrue(amount(source) == 1000 && level.getBlockState(outlet).is(Blocks.CAULDRON),
                    "a 334 mB cauldron step cannot consume a non-refundable 250 mB withdrawal");
            var sink = drum(helper, outlet);
            helper.runAfterDelay(1, () -> {
                helper.assertTrue(amount(source) == 500 && amount(sink) == 500,
                        "a continuous outlet accepts four whole units within the pipe's 600 mB limit");
                helper.succeed();
            });
        });
    }

    private static void checkStoredItem(GameTestHelper helper, ItemStack stack, long pending) {
        helper.assertTrue(ItemMaterialRegistry.hasStoredContents(stack) == (pending > 0),
                "recovery must recognize a collected batch until it empties");
        var line = CoverDisplayInfo.describe(stack, helper.getLevel()).stream()
                .filter(row -> row.key().equals("tooltip.gt6ce.cover.drain_batch"))
                .findFirst();
        helper.assertTrue(pending == 0 ? line.isEmpty()
                        : line.isPresent() && line.get().arguments()[0].equals(water(pending))
                                && line.get().arguments()[1].equals(pending),
                "the cover tooltip reports the exact remaining fluid and amount");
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

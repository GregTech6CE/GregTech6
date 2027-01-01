package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.QueueHopperBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Hopper output passes against GT6 {@code MultiTileEntityHopper}: {@code ST.move} transfers from
 * one source slot into one target slot per call, and the exact mode stops after one such transfer
 * while the divisible mode repeats until the 64-item tick budget is spent.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class HopperOutputTests {
    private static final String BATCH = "hopper_output";
    private static final int NEARLY_FULL_STACK = 56;

    private HopperOutputTests() {}

    @GameTest(template = "test_empty", batch = BATCH)
    public static void partialPickupMarksTheHopperChunkForSaving(GameTestHelper helper) {
        var level = helper.getLevel();
        var hopper = placeHopper(helper, 2, 1, 2, Direction.DOWN);
        var pos = hopper.getBlockPos();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        hopper.setStackInSlot(0, new ItemStack(Items.DIAMOND, 63));
        for (int i = 1; i < hopper.getSlots(); i++) hopper.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
        var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5,
                new ItemStack(Items.DIAMOND, 2));
        helper.assertTrue(level.addFreshEntity(drop), "spawn diamonds");
        var chunk = level.getChunkAt(pos);
        chunk.setUnsaved(false);
        try {
            tick(helper, hopper, 4);
            helper.assertTrue(hopper.getStackInSlot(0).getCount() == 64 && !drop.isRemoved()
                            && drop.getItem().getCount() == 1, "one diamond moves and one remains");
            helper.assertTrue(chunk.isUnsaved(), "partial intake must dirty the previously clean block chunk");
        } finally {
            chunk.setUnsaved(true);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void looseItemsRespectDivisibleSlotLimits(GameTestHelper helper) {
        var hopper = placeHopper(helper, 2, 1, 2, Direction.DOWN);
        var pos = hopper.getBlockPos();
        helper.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 5; i++) hopper.cycleMode(false);
        var drop = new ItemEntity(helper.getLevel(), pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5,
                new ItemStack(Items.DIAMOND, 64));
        helper.assertTrue(helper.getLevel().addFreshEntity(drop), "spawn stack");
        tick(helper, hopper, 4);
        helper.assertTrue(drop.isRemoved() && hopper.getStackInSlot(0).getCount() == 60
                        && hopper.getStackInSlot(1).getCount() == 4, "mode five keeps 60 + 4 even after compaction");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void exactModeEmitsOneSourceStack(GameTestHelper helper) {
        Container chest = chest(helper);
        HopperBlockEntity hopper = placeHopper(helper, 1, 1, 1, Direction.EAST);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 32));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 32));
        hopper.toggleExactMode();
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 32, "exact mode keeps the second source stack for the next pass");
        helper.assertTrue(containerCount(chest) == 32, "exact mode emits a single source stack");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void divisibleModeEmitsUpToAStackPerPass(GameTestHelper helper) {
        Container chest = chest(helper);
        HopperBlockEntity hopper = placeHopper(helper, 1, 1, 1, Direction.EAST);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 32));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 32));
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 0, "divisible mode drains both source stacks");
        helper.assertTrue(containerCount(chest) == 64, "divisible mode emits up to 64 items per pass");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void exactModeDoesNotSplitAcrossTargetSlots(GameTestHelper helper) {
        Container chest = nearlyFullChest(helper);
        HopperBlockEntity hopper = placeHopper(helper, 1, 1, 1, Direction.EAST);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 16));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 16));
        for (int i = 0; i < 16; i++) hopper.cycleMode(false);
        hopper.toggleExactMode();
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 32, "no single target slot accepts 16, so exact mode moves nothing");
        helper.assertTrue(containerCount(chest) == nearlyFullChestCount(chest), "exact mode leaves the target untouched");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void divisibleModeDoesNotSplitAcrossTargetSlots(GameTestHelper helper) {
        Container chest = nearlyFullChest(helper);
        HopperBlockEntity hopper = placeHopper(helper, 1, 1, 1, Direction.EAST);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 16));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 16));
        for (int i = 0; i < 16; i++) hopper.cycleMode(false);
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 32, "a move of 16 requires one target slot with 16 free");
        helper.assertTrue(containerCount(chest) == nearlyFullChestCount(chest), "divisible mode leaves the target untouched");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void exactModeDropsOneSourceStack(GameTestHelper helper) {
        HopperBlockEntity hopper = placeHopper(helper, 1, 2, 1, Direction.DOWN);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 32));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 32));
        hopper.toggleExactMode();
        int droppedBefore = droppedCount(helper, hopper);
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 32, "exact mode drops a single source stack");
        helper.assertTrue(droppedCount(helper, hopper) - droppedBefore == 32,
                "one item entity carries the single dropped stack");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void divisibleModeDropsUpToAStackPerPass(GameTestHelper helper) {
        HopperBlockEntity hopper = placeHopper(helper, 1, 2, 1, Direction.DOWN);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 32));
        hopper.setStackInSlot(1, new ItemStack(Items.STONE, 32));
        int droppedBefore = droppedCount(helper, hopper);
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 0, "divisible mode drops both source stacks");
        helper.assertTrue(droppedCount(helper, hopper) - droppedBefore == 64,
                "divisible mode drops up to 64 items per pass");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void modeTwoDoesNotDropALoneItem(GameTestHelper helper) {
        HopperBlockEntity hopper = placeHopper(helper, 1, 2, 1, Direction.DOWN);
        hopper.setStackInSlot(0, new ItemStack(Items.STONE, 1));
        for (int i = 0; i < 2; i++) hopper.cycleMode(false);
        hopper.toggleExactMode();
        int droppedBefore = droppedCount(helper, hopper);
        tick(helper, hopper, 4);

        helper.assertTrue(hopperCount(hopper) == 1, "a source stack below the mode size is never emitted");
        helper.assertTrue(droppedCount(helper, hopper) == droppedBefore,
                "no item entity is spawned for the lone item");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueHopperUsesOneOutputBudgetForAirAndContainers(GameTestHelper helper) {
        var level = helper.getLevel();
        for (boolean air : new boolean[] {false, true}) {
            var pos = at(helper, air ? 3 : 1, 2, 1);
            var outlet = pos.below();
            level.setBlockAndUpdate(outlet, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(id("queue_hopper_lead")).defaultBlockState()
                    .setValue(DirectionalBlock.FACING, Direction.DOWN));
            var hopper = (QueueHopperBlockEntity) level.getBlockEntity(pos);
            hopper.cycleMode(false);
            int last = hopper.getSlots() - 1;
            for (var item : java.util.List.of(Items.DIAMOND, Items.EMERALD)) {
                helper.assertTrue(hopper.insertItem(0, new ItemStack(item), false).isEmpty(), "input accepted");
                for (int tick = 0; tick < 4; tick++) hopper.tick();
            }
            helper.assertTrue(hopper.getMode() == 1 && hopper.getStackInSlot(last).is(Items.DIAMOND)
                            && hopper.getStackInSlot(last - 1).is(Items.EMERALD), "two items waiting at blocked outlet");
            // Let the three-tick cooldown from the last cascade elapse while the outlet is blocked.
            for (int tick = 0; tick < 3; tick++) hopper.tick();
            level.setBlockAndUpdate(outlet, (air ? Blocks.AIR : Blocks.BARREL).defaultBlockState());
            hopper.onNeighborChanged();
            hopper.tick();
            helper.assertTrue(hopper.getStackInSlot(last).is(Items.EMERALD)
                            && hopper.getStackInSlot(last - 1).isEmpty(), "one FIFO item remains, air=" + air);
            if (air) {
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(outlet).inflate(0.2));
                helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(Items.DIAMOND)
                                && drops.get(0).getItem().getCount() == 1, "only the diamond drops");
            } else {
                var barrel = (Container) level.getBlockEntity(outlet);
                helper.assertTrue(barrel.getItem(0).is(Items.DIAMOND) && barrel.getItem(0).getCount() == 1
                                && barrel.getItem(1).isEmpty(), "only the diamond enters the barrel");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 130)
    public static void queueHopperDrainsAfterOutletReopens(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 1, 2, 1);
        var outlet = pos.below();
        var block = BuiltInRegistries.BLOCK.get(id("queue_hopper_lead"));
        level.setBlockAndUpdate(outlet, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        var hopper = (QueueHopperBlockEntity) level.getBlockEntity(pos);
        int last = hopper.getSlots() - 1;
        helper.assertTrue(hopper.insertItem(0, new ItemStack(Items.DIAMOND), false).isEmpty(), "queue accepts diamond");

        helper.runAtTickTime(14, () -> {
            helper.assertTrue(hopper.getStackInSlot(last).is(Items.DIAMOND), "diamond reaches blocked outlet");
            helper.assertTrue(hopper.insertItem(0, new ItemStack(Items.EMERALD), false).isEmpty(), "queue accepts emerald");
        });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(hopper.getStackInSlot(last - 1).is(Items.EMERALD), "emerald queues behind diamond");
            level.setBlockAndUpdate(outlet, Blocks.BARREL.defaultBlockState());
        });
        helper.runAtTickTime(110, () -> {
            var barrel = (Container) level.getBlockEntity(outlet);
            helper.assertTrue(barrel.getItem(0).is(Items.DIAMOND), "diamond reaches barrel first");
            helper.assertTrue(barrel.getItem(1).is(Items.EMERALD), "emerald reaches barrel without fresh input");
            helper.assertTrue(hopper.getStackInSlot(last - 1).isEmpty() && hopper.getStackInSlot(last).isEmpty(),
                    "both queue slots are empty");
            helper.succeed();
        });
    }

    private static HopperBlockEntity placeHopper(GameTestHelper helper, int x, int y, int z, Direction facing) {
        BlockPos pos = at(helper, x, y, z);
        var state = BuiltInRegistries.BLOCK
                .get(id("hopper_bronze"))
                .defaultBlockState()
                .setValue(DirectionalBlock.FACING, facing);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (HopperBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static Container chest(GameTestHelper helper) {
        BlockPos pos = at(helper, 2, 1, 1);
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        return (Container) helper.getLevel().getBlockEntity(pos);
    }

    /** Every target slot keeps only 8 free space, below the 16-item move size. */
    private static Container nearlyFullChest(GameTestHelper helper) {
        Container chest = chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            chest.setItem(slot, new ItemStack(Items.STONE, NEARLY_FULL_STACK));
        }
        return chest;
    }

    private static int nearlyFullChestCount(Container chest) {
        return chest.getContainerSize() * NEARLY_FULL_STACK;
    }

    /** The hopper decrements its check counter before it first processes. */
    private static void tick(GameTestHelper helper, HopperBlockEntity hopper, int times) {
        for (int i = 0; i < times; i++) {
            HopperBlockEntity.serverTick(helper.getLevel(), hopper.getBlockPos(), hopper.getBlockState(), hopper);
        }
    }

    private static int hopperCount(HopperBlockEntity hopper) {
        int total = 0;
        for (int slot = 0; slot < hopper.getSlots(); slot++) total += hopper.getStackInSlot(slot).getCount();
        return total;
    }

    private static int containerCount(Container container) {
        int total = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.is(Items.STONE)) total += stack.getCount();
        }
        return total;
    }

    private static int droppedCount(GameTestHelper helper, HopperBlockEntity hopper) {
        AABB area = new AABB(hopper.getBlockPos()).inflate(3);
        int total = 0;
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area)) {
            if (entity.getItem().is(Items.STONE)) total += entity.getItem().getCount();
        }
        return total;
    }

    private static ResourceLocation id(String path) {
        return Mc.id("gt6ce", path);
    }

    private static BlockPos at(GameTestHelper helper, int x, int y, int z) {
        return helper.absolutePos(new BlockPos(x, y, z));
    }
}

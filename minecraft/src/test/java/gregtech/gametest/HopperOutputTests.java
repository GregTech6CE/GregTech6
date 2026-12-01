package gregtech.gametest;

import gregtech.content.blockentity.machine.AbstractHopperBlockEntity;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.QueueHopperBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.stack.NbtCompat;
import java.util.List;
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
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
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

    @GameTest(template = "test_empty", batch = BATCH)
    public static void partialWorldSuctionUpdatesTheEntityAndSparseSnapshotsClearSlots(GameTestHelper helper) {
        var level = helper.getLevel();
        var hopper = placeHopper(helper, 1, 1, 1, Direction.UP);
        var lookup = level.registryAccess();
        var emptySnapshot = NbtCompat.getUpdateTag(hopper, lookup);
        for (int slot = 0; slot < hopper.getSlots(); slot++)
            hopper.setStackInSlot(slot, new ItemStack(Items.STONE, slot == 0 ? 63 : 64));

        var center = hopper.getBlockPos().above().getCenter();
        var offered = new ItemStack(Items.STONE, 5);
        var entity = new ItemEntity(level, center.x, center.y, center.z, offered);
        level.addFreshEntity(entity);
        tick(helper, hopper, 4);
        helper.assertTrue(hopper.getStackInSlot(0).getCount() == 64
                        && !entity.isRemoved() && entity.getItem().getCount() == 4 && offered.getCount() == 5,
                "partial suction commits the slot and updates the remaining entity stack");
        var replica = (HopperBlockEntity) hopper.getType().create(hopper.getBlockPos(), hopper.getBlockState());
        replica.setStackInSlot(0, new ItemStack(Items.STONE));
//? if >=1.21.1 {
        /*replica.handleUpdateTag(emptySnapshot, lookup);
*///?} else {
        replica.handleUpdateTag(emptySnapshot);
//?}
        helper.assertTrue(replica.getStackInSlot(0).isEmpty(), "an omitted slot clears the existing inventory snapshot");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueUsesOneOutputBudgetForAirAndContainers(GameTestHelper helper) {
        var level = helper.getLevel();
        for (boolean container : new boolean[] {false, true}) {
            var pos = at(helper, container ? 3 : 1, 2, 1);
            var outlet = pos.below();
            if (container) level.setBlockAndUpdate(outlet, Blocks.BARREL.defaultBlockState());
            var block = BuiltInRegistries.BLOCK.get(id("queue_hopper_lead"));
            level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
            var hopper = (QueueHopperBlockEntity) level.getBlockEntity(pos);
            hopper.cycleMode(false); // Wrap from 64 to 1.
            int last = hopper.getSlots() - 1;
            hopper.setStackInSlot(last - 1, new ItemStack(Items.STONE));
            hopper.setStackInSlot(last, new ItemStack(Items.STONE));

            for (int i = 0; i < 4; i++)
                QueueHopperBlockEntity.serverTick(level, pos, hopper.getBlockState(), hopper);

            int delivered = container ? containerCount((Container) level.getBlockEntity(outlet))
                    : level.getEntitiesOfClass(ItemEntity.class, new AABB(outlet)).stream()
                            .mapToInt(item -> item.getItem().getCount()).sum();
            helper.assertTrue(delivered == 1 && hopper.getStackInSlot(last).getCount() == 1
                            && hopper.getStackInSlot(last - 1).isEmpty(),
                    "only one item leaves the queue per pass even when the next slot cascades");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void queueInputAndCascadePreserveOutputCooldown(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 1, 2, 1);
        var block = BuiltInRegistries.BLOCK.get(id("queue_hopper_lead"));
        level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        var hopper = (QueueHopperBlockEntity) level.getBlockEntity(pos);
        hopper.cycleMode(false);
        var source = new BarrelBlockEntity(pos.above(), Blocks.BARREL.defaultBlockState()) {
            int highestSlotRead;

            @Override public ItemStack getItem(int slot) {
                highestSlotRead = Math.max(highestSlotRead, slot);
                return super.getItem(slot);
            }
        };
        level.removeBlockEntity(pos.above());
        level.setBlockEntity(source);
        source.setItem(0, new ItemStack(Items.STONE));
        source.highestSlotRead = -1;
        for (int i = 0; i < 4; i++)
            QueueHopperBlockEntity.serverTick(level, pos, hopper.getBlockState(), hopper);
        var target = (Container) level.getBlockEntity(pos.below());
        helper.assertTrue(source.highestSlotRead == 0, "a full queue entry stops probing the donor's other slots");
        helper.assertTrue(source.getItem(0).isEmpty()
                        && hopper.getStackInSlot(hopper.getSlots() - 1).is(Items.STONE)
                        && containerCount(target) == 0,
                "input cascades to the outlet without immediately entering the next container");
        for (int i = 0; i < 3; i++)
            QueueHopperBlockEntity.serverTick(level, pos, hopper.getBlockState(), hopper);
        helper.assertTrue(containerCount(target) == 0, "the outlet waits for the queue cooldown");
        QueueHopperBlockEntity.serverTick(level, pos, hopper.getBlockState(), hopper);
        helper.assertTrue(containerCount(target) == 1, "the queued item leaves on the next active pass");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void activePullRechecksTopCoverAfterExtraction(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 1, 2, 1);
        for (var name : List.of("hopper_bronze", "queue_hopper_lead")) {
            var block = BuiltInRegistries.BLOCK.get(id(name));
            level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
            var hopper = (AbstractHopperBlockEntity) level.getBlockEntity(pos);
            var host = (PanelCoverHost) hopper;
            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);

            var state = Blocks.BARREL.defaultBlockState();
            level.setBlockAndUpdate(pos.above(), state);
            var source = new BarrelBlockEntity(pos.above(), state) {
                @Override public ItemStack removeItem(int slot, int amount) {
                    var extracted = super.removeItem(slot, amount);
                    helper.assertTrue(host.attachCover(Direction.UP, shutter), "source closes the hopper during extraction");
                    return extracted;
                }
            };
            level.removeBlockEntity(pos.above());
            level.setBlockEntity(source);
            source.setItem(0, new ItemStack(Items.STONE, 3));
            tickIntake(helper, hopper);
            helper.assertTrue(host.panels().shuttered(Direction.UP) && source.getItem(0).getCount() == 3,
                    name + " returns the extracted stack to the source when the shutter closes");
            for (int slot = 0; slot < hopper.getSlots(); slot++)
                helper.assertTrue(hopper.getStackInSlot(slot).isEmpty(), name + " stays empty behind the closed shutter");
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void bothHopperTypesApplyCoversToCachedPorts(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 1, 2, 1);
        for (var name : List.of("hopper_bronze", "queue_hopper_lead")) {
            var block = BuiltInRegistries.BLOCK.get(id(name));
            level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
            var entity = (AbstractHopperBlockEntity) level.getBlockEntity(pos);
//? if >=1.21.1 {
            /*var port = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
*///?} else {
            var port = entity.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP)
                    .orElseThrow(AssertionError::new);
//?}
            var stone = new ItemStack(Items.STONE);
            helper.assertTrue(port != null && port.insertItem(0, stone, true).isEmpty(), name + " top port starts open");
            var host = (PanelCoverHost) entity;
            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(host.attachCover(Direction.UP, shutter), name + " accepts a top shutter");
            helper.assertTrue(port.insertItem(0, stone, false).is(Items.STONE) && port.getStackInSlot(0).isEmpty(),
                    name + " cached port honors the closed shutter");
            level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
            var source = (Container) level.getBlockEntity(pos.above());
            source.setItem(0, stone.copy());
            tickIntake(helper, entity);
            helper.assertTrue(source.getItem(0).is(Items.STONE), name + " cannot actively pull through the closed shutter");

            helper.assertTrue(!host.removeCover(Direction.UP).isEmpty() && port.insertItem(0, stone, true).isEmpty(),
                    name + " cached port reopens when the shutter is removed");
            entity.onNeighborChanged();
            tickIntake(helper, entity);
            helper.assertTrue(source.getItem(0).isEmpty(), name + " resumes active intake through the open face");
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    private static void tickIntake(GameTestHelper helper, AbstractHopperBlockEntity hopper) {
        if (hopper instanceof HopperBlockEntity normal) {
            tick(helper, normal, 4);
        } else if (hopper instanceof QueueHopperBlockEntity queue) {
            for (int i = 0; i < 4; i++)
                QueueHopperBlockEntity.serverTick(helper.getLevel(), queue.getBlockPos(), queue.getBlockState(), queue);
        }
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
//? if >=1.21.1 {
        /*return ResourceLocation.fromNamespaceAndPath("gt6ce", path);
*///?} else {
        return new ResourceLocation("gt6ce", path);
//?}
    }

    private static BlockPos at(GameTestHelper helper, int x, int y, int z) {
        return helper.absolutePos(new BlockPos(x, y, z));
    }
}

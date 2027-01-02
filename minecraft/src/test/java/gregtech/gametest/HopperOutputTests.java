package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.QueueHopperBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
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

    private record Inlet(MachineBlockEntity hopper, GTItemHandlerModifiable inventory, GTItemHandler top,
                         MassStorageBlockEntity source) {
        void process() {
            if (hopper instanceof HopperBlockEntity normal) normal.onNeighborChanged();
            else ((QueueHopperBlockEntity) hopper).onNeighborChanged();
            for (int tick = 0; tick < 4; tick++) hopper.tick();
        }

        void checkExternal(GameTestHelper helper, int count, int expected) {
            var before = inventory.getStackInSlot(0).copy();
            for (boolean simulate : new boolean[] {true, false}) {
                var rest = top.insertItem(0, new ItemStack(Items.IRON_INGOT, count), simulate);
                int stored = inventory.getStackInSlot(0).getCount();
                helper.assertTrue(rest.getCount() == count - expected && (rest.isEmpty() || rest.is(Items.IRON_INGOT))
                                && stored == before.getCount() + (simulate ? 0 : expected),
                        hopper + " external UP simulate=" + simulate + ": stored=" + stored + ", remainder=" + rest);
            }
            // Restore the same initial inventory for the independent active pull.
            if (expected > 0) inventory.setStackInSlot(0, before);
        }

        void checkIron(GameTestHelper helper, int inHopper, int remaining) {
            int total = 0;
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                var stack = inventory.getStackInSlot(slot);
                if (stack.is(Items.IRON_INGOT)) total += stack.getCount();
            }
            helper.assertTrue(total == inHopper && source.stored() == remaining,
                    hopper + " active pull: hopper=" + total + ", storage=" + source.stored());
        }
    }

    private static Inlet inlet(GameTestHelper helper, boolean queue, int count) {
        var level = helper.getLevel();
        var pos = at(helper, queue ? 3 : 1, 2, 2);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(id(queue ? "queue_hopper_lead" : "hopper_bronze"))
                .defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(pos.above(), BuiltInRegistries.BLOCK.get(id("mass_storage_steel")).defaultBlockState());
        var source = (MassStorageBlockEntity) level.getBlockEntity(pos.above());
        var hopper = (MachineBlockEntity) level.getBlockEntity(pos);
        var top = BlockCapabilities.itemHandler(level, pos, Direction.UP);
        helper.assertTrue(top != null && !level.hasNeighborSignal(pos) && !source.autoOutput() && !source.emitsOverflow()
                        && source.insert(new ItemStack(Items.IRON_INGOT, count)) == count,
                "unpowered hopper below passive steel mass storage");
        return new Inlet(hopper, (GTItemHandlerModifiable) hopper, top, source);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void topShutterControlsBothHopperInlets(GameTestHelper helper) {
        for (boolean queue : new boolean[] {false, true}) {
            var inlet = inlet(helper, queue, 1);
            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(inlet.hopper.attachCover(Direction.UP, shutter)
                            && inlet.hopper.isCoverShuttered(Direction.UP), "top shutter must actually be closed");
            inlet.checkExternal(helper, 1, 0);
            inlet.process();
            inlet.checkIron(helper, 0, 1);

            helper.assertTrue(inlet.hopper.panels().configure(Direction.UP, false, false)
                            && !inlet.hopper.isCoverShuttered(Direction.UP), "top shutter reopened without redstone");
            inlet.checkExternal(helper, 1, 1);
            inlet.process();
            inlet.checkIron(helper, 1, 0);
            if (queue) helper.assertTrue(inlet.inventory.getStackInSlot(inlet.inventory.getSlots() - 1).is(Items.IRON_INGOT),
                    "the admitted item cascades to the FIFO exit");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void filteredPullLeavesExcessInStorage(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        for (boolean queue : new boolean[] {false, true}) {
            var inlet = inlet(helper, queue, 5);
            var filter = new ItemStack(BuiltInRegistries.ITEM.get(id("item_filter")));
            helper.assertTrue(CoverUtilityBehaviors.setItemFilter(filter, new ItemStack(Items.GOLD_INGOT), lookup)
                            && inlet.hopper.attachCover(Direction.UP, filter), "gold inlet filter");
            inlet.checkExternal(helper, 5, 0);
            inlet.process();
            inlet.checkIron(helper, 0, 5);

            helper.assertTrue(CoverUtilityBehaviors.setItemFilter(inlet.hopper.getCover(Direction.UP),
                    new ItemStack(Items.IRON_INGOT), lookup), "replace sample with iron");
            var inv = inlet.inventory;
            for (int i = 1; i < inv.getSlots(); i++) inv.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
            inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 62));
            inlet.checkExternal(helper, 5, 2);
            inlet.process();
            inlet.checkIron(helper, 64, 3);
            inlet.checkExternal(helper, 3, 0);
            inlet.process();
            inlet.checkIron(helper, 64, 3);
            if (queue) helper.assertTrue(inv.getStackInSlot(inv.getSlots() - 1).is(Items.DIRT),
                    "the new stack cannot overtake the occupied FIFO exit");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void upwardNozzleCannotPullThroughItself(GameTestHelper helper) {
        for (boolean queue : new boolean[] {false, true}) {
            var inlet = inlet(helper, queue, 1);
            helper.getLevel().setBlockAndUpdate(inlet.hopper.getBlockPos(),
                    inlet.hopper.getBlockState().setValue(DirectionalBlock.FACING, Direction.UP));
            inlet.checkExternal(helper, 1, 0);
            inlet.process();
            inlet.checkIron(helper, 0, 1);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void closingInletDuringExtractionRefundsTheSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var hopper = placeHopper(helper, 2, 2, 2, Direction.DOWN);
        var pos = hopper.getBlockPos();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var state = hopper.getBlockState().setValue(DirectionalBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(pos.above(), state);
        var source = MachineDefinition.finish(new HopperBlockEntity(pos.above(), state) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                var out = super.extractItem(slot, amount, simulate);
                if (!simulate && !out.isEmpty()) hopper.panels().configure(Direction.UP, false, false);
                return out;
            }
        });
        level.setBlockEntity(source);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        helper.assertTrue(hopper.attachCover(Direction.UP, new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover"))))
                        && !hopper.isCoverShuttered(Direction.UP), "open inlet before debit");
        tick(helper, hopper, 4);
        helper.assertTrue(hopper.isCoverShuttered(Direction.UP) && hopperCount(hopper) == 0
                        && hopperCount(source) == 4 && source.getStackInSlot(0).is(Items.IRON_INGOT),
                "a newly closed inlet must return the whole receipt to its original source");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void storageRechecksItsShutterAfterTheHopperProbe(GameTestHelper helper) {
        var level = helper.getLevel();
        var inlet = inlet(helper, false, 4);
        var store = inlet.source;
        store.toggleAutoOutput();
        helper.assertTrue(store.attachCover(Direction.DOWN, new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover"))))
                        && !store.isCoverShuttered(Direction.DOWN), "open storage outlet");
        var receiver = MachineDefinition.finish(new HopperBlockEntity(inlet.hopper.getBlockPos(), inlet.hopper.getBlockState()) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                var rest = super.insertItem(slot, stack, simulate);
                if (simulate && rest.isEmpty()) store.panels().configure(Direction.DOWN, false, false);
                return rest;
            }
        });
        level.setBlockEntity(receiver);
        store.tickAutomaticOutput();
        helper.assertTrue(store.isCoverShuttered(Direction.DOWN) && store.stored() == 4 && hopperCount(receiver) == 0,
                "a successful probe cannot authorize storage output after shutter closure");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void closedInventoryInletDoesNotChangeLooseItemPickup(GameTestHelper helper) {
        var level = helper.getLevel();
        for (boolean queue : new boolean[] {false, true}) {
            var inlet = inlet(helper, queue, 1);
            var pos = inlet.hopper.getBlockPos();
            inlet.source.extractAmount(1);
            level.removeBlock(pos.above(), false);
            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(inlet.hopper.attachCover(Direction.UP, shutter)
                            && inlet.hopper.isCoverShuttered(Direction.UP), "closed inventory inlet");
            var inv = inlet.inventory;
            for (int i = 1; i < inv.getSlots(); i++) inv.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
            inv.setStackInSlot(0, new ItemStack(Items.DIAMOND, 63));
            var drop = new ItemEntity(level, pos.getX() + .5, pos.getY() + 1.4, pos.getZ() + .5,
                    new ItemStack(Items.DIAMOND, 2));
            helper.assertTrue(level.addFreshEntity(drop), "spawn two loose diamonds");
            inlet.process();
            helper.assertTrue(inv.getStackInSlot(0).getCount() == 64 && !drop.isRemoved()
                            && drop.getItem().getCount() == 1, "one loose diamond remains, queue=" + queue);
            drop.discard();
        }
        helper.succeed();
    }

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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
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

        helper.runAtTickTime(6, () -> {
            helper.assertTrue(hopper.getStackInSlot(last).is(Items.DIAMOND), "diamond reaches blocked outlet");
            helper.assertTrue(hopper.insertItem(0, new ItemStack(Items.EMERALD), false).isEmpty(), "queue accepts emerald");
        });
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(hopper.getStackInSlot(last - 1).is(Items.EMERALD), "emerald queues behind diamond");
            level.setBlockAndUpdate(outlet, Blocks.BARREL.defaultBlockState());
        });
        helper.runAtTickTime(25, () -> {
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

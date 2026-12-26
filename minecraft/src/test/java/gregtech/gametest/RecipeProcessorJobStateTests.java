package gregtech.gametest;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMultiblocks;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.recipe.MachineWorkCost;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * A job start touches only the tanks it consumed from: long contents keep their exact remainder, and
 * a reloaded job keeps the cost and rolled products it recorded instead of pricing the next batch.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeProcessorJobStateTests {
    private static final long LONG_TANK_AMOUNT = 3_000_000_000L;

    private static CompoundTag legacyTank(String fluid, long amount) {
        var identity = new CompoundTag();
        identity.putString("FluidName", fluid);
        identity.putInt("Amount", 1);
        var data = new CompoundTag();
        data.putString("sample", "legacy");
        identity.put("Tag", data);
        var tank = new CompoundTag();
        tank.put("Fluid", identity);
        tank.putLong("Amount", amount);
        return tank;
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void legacyCokeOvenKeepsBothSlotsAndItsOutputWithoutStartingAJob(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var oven = GTBlockEntities.COKE_OVEN.get().create(
                BlockPos.ZERO, GTMultiblocks.COKE_OVEN_MAIN.get().defaultBlockState());
        var legacy = new CompoundTag();
        var slots = new GTItemStackHandler(2);
        slots.setStackInSlot(0, new ItemStack(Items.COAL, 5));
        slots.setStackInSlot(1, new ItemStack(Items.CHARCOAL, 3));
        HandlerNbt.save(legacy, "gt.items", slots, lookup);
        legacy.put("gt.output", legacyTank("minecraft:water", LONG_TANK_AMOUNT));
        legacy.putLong("gt.heat", 9000);
        legacy.putLong("gt.progress", 8);
        legacy.putInt("gt.coke_ignition", 17);
        var original = legacy.copy();
        var items = oven.inventory();
        var output = oven.getTanksOutput()[0];
        NbtCompat.loadBlockEntity(oven, legacy, lookup);
        var saved = NbtCompat.saveWithoutMetadata(oven, lookup);
        helper.assertTrue(original.equals(legacy) && saved.getCompound("gt.inventory").getInt("Size") == 10
                        && saved.contains("gt.tanks_output0") && saved.getInt("gt.coke_ignition") == 17
                        && !saved.contains("gt.items") && !saved.contains("gt.output") && !saved.contains("gt.machine"),
                "The oven mutated the input or wrote the wrong save keys");
        helper.assertTrue(!saved.contains("gt.heat") && saved.getLong("gt.energy") == 0
                        && saved.getLong("gt.progress") == 0 && !saved.contains("gt.pending_outputs"),
                "Legacy heat or progress became paid work");
        NbtCompat.loadBlockEntity(oven, new CompoundTag(), lookup);
        helper.assertTrue(items.getStackInSlot(0).isEmpty() && output.isEmpty() && !oven.ignitionReady(),
                "The oven retained missing state on a full reload");
        NbtCompat.loadBlockEntity(oven, saved, lookup);
        helper.assertTrue(oven.ignitionReady() && items.getStackInSlot(0).is(Items.COAL)
                        && items.getStackInSlot(0).getCount() == 5 && items.getStackInSlot(1).is(Items.CHARCOAL)
                        && items.getStackInSlot(1).getCount() == 3 && output.getAmount() == LONG_TANK_AMOUNT
                        && output.getFluid().fluid() == Fluids.WATER && !output.getFluid().isPlain(),
                "The migrated oven changed its slots, ignition or tagged long output");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void legacyCryoTowerMigratesOnlyItsThreeOutletsAndNoHeat(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var tower = GTBlockEntities.CRYO_DISTILLATION.get().create(
                BlockPos.ZERO, GTMultiblocks.CRYO_DISTILLATION_MAIN.get().defaultBlockState());
        var legacy = new CompoundTag();
        legacy.put("gt.input", legacyTank("minecraft:water", 450));
        for (int i = 0; i < 3; i++) legacy.put("gt.output" + i, legacyTank("minecraft:lava", 100 + i));
        legacy.putLong("gt.heat", 9000);
        legacy.putLong("gt.progress", 8);
        legacy.putLong("gt.max_progress", 100);
        var original = legacy.copy();
        var input = tower.getTanksInput()[0];
        var outputs = tower.getTanksOutput();
        outputs[3].setFluid(FluidAmount.of(Fluids.WATER, 32));
        NbtCompat.loadBlockEntity(tower, legacy, lookup);
        var saved = NbtCompat.saveWithoutMetadata(tower, lookup);
        helper.assertTrue(original.equals(legacy) && saved.contains("gt.tanks_input0") && !saved.contains("gt.input")
                        && !saved.contains("gt.machine") && !saved.contains("gt.heat") && saved.getLong("gt.energy") == 0
                        && saved.getLong("gt.progress") == 0 && saved.getLong("gt.max_progress") == 0
                        && !saved.contains("gt.pending_outputs") && outputs[3].isEmpty(),
                "Cryogenic tower imported heat, progress or unrelated output contents");
        NbtCompat.loadBlockEntity(tower, new CompoundTag(), lookup);
        helper.assertTrue(input.isEmpty() && outputs[0].isEmpty(), "Reload retained missing tower contents");
        NbtCompat.loadBlockEntity(tower, saved, lookup);
        helper.assertTrue(input.getAmount() == 450 && input.getFluid().fluid() == Fluids.WATER
                        && !input.getFluid().isPlain(), "Tower input did not survive migration");
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(saved.contains("gt.tanks_output" + i) && !saved.contains("gt.output" + i)
                            && outputs[i].getAmount() == 100 + i && outputs[i].getFluid().fluid() == Fluids.LAVA
                            && !outputs[i].getFluid().isPlain(), "Wrong migrated tower outlet " + i);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void machineItemViewKeepsItsPhysicalSlotsAcrossFullReloads(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var changes = new AtomicInteger();
        var slots = new MachineItemStore(1, 1, 1, changes::incrementAndGet);
        var inventory = new MachineInventory(slots, new MachineTanks(0, 0, 0, 0, stack -> false, () -> {}));
        var view = inventory.itemView();
        var bottle = FluidCompat.waterBottle();
        var metal = new ItemStack(Items.IRON_INGOT, 3);
        helper.assertTrue(view.getSlots() == 3 && !view.isItemValid(0, bottle) && !view.isItemValid(1, metal)
                        && view.insertItem(1, bottle, true).isEmpty() && changes.get() == 0,
                "Potion input filtering or simulation changed the physical slots");
        view.insertItem(0, metal, false);
        view.insertItem(1, bottle, false);
        slots.items().setStackInSlot(1, new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(changes.get() == 3 && view.extractItem(1, 1, false).isEmpty()
                        && !view.insertItem(2, metal, false).isEmpty(),
                "Transfer crossed the input/output boundary");

        var tag = new CompoundTag();
        inventory.save(tag, lookup);
        tag.getCompound("gt.inventory").putInt("Size", 8);
        tag.getCompound("gt.potion_input").putInt("Size", 0);
        inventory.load(new CompoundTag(), lookup);
        helper.assertTrue(inventory.matchingSlots().stream().allMatch(ItemStack::isEmpty),
                "A full reload retained absent items");
        inventory.load(tag, lookup);
        helper.assertTrue(view.getSlots() == 3 && view.getStackInSlot(0).getCount() == 3
                        && StackCompat.sameItem(inventory.matchingInputItems().get(1), bottle)
                        && view.extractItem(2, 1, true).is(Items.COPPER_INGOT) && changes.get() == 3,
                "Reload changed slot counts, order or stack data, or emitted inventory notifications");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void machineTanksKeepTaggedSurplusWithoutAdoptingSavedLimits(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var changes = new AtomicInteger();
        var tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, stack -> true, changes::incrementAndGet);
        var inventory = new MachineInventory(new MachineItemStore(0, 0, 0, () -> {}), tanks);
        var input = tanks.toolFillHandler();
        var output = tanks.port();
        var legacy = new CompoundTag();
        legacy.putString("FluidName", "minecraft:water");
        legacy.putInt("Amount", 500);
        var data = new CompoundTag();
        data.putString("sample", "tagged");
        legacy.put("Tag", data);
        var water = NbtCompat.readFluid(legacy, lookup);
        helper.assertTrue(!water.isPlain() && input.fill(water, FluidAction.SIMULATE) == 500 && changes.get() == 0,
                "Tagged fluid was not simulated without side effects");
        input.fill(water, FluidAction.EXECUTE);
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.LAVA, LONG_TANK_AMOUNT));
        var tag = new CompoundTag();
        inventory.save(tag, lookup);
        tag.getCompound("gt.tanks_input0").putLong("Amount", LONG_TANK_AMOUNT);
        tag.getCompound("gt.tanks_input0").putLong("Capacity", Long.MAX_VALUE);
        tag.getCompound("gt.tanks_output0").putLong("Capacity", 1);
        inventory.load(new CompoundTag(), lookup);
        helper.assertTrue(input.getFluidInTank(0).isEmpty() && !inventory.hasFluidOutput(),
                "A full reload retained missing tanks");
        inventory.load(tag, lookup);
        helper.assertTrue(output.getFluidInTank(0).equals(water.withAmount(LONG_TANK_AMOUNT))
                        && tanks.inputs()[0].baseCapacity() == 1000
                        && input.fill(water, FluidAction.EXECUTE) == 0 && tanks.inputs()[1].isEmpty()
                        && output.drain(water, FluidAction.EXECUTE).isEmpty(),
                "Overfull tagged input was lost, spilled into another tank or became a pipe output");
        helper.assertTrue(changes.get() == 2 && output.getTankCapacityLong(2) == Long.MAX_VALUE
                        && output.drain(1000, FluidAction.EXECUTE).amount() == 1000
                        && tanks.outputs()[0].getAmount() == LONG_TANK_AMOUNT - 1000 && changes.get() == 3,
                "Reload notified observers or truncated the long output");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void jobStartRemovesOnlyTheConsumedFluidFromLongTanks(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_fluid_delta", 0, 0, 2, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            inventory.tanksInput()[1].setFluid(FluidAmount.of(Fluids.LAVA, 1), LONG_TANK_AMOUNT);
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            var recipe = new Recipe(null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null,
                    20, 16, 0);

            helper.assertTrue(processor.start(costed(recipe)), "The fixture job was refused");
            // The tank reports a capped int snapshot; overwriting it with the remainder would cut
            // the long contents down to Integer.MAX_VALUE.
            helper.assertTrue(inventory.tanksInput()[0].getAmount() == LONG_TANK_AMOUNT - 1000,
                    "Consumed 1000 mB but the tank holds " + inventory.tanksInput()[0].getAmount() + " mB");
            helper.assertTrue(inventory.tanksInput()[1].getAmount() == LONG_TANK_AMOUNT
                            && inventory.tanksInput()[1].getFluid().fluid() == Fluids.LAVA,
                    "A tank the recipe did not use was rewritten");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void fluidConsumptionSpansTanksWithoutTruncatingTheRemainder(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_fluid_split", 0, 0, 2, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), 600);
            inventory.tanksInput()[1].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            var recipe = new Recipe(null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null,
                    20, 16, 0);

            helper.assertTrue(processor.start(costed(recipe)), "The fixture job was refused");
            helper.assertTrue(inventory.tanksInput()[0].getAmount() == 0,
                    "The first tank kept " + inventory.tanksInput()[0].getAmount() + " mB");
            helper.assertTrue(inventory.tanksInput()[1].getAmount() == LONG_TANK_AMOUNT - 400,
                    "The second tank holds " + inventory.tanksInput()[1].getAmount() + " mB instead of "
                            + (LONG_TANK_AMOUNT - 400));
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void outputTankSourcedInputsKeepTheirLongRemainder(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_output_fluid", 0, 0, 0, 2);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksOutput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            inventory.tanksOutput()[1].setFluid(FluidAmount.of(Fluids.LAVA, 1), LONG_TANK_AMOUNT);
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            var recipe = new Recipe(null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null,
                    20, 16, 0);
            var evaluation = new RecipeProcessor.Evaluation(recipe, true, 1, new MachineWorkCost.Cost(16, 320));

            helper.assertTrue(processor.start(evaluation), "The fixture job was refused");
            helper.assertTrue(inventory.tanksOutput()[0].getAmount() == LONG_TANK_AMOUNT - 1000,
                    "Consumed 1000 mB but the output tank holds " + inventory.tanksOutput()[0].getAmount() + " mB");
            helper.assertTrue(inventory.tanksOutput()[1].getAmount() == LONG_TANK_AMOUNT,
                    "An output tank the recipe did not use was rewritten");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void catalystFluidIsRetainedAndRefusedJobsWriteNothing(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_fluid_catalyst", 0, 0, 1, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            var catalyst = new Recipe(null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null,
                    20, 16, 0).withCatalystFluidInputs(0);

            helper.assertTrue(processor.start(costed(catalyst)), "The catalyst fixture job was refused");
            helper.assertTrue(inventory.tanksInput()[0].getAmount() == LONG_TANK_AMOUNT,
                    "A catalyst fluid was consumed");

            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), 500);
            processor.invalidate();
            var costly = new Recipe(null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null,
                    20, 16, 0);
            helper.assertTrue(!processor.start(costed(costly)), "A job with too little fluid was started");
            helper.assertTrue(inventory.tanksInput()[0].getAmount() == 500 && !processor.hasJob(),
                    "A refused job changed the tank or kept the job");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void sanitizeKeepsTheStartedJobsCostAndRolledOutputs(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_saved_cost", 1, 1, 0, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            var started = new Recipe(new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.COPPER_INGOT)}, null, null, null, 20, 16, 0);
            helper.assertTrue(processor.start(costed(started)), "The fixture job did not start");
            helper.assertTrue(processor.pendingOutputs() != null
                    && processor.pendingOutputs().pendingItemStacks() == 1, "The fixture job rolled no output");

            // Next batch: a different input that a fresh lookup prices at 32 EU/t for 160 work.
            var next = new Recipe(new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                    new ItemStack[] {new ItemStack(Items.DIAMOND)}, null, null, null, 5, 32, 0);
            helper.assertTrue(map.addRecipe(next) == next, "The next-batch row was rejected");
            inventory.items().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
            var repriced = new RecipeProcessor(harness, harness, harness).evaluation();
            helper.assertTrue(repriced != null && repriced.cost() != null && repriced.cost().totalWork() == 160,
                    "The fixture cannot tell a repriced job from the saved one");

            var tag = new CompoundTag();
            processor.save(tag, helper.getLevel().registryAccess());
            var loaded = new RecipeProcessor(harness, harness, harness);
            loaded.load(tag, helper.getLevel().registryAccess());
            loaded.sanitize();

            helper.assertTrue(loaded.minimumEnergy() == 16 && loaded.totalWork() == 320,
                    "Sanitize repriced the saved job from the next batch's inputs (" + loaded.minimumEnergy()
                            + " EU/t for " + loaded.totalWork() + " work)");
            helper.assertTrue(loaded.pendingOutputs() != null
                            && loaded.pendingOutputs().inspectionItems(1).get(0).is(Items.COPPER_INGOT),
                    "Sanitize changed the saved job's rolled output");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void sameTickPublicationAndEmptyReloadInvalidateTheRightJob(GameTestHelper helper) {
        var map = map("gt6ce_test_processor_revision", 1, 1, 0, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            var harness = new Harness(map, inventory, helper);
            var processor = new RecipeProcessor(harness, harness, harness);
            inventory.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            var row = new Recipe(new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.DIAMOND)}, null, null, null, 20, 16, 0);
            helper.assertTrue(map.addRecipe(row) == row && processor.evaluation() != null, "Probe did not match");
            map.removeAll(java.util.List.of(row));
            helper.assertTrue(processor.startJob() == RecipeProcessor.StartResult.NO_RECIPE
                            && !inventory.items().getStackInSlot(0).isEmpty(),
                    "A stale positive probe must not consume an input after its row was removed");
            helper.assertTrue(map.addRecipe(row) == row && processor.startJob() == RecipeProcessor.StartResult.STARTED,
                    "A stale negative lookup must not hide the republished row");
            map.removeAll(java.util.List.of(row));
            helper.assertTrue(processor.hasPendingOutputs() && processor.hasJob(), "Removal cancelled a paid job");
            processor.load(new CompoundTag(), helper.getLevel().registryAccess());
            processor.sanitize();
            helper.assertTrue(!processor.hasPendingOutputs() && !processor.hasJob() && processor.minimumEnergy() == 0,
                    "A full reload retained an absent job or its rolled output");
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    private static RecipeMap map(String name, int itemInputs, int itemOutputs, int fluidInputs, int fluidOutputs) {
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(itemInputs, itemOutputs, 0)
                .fluids(fluidInputs, fluidOutputs, 0)
                .build());
    }

    private static RecipeProcessor.Evaluation costed(Recipe recipe) {
        return new RecipeProcessor.Evaluation(recipe, false, 1, new MachineWorkCost.Cost(16, 320));
    }

    /** Minimal host for the processor: a scratch map, its inventory, the test level and an owner. */
    private static final class Harness
            implements RecipeProcessor.Config, RecipeProcessor.IO, RecipeProcessor.Gate {
        private final RecipeMap map;
        private final MachineInventory inventory;
        private final Level level;
        private final BlockEntity owner;

        Harness(RecipeMap map, MachineInventory inventory, GameTestHelper helper) {
            this.map = map;
            this.inventory = inventory;
            this.level = helper.getLevel();
            this.owner = new FurnaceBlockEntity(helper.absolutePos(BlockPos.ZERO), Blocks.FURNACE.defaultBlockState());
            this.owner.setLevel(level);
        }

        public RecipeMap recipeMap() { return map; }
        public boolean searchOutputTanks() { return false; }
        public boolean exclusiveOutputs() { return false; }
        public int parallelLimit() { return 1; }
        public boolean parallelScalesDuration() { return false; }
        public boolean cheapOverclocking() { return false; }
        public boolean usesTimeEnergy() { return false; }
        public int efficiency() { return 10000; }
        public long inputMinimum() { return 1; }
        public long inputMaximum() { return 32; }
        public long nominalEnergyInput() { return 16; }
        public long startupEnergyFor(Recipe recipe) { return 0; }

        public MachineInventory inventory() { return inventory; }
        public Level level() { return level; }
        public BlockEntity owner() { return owner; }
        public ItemStack autocraftingProgram() { return ItemStack.EMPTY; }
        public void setStartupEnergy(long value) {}
        public void clearStartupEnergy() {}
        public void markJobStarted() {}

        public boolean structureComplete() { return true; }
        public boolean switchesAllowRunning() { return true; }
        public boolean recipeStartAllowed() { return true; }
        public boolean lightAllowsStart() { return true; }
    }
}

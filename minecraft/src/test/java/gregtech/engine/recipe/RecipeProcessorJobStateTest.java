package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.BasicMachineParameters;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineControllerKind;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachineRecipeLine;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.DefaultMachineRuntime;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link RecipeProcessor} job-state transitions, long-tank consumption deltas,
 * saved-cost sanitization, revision invalidation, and {@link MachineTanks} surplus reloads.
 */
class RecipeProcessorJobStateTest {
    private static final long LONG_TANK_AMOUNT = 3_000_000_000L;
    private static RegistryAccess lookup;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void machineTanksKeepTaggedSurplusWithoutAdoptingSavedLimits() {
        var changes = new AtomicInteger();
        var tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, stack -> true, changes::incrementAndGet);
        var inventory = new MachineInventory(new MachineItemStore(0, 0, () -> {}), tanks);
        var input = tanks.tool(true);
        var output = tanks.port();
        var legacy = new CompoundTag();
        legacy.putString("FluidName", "minecraft:water");
        legacy.putInt("Amount", 500);
        var data = new CompoundTag();
        data.putString("sample", "tagged");
        legacy.put("Tag", data);
        var water = NbtCompat.readFluid(legacy, lookup);
        assertFalse(water.isPlain(), "legacy fluid kept its tag");
        assertEquals(500, input.fill(water, FluidAction.SIMULATE), "tagged fluid simulates fill");
        assertEquals(0, changes.get(), "simulation caused no change notifications");
        input.fill(water, FluidAction.EXECUTE);
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.LAVA, LONG_TANK_AMOUNT));
        var tag = new CompoundTag();
        inventory.save(tag, lookup);
        tag.getCompound("gt.tanks_input0").putLong("Amount", LONG_TANK_AMOUNT);
        tag.getCompound("gt.tanks_input0").putLong("Capacity", Long.MAX_VALUE);
        tag.getCompound("gt.tanks_output0").putLong("Capacity", 1);
        inventory.load(new CompoundTag(), lookup);
        assertTrue(
                input.getFluidInTank(0).isEmpty() && !inventory.hasFluidOutput(), "full reload cleared missing tanks");
        inventory.load(tag, lookup);
        assertEquals(water.withAmount(LONG_TANK_AMOUNT), output.getFluidInTank(0), "overfull tagged input survived");
        assertEquals(1000, tanks.inputs()[0].baseCapacity(), "saved capacity limit was not adopted");
        assertEquals(0, input.fill(water, FluidAction.EXECUTE), "overfull input refuses more fill");
        assertTrue(tanks.inputs()[1].isEmpty(), "surplus did not spill into another tank");
        assertTrue(output.drain(water, FluidAction.EXECUTE).isEmpty(), "input tank did not become a pipe output");
        assertEquals(2, changes.get(), "reload emitted no observer notifications");
        assertEquals(Long.MAX_VALUE, output.getTankCapacityLong(2), "output tank capacity stayed unbounded");
        assertEquals(1000, output.drain(1000, FluidAction.EXECUTE).amount(), "pipe drain removes 1000 mB");
        assertEquals(LONG_TANK_AMOUNT - 1000, tanks.outputs()[0].getAmount(), "long output was not truncated");
        assertEquals(3, changes.get(), "real drain notified observers");
    }

    @Test
    void jobStartRemovesOnlyTheConsumedFluidFromLongTanks() {
        var map = map("gt6ce_test_processor_fluid_delta", 0, 0, 2, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            inventory.tanksInput()[1].setFluid(FluidAmount.of(Fluids.LAVA, 1), LONG_TANK_AMOUNT);
            var processor = processor(map, inventory);
            var recipe = new Recipe(
                    null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null, 20, 16, 0);

            assertTrue(processor.start(costed(recipe)), "The fixture job was refused");
            // The tank reports a capped int snapshot; overwriting it with the remainder would cut
            // the long contents down to Integer.MAX_VALUE.
            assertEquals(
                    LONG_TANK_AMOUNT - 1000, inventory.tanksInput()[0].getAmount(), "Consumed 1000 mB from long tank");
            assertEquals(LONG_TANK_AMOUNT, inventory.tanksInput()[1].getAmount(), "Unused tank was rewritten");
            assertEquals(Fluids.LAVA, inventory.tanksInput()[1].getFluid().fluid(), "Unused tank fluid changed");
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void fluidConsumptionSpansTanksWithoutTruncatingTheRemainder() {
        var map = map("gt6ce_test_processor_fluid_split", 0, 0, 2, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), 600);
            inventory.tanksInput()[1].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            var processor = processor(map, inventory);
            var recipe = new Recipe(
                    null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null, 20, 16, 0);

            assertTrue(processor.start(costed(recipe)), "The fixture job was refused");
            assertEquals(0, inventory.tanksInput()[0].getAmount(), "The first tank should be drained");
            assertEquals(
                    LONG_TANK_AMOUNT - 400,
                    inventory.tanksInput()[1].getAmount(),
                    "The second tank must keep its exact long remainder");
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void outputTankSourcedInputsKeepTheirLongRemainder() {
        var map = map("gt6ce_test_processor_output_fluid", 0, 0, 0, 2);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksOutput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            inventory.tanksOutput()[1].setFluid(FluidAmount.of(Fluids.LAVA, 1), LONG_TANK_AMOUNT);
            var processor = processor(map, inventory);
            var recipe = new Recipe(
                    null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null, 20, 16, 0);
            var evaluation = new RecipeProcessor.Evaluation(recipe, true, 1, new MachineWorkCost.Cost(16, 320));

            assertTrue(processor.start(evaluation), "The fixture job was refused");
            assertEquals(
                    LONG_TANK_AMOUNT - 1000,
                    inventory.tanksOutput()[0].getAmount(),
                    "Consumed 1000 mB from output tank");
            assertEquals(
                    LONG_TANK_AMOUNT,
                    inventory.tanksOutput()[1].getAmount(),
                    "An output tank the recipe did not use was rewritten");
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void catalystFluidIsRetainedAndRefusedJobsWriteNothing() {
        var map = map("gt6ce_test_processor_fluid_catalyst", 0, 0, 1, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), LONG_TANK_AMOUNT);
            var processor = processor(map, inventory);
            var catalyst = new Recipe(
                            null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null, 20, 16, 0)
                    .withCatalystFluidInputs(0);

            assertTrue(processor.start(costed(catalyst)), "The catalyst fixture job was refused");
            assertEquals(LONG_TANK_AMOUNT, inventory.tanksInput()[0].getAmount(), "A catalyst fluid was consumed");

            inventory.tanksInput()[0].setFluid(FluidAmount.of(Fluids.WATER, 1), 500);
            processor.invalidate();
            var costly = new Recipe(
                    null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 1000)}, null, 20, 16, 0);
            assertFalse(processor.start(costed(costly)), "A job with too little fluid was started");
            assertEquals(500, inventory.tanksInput()[0].getAmount(), "A refused job changed the tank");
            assertFalse(processor.hasJob(), "A refused job kept an active job");
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void sanitizeKeepsTheStartedJobsCostAndRolledOutputs() {
        var map = map("gt6ce_test_processor_saved_cost", 1, 1, 0, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            inventory.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            var processor = processor(map, inventory);
            var started = new Recipe(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.COPPER_INGOT)},
                    null,
                    null,
                    null,
                    20,
                    16,
                    0);
            assertTrue(processor.start(costed(started)), "The fixture job did not start");
            assertNotNull(processor.pendingOutputs(), "The fixture job rolled no output");
            assertEquals(1, processor.pendingOutputs().pendingItemStacks(), "The fixture job rolled 1 stack");

            // Next batch: a different input that a fresh lookup prices at 32 EU/t for 160 work.
            var next = new Recipe(
                    new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                    new ItemStack[] {new ItemStack(Items.DIAMOND)},
                    null,
                    null,
                    null,
                    5,
                    32,
                    0);
            assertSame(next, map.addRecipe(next), "The next-batch row was rejected");
            inventory.items().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
            var repriced = processor(map, inventory).evaluation();
            assertNotNull(repriced, "The fixture did not match the next batch");
            assertNotNull(repriced.cost(), "The fixture did not price the next batch");
            assertEquals(160, repriced.cost().totalWork(), "The fixture cannot tell a repriced job from the saved one");

            var tag = new CompoundTag();
            processor.save(tag, lookup);
            var loaded = processor(map, inventory);
            loaded.load(tag, lookup);
            loaded.sanitize();

            assertEquals(16, loaded.minimumEnergy(), "Sanitize repriced the saved job's minimum energy");
            assertEquals(320, loaded.totalWork(), "Sanitize repriced the saved job's total work");
            assertNotNull(loaded.pendingOutputs(), "Sanitize cleared the saved job's pending outputs");
            assertTrue(
                    loaded.pendingOutputs().inspectionItems(1).get(0).is(Items.COPPER_INGOT),
                    "Sanitize changed the saved job's rolled output");
        } finally {
            RecipeMap.unregister(map);
        }
    }

    @Test
    void sameTickPublicationAndEmptyReloadInvalidateTheRightJob() {
        var map = map("gt6ce_test_processor_revision", 1, 1, 0, 0);
        try {
            var inventory = new MachineInventory(map, 1, () -> {});
            var processor = processor(map, inventory);
            inventory.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            var row = new Recipe(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.DIAMOND)},
                    null,
                    null,
                    null,
                    20,
                    16,
                    0);
            assertSame(row, map.addRecipe(row), "Row registered");
            assertNotNull(processor.evaluation(), "Probe did not match");
            map.removeAll(List.of(row));
            assertEquals(
                    RecipeProcessor.StartResult.NO_RECIPE,
                    processor.startJob(),
                    "A stale positive probe must not start after its row was removed");
            assertFalse(
                    inventory.items().getStackInSlot(0).isEmpty(),
                    "A stale positive probe must not consume an input after its row was removed");
            assertSame(row, map.addRecipe(row), "Row republished");
            assertEquals(
                    RecipeProcessor.StartResult.STARTED,
                    processor.startJob(),
                    "A stale negative lookup must not hide the republished row");
            map.removeAll(List.of(row));
            assertTrue(processor.hasPendingOutputs() && processor.hasJob(), "Removal cancelled a paid job");
            processor.load(new CompoundTag(), lookup);
            processor.sanitize();
            assertFalse(processor.hasPendingOutputs(), "A full reload retained rolled output");
            assertFalse(processor.hasJob(), "A full reload retained an absent job");
            assertEquals(0, processor.minimumEnergy(), "A full reload retained minimum energy");
        } finally {
            RecipeMap.unregister(map);
        }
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

    private static RecipeProcessor processor(RecipeMap map, MachineInventory inventory) {
        var owner = mock(BlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
        var level = mock(Level.class);
        when(owner.getLevel()).thenReturn(level);
        when(owner.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(level.getGameTime()).thenReturn(0L);
        when(level.getRandom()).thenReturn(RandomSource.create(0L));
        var runtime = new DefaultMachineRuntime(owner) {
            @Override
            protected void flushChanges(Set<Change> changes) {}

            @Override
            protected void invalidatePorts() {}
        };
        var casing = new BasicMachineSpec.Casing(new GTMaterial(1, "TestCasing", "TestCasing", 0xFFFFFF), 5.0f, 5.0f);
        var input = new BasicMachineSpec.Energy(EnergyType.EU, 1, 16, 0, new BasicMachineSpec.InputRange(1, 32, true));
        var processing = new BasicMachineSpec.Processing(1, 10000, false, false, false, false, 0, false, false);
        var layout = new BasicMachineSpec.Layout(
                MachineControllerKind.BASIC,
                FaceConfig.builder().build(),
                List.of(),
                new BasicMachineParameters.IoPorts(null, null, null, null),
                List.of(),
                false,
                false);
        var spec = new BasicMachineSpec("test", "gt6ce", "test", casing, map, input, processing, layout, null);
        var energy = new MachineEnergyPort(
                runtime.context(), () -> Direction.NORTH, () -> false, spec::energyInMax, input, 0, null);
        var line = new MachineRecipeLine(
                runtime.context(),
                spec,
                inventory,
                energy,
                new ControlPanel.Activity(),
                MachineRecipeLine.Rules.standard(),
                false,
                () -> {});
        runtime.seal();
        return line.processor();
    }
}

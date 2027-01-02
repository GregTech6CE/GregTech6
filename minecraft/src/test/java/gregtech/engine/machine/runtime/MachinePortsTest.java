package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.menu.SlotInput;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MachinePortsTest {
    private final PartContext context = mock(PartContext.class);
    private final MachineTanks tanks = new MachineTanks(1, 2, 1000, 1000, stack -> true, () -> {});
    private final MachineInventory inventory = new MachineInventory(new MachineItemStore(1, 1, () -> {}), tanks);
    private final FaceConfig faces =
            FaceConfig.builder().fluidOut(FaceConfig.BOTTOM).build();

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    MachinePortsTest() {
        var owner = mock(BlockEntity.class);
        var level = mock(Level.class);
        when(context.owner()).thenReturn(owner);
        when(owner.getLevel()).thenReturn(level);
        when(context.canRead()).thenReturn(true);
    }

    @Test
    void manualMenuClicksUseThePhysicalSlotPredicate() {
        var inputs = new MachineItemStore.DedicatedInputs("manual", 1, stack -> stack.is(Items.BOOK), false);
        var store = new MachineItemStore(1, 1, inputs, () -> {});
        store.setInputFilter(stack -> stack.is(Items.IRON_INGOT));
        var regular = new SlotInput(store, 0, 0, 0);
        var dedicated = new SlotInput(store, 1, 0, 0);
        var book = new ItemStack(Items.BOOK);
        var iron = new ItemStack(Items.IRON_INGOT);
        assertFalse(regular.mayPlace(book));
        assertTrue(regular.mayPlace(iron));
        assertFalse(regular.mayPlace(new ItemStack(Items.DIRT)));
        assertFalse(store.view().insertItem(0, new ItemStack(Items.DIRT), false).isEmpty());
        assertFalse(dedicated.mayPlace(iron));
        assertTrue(dedicated.mayPlace(book));
        assertFalse(store.view().isItemValid(1, book));
    }

    @Test
    void cachedAutomationViewSharesSlotPolicyAndNotifiesOnlyOnCommit() {
        var changes = new AtomicInteger();
        var store = new MachineItemStore(2, 1, changes::incrementAndGet);
        var view = store.view();
        var iron = new ItemStack(Items.IRON_INGOT);
        store.setStackInSlot(1, iron.copy());
        assertFalse(store.acceptsAutomaticInput(0, iron, item -> true));
        assertTrue(store.acceptsAutomaticInput(1, iron, item -> true));
        assertFalse(store.acceptsAutomaticInput(1, iron, item -> false));

        store.setEmptyInputsOnly(() -> true);
        assertSame(iron, view.insertItem(1, iron, true));
        assertSame(iron, view.insertItem(1, iron, false));
        store.setEmptyInputsOnly(() -> false);
        assertTrue(view.insertItem(1, iron, true).isEmpty());
        assertEquals(1, changes.get());
        assertTrue(view.insertItem(1, iron, false).isEmpty());
        assertEquals(2, changes.get());
        assertEquals(2, store.getStackInSlot(1).getCount());
    }

    @Test
    void saveSlicesCannotOverwriteEachOther() {
        var inputs = new MachineItemStore.DedicatedInputs("manual", 1, stack -> stack.is(Items.BOOK), false);
        var store = new MachineItemStore(1, 1, inputs, () -> {});
        var tag = new CompoundTag();
        assertThrows(IllegalArgumentException.class, () -> store.save(tag, "manual", null));
        assertTrue(tag.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> store.load(tag, "manual", null));
    }

    @Test
    void manualInputsUseOneSlotOrderButKeepSeparateSaveKeys() {
        var dedicated = new MachineItemStore.DedicatedInputs("manual", 2, stack -> stack.is(Items.BOOK), false);
        var store = new MachineItemStore(1, 1, dedicated, () -> {});
        var inventory = new MachineInventory(store, tanks);
        var book = new ItemStack(Items.BOOK);
        assertFalse(store.isItemValid(0, book));
        assertTrue(store.insertItem(2, book, false).isEmpty());
        assertFalse(store.view().isItemValid(2, book));
        assertSame(book, store.view().insertItem(1, book, false));
        assertTrue(store.view().getStackInSlot(2).isEmpty());
        assertFalse(store.acceptsAutomaticInput(1, book, stack -> true));
        assertEquals(3, inventory.inputCount());
        assertTrue(inventory.matchingInputItems().get(2).is(Items.BOOK));
        store.setStackInSlot(3, new ItemStack(Items.GOLD_INGOT));
        assertTrue(store.view().extractItem(3, 1, true).is(Items.GOLD_INGOT));

        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var tag = new CompoundTag();
        store.save(tag, "main", lookup);
        for (var key : new String[] {"main", "manual"}) {
            var data = tag.getCompound(key);
            assertEquals(2, data.getInt("Size"));
            assertEquals(
                    1, data.getList("Items", Tag.TAG_COMPOUND).getCompound(0).getInt("Slot"));
            data.putInt("Size", 8);
        }
        store.load(new CompoundTag(), "main", lookup);
        assertTrue(inventory.matchingSlots().stream().allMatch(ItemStack::isEmpty));
        store.load(tag, "main", lookup);
        var drops = BlockContents.take(store);
        assertEquals(4, drops.length);
        assertTrue(drops[2].is(Items.BOOK));
        assertTrue(drops[3].is(Items.GOLD_INGOT));
        assertTrue(inventory.matchingSlots().stream().allMatch(ItemStack::isEmpty));
    }

    @Test
    void physicalOutputsAndInvalidIndicesRejectInsertionAtQueryTime() {
        var slots = inventory.items();
        var stack = new ItemStack(Items.IRON_INGOT, 2);
        for (int slot : new int[] {slots.inputCount(), -1, slots.getSlots()}) {
            assertFalse(slots.isItemValid(slot, stack));
            assertSame(stack, slots.insertItem(slot, stack, true));
            assertSame(stack, slots.insertItem(slot, stack, false));
        }
        assertTrue(slots.isItemValid(0, stack));
    }

    @Test
    void itemProbesBorrowTheSlotButSimulatedExtractionIsIndependent() {
        var ports = new MachinePorts(context, inventory, faces, () -> Direction.NORTH, item -> true, () -> true, null);
        var stack = new ItemStack(Items.IRON_INGOT, 2);
        inventory.items().setStackInSlot(1, stack);
        var view = ports.structureItems(Role.ITEM_IO);
        assertSame(stack, view.getStackInSlot(1));
        var offer = view.extractItem(1, 2, true);
        assertEquals(2, offer.getCount());
        offer.shrink(1);
        assertEquals(2, stack.getCount());
        when(context.canRead()).thenReturn(false);
        assertTrue(view.getStackInSlot(1).isEmpty());
    }

    @Test
    void roleAndToolAccessDoNotOpenUnsidedAutomation() {
        var ports = new MachinePorts(context, inventory, faces, () -> Direction.NORTH, item -> true, () -> true, null);
        assertNull(ports.itemCapability(null));
        assertNull(ports.fluidCapability(null));
        assertNull(ports.structureTank(Role.CASING, 0));
        assertNull(ports.structureTank(Role.ITEM_IO, 0));
        assertEquals(1, ports.structureTank(Role.FLUID_INPUT, 0).getTanks());
        assertEquals(2, ports.structureItems(Role.ITEM_IO).getSlots());
        var funnel = ports.fluidToolHandler(Direction.UP, true);
        assertEquals(1, funnel.getTanks());
        var water = FluidAmount.of(Fluids.WATER, 100);
        assertEquals(100, funnel.fill(water, SIMULATE));
        assertEquals(0, funnel.fill(water, EXECUTE));
        when(context.canRead()).thenReturn(false);
        assertEquals(0, funnel.getTanks());
        when(context.canRead()).thenReturn(true);
        var legacy = new MachinePorts(
                context,
                inventory,
                faces,
                () -> Direction.NORTH,
                item -> true,
                () -> true,
                null,
                MachinePorts.Access.UNSIDED);
        assertEquals(2, legacy.itemCapability(null).getSlots());
        assertEquals(3, legacy.fluidCapability(null).getTanks());
    }

    @Test
    void aReadOnlyFaceMayQuoteButNeverCommitItemsOrFluids() {
        var ports = new MachinePorts(
                context, inventory, FaceConfig.ALL_SIDES, () -> Direction.NORTH, item -> true, () -> true, null);
        var items = ports.itemCapability(Direction.EAST);
        var fluids = ports.fluidCapability(Direction.EAST);
        var iron = new ItemStack(Items.IRON_INGOT);
        var water = FluidAmount.of(Fluids.WATER, 100);
        inventory.items().setStackInSlot(1, iron.copy());
        tanks.outputs()[0].setFluid(water);
        when(context.revalidate()).thenReturn(true);
        assertTrue(items.isItemValid(0, iron));
        assertTrue(items.insertItem(0, iron, true).isEmpty());
        assertEquals(1, items.extractItem(1, 1, true).getCount());
        assertEquals(100, fluids.fill(water, SIMULATE));
        assertEquals(water, fluids.drain(100, SIMULATE));
        assertEquals(water, ports.structureTank(Role.FLUID_OUTPUT, 1).drain(water, SIMULATE));
        assertEquals(1, items.insertItem(0, iron, false).getCount());
        assertTrue(items.extractItem(1, 1, false).isEmpty());
        assertEquals(0, fluids.fill(water, EXECUTE));
        assertTrue(fluids.drain(100, EXECUTE).isEmpty());
        assertTrue(fluids.drain(water, EXECUTE).isEmpty());
        assertEquals(water, tanks.outputs()[0].getFluid());
        verify(context, never()).revalidate();
    }

    @Test
    void rotationDuringAdmissionRejectsTheCurrentInsertWithoutRepeatingTheSlotPredicate() {
        var facing = new AtomicReference<>(Direction.NORTH);
        var checks = new AtomicInteger();
        inventory.items().setInputFilter(stack -> checks.incrementAndGet() == 1);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        var ports = new MachinePorts(
                context,
                inventory,
                FaceConfig.builder().itemIn(FaceConfig.FRONT).build(),
                facing::get,
                stack -> {
                    facing.set(Direction.SOUTH);
                    return true;
                },
                () -> true,
                null);
        var north = ports.itemCapability(Direction.NORTH);
        var iron = new ItemStack(Items.IRON_INGOT, 16);
        assertEquals(16, north.insertItem(0, iron, false).getCount());
        assertTrue(inventory.items().getStackInSlot(0).isEmpty());
        assertEquals(1, checks.get());
        assertEquals(0, north.getSlots());
        assertNull(ports.itemCapability(Direction.NORTH));
        checks.set(0);
        assertTrue(
                ports.itemCapability(Direction.SOUTH).insertItem(0, iron, false).isEmpty());
        assertEquals(16, inventory.items().getStackInSlot(0).getCount());
        assertEquals(1, checks.get());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void admissionCannotFillAnUnloadedMachineThroughEitherInlet(boolean tool) {
        var owner = mock(BlockEntity.class);
        MachineRuntimeTest.serverLevel(owner);
        var runtime = new RecordingRuntime(owner);
        runtime.seal();
        runtime.attach();
        var storage = new MachineTanks(
                1,
                0,
                1000,
                0,
                stack -> {
                    runtime.suspend();
                    return true;
                },
                () -> {});
        var ports = new MachinePorts(
                runtime.context(),
                new MachineInventory(inventory.items(), storage),
                FaceConfig.ALL_SIDES,
                () -> Direction.NORTH,
                item -> true,
                () -> true,
                null);
        var inlet = tool ? ports.tool(true) : ports.fluidCapability(Direction.NORTH);
        assertEquals(0, inlet.fill(FluidAmount.of(Fluids.WATER, 1000), EXECUTE));
        assertEquals(0, storage.inputs()[0].getAmount());
        assertEquals(0, inlet.getTanks());
        assertFalse(runtime.context().canMutate());
    }

    @Test
    void dynamicCapacityCanCloseTheOriginalFaceEvenForAnExistingFluid() {
        var facing = new AtomicReference<>(Direction.NORTH);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        var ports = new MachinePorts(
                context,
                inventory,
                FaceConfig.builder().fluidIn(FaceConfig.FRONT).build(),
                facing::get,
                item -> true,
                () -> true,
                null);
        var water = FluidAmount.of(Fluids.WATER, 250);
        tanks.inputs()[0].setFluid(water);
        tanks.inputs()[0].setAdjustableCapacity(
                key -> {
                    facing.set(Direction.SOUTH);
                    return 2000;
                },
                1);
        var north = ports.fluidCapability(Direction.NORTH);
        assertEquals(0, north.fill(water, EXECUTE));
        assertEquals(water, tanks.inputs()[0].getFluid());
        assertEquals(0, north.getTanks());
    }

    @Test
    void aFillQuoteCannotOverwriteChangesOrSpendTheSameAllowanceTwice() {
        var tank = new FluidTankGT(1000);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var checks = new AtomicInteger();
        tank.setAdjustableCapacity(
                key -> {
                    checks.incrementAndGet();
                    return 1000;
                },
                1);
        var quote = tank.planFill(water);
        assertEquals(1000, quote.amount());
        assertEquals(300, quote.commit(300));
        assertFalse(quote.valid());
        assertEquals(0, quote.commit(300));
        assertEquals(1, checks.get());
        var resized = tank.planFill(water);
        tank.setCapacity(500);
        assertEquals(0, resized.commit(200));
        assertEquals(300, tank.getAmount());
        tank.setAdjustableCapacity(
                key -> {
                    tank.setFluid(FluidAmount.of(Fluids.LAVA, 50));
                    return 1000;
                },
                1);
        assertEquals(0, tank.fill(water, EXECUTE));
        assertEquals(FluidAmount.of(Fluids.LAVA, 50), tank.getFluid());
    }

    @Test
    void amountDrainSkipsBlockedOutputAndCommitsOnlyTheAllowedTank() {
        var covers = mock(PanelCoverHost.class);
        var ports =
                new MachinePorts(context, inventory, faces, () -> Direction.NORTH, item -> true, () -> true, covers);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.LAVA, 100));
        tanks.outputs()[1].setFluid(FluidAmount.of(Fluids.WATER, 100));
        var drain = ports.fluidCapability(Direction.DOWN);
        try (var gate = mockStatic(ComponentCoverAccess.class)) {
            gate.when(() -> ComponentCoverAccess.allowsFluid(eq(covers), eq(Direction.DOWN), any(), eq(false)))
                    .thenAnswer(call -> call.<FluidAmount>getArgument(2).fluid() == Fluids.WATER);
            assertEquals(Fluids.WATER, drain.drain(50, SIMULATE).fluid());
            assertEquals(100, tanks.outputs()[1].getAmount());
            assertEquals(Fluids.WATER, drain.drain(50, EXECUTE).fluid());
            assertEquals(100, tanks.outputs()[0].getAmount());
            assertEquals(50, tanks.outputs()[1].getAmount());
        }
    }
}

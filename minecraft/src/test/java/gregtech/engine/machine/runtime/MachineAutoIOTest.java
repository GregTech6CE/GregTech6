package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.engine.machine.MachineAutoIO.Routes.NONE;
import static gregtech.testcompat.TestGameCompat.taggedWater;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.StructurePorts;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.cover.ComponentCoverAccessTestAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.machine.MachineAutoIOTestAccess;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.TransferSource;
import gregtech.engine.multiblock.BoundMachinePort;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.StructureOutputsTestAccess;
import gregtech.engine.multiblock.StructurePortHandlers;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLevelData;
import gregtech.engine.multiblock.tracking.StructureWatchIndex;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class MachineAutoIOTest {
    private TestOwner owner;
    private RecordingRuntime runtime;
    private TestNeighbor neighbor;
    private ServerLevel level;
    private BlockPos pos;
    private MachineItemStore items;
    private MachineTanks tanks;
    private boolean formed;
    private MachinePorts ports;
    private RecordingFluidHandler fluids;
    private GTFluidHandler source;
    private RecordingItemHandler stacks;
    private GTItemHandler itemSource;
    private GTItemHandler relayItemTarget;
    private GTFluidHandler relayFluidTarget;
    private Direction relayFace;
    private Direction facing;
    private EnumSet<Transfer> enabled;
    private MachineAutoIO io;
    private AtomicInteger ownerChunkLookups;
    private AtomicInteger ownerEntityLookups;
    private BlockEntity ownerSlotEntity;
    private List<ItemStack> poppedResources;
    private List<ItemStack> droppedContents;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @BeforeEach
    void configure() {
        pos = BlockPos.ZERO.east();
        owner = new TestOwner(BlockPos.ZERO);
        neighbor = new TestNeighbor(pos);
        ownerSlotEntity = owner;
        ownerChunkLookups = new AtomicInteger();
        ownerEntityLookups = new AtomicInteger();
        level = createServerLevel();
        owner.setLevel(level);
        neighbor.setLevel(level);
        runtime = new RecordingRuntime(owner);
        items = new MachineItemStore(
                1,
                1,
                new MachineItemStore.DedicatedInputs("bottles", 1, stack -> stack.is(Items.POTION), true),
                () -> {});
        tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, fluid -> true, () -> {});
        formed = true;
        ports = new MachinePorts(
                runtime.context(),
                new MachineInventory(items, tanks),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> true,
                () -> formed,
                null,
                MachinePorts.Access.UNSIDED);
        fluids = new RecordingFluidHandler();
        source = fluids;
        stacks = new RecordingItemHandler();
        itemSource = stacks;
        relayItemTarget = null;
        relayFluidTarget = null;
        relayFace = WEST;
        facing = NORTH;
        enabled = EnumSet.allOf(Transfer.class);
        poppedResources = new ArrayList<>();
        droppedContents = new ArrayList<>();
        runtime.seal();
        runtime.attach();
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(neighbor);
        configureIO(ports);
    }

    private ServerLevel createServerLevel() {
        var world = mock(ServerLevel.class, withSettings().extraInterfaces(StructureLevelData.class));
        var server = mock(MinecraftServer.class);
        when(world.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        when(((StructureLevelData) world).gt$structureData()).thenReturn(new StructureWatchIndex.WorldData());
        when(world.hasChunkAt(BlockPos.ZERO)).thenAnswer(call -> {
            ownerChunkLookups.incrementAndGet();
            return true;
        });
        when(world.getBlockEntity(BlockPos.ZERO)).thenAnswer(call -> {
            ownerEntityLookups.incrementAndGet();
            return ownerSlotEntity;
        });
        return world;
    }

    private void resetOwnerLookups() {
        ownerChunkLookups.set(0);
        ownerEntityLookups.set(0);
    }

    private void configureIO(MachinePorts configured) {
        io = MachineAutoIOTestAccess.create(configured, enabled::contains, new MachineAutoIOTestAccess.Peers() {
            @Override
            public @Nullable GTItemHandler adjacentItems(BlockEntity entity, Direction face) {
                return !owner.isRemoved() && entity == neighbor && (face == WEST || face == UP) ? itemSource : null;
            }

            @Override
            public @Nullable GTItemHandler liveItems(BlockEntity entity, Direction face) {
                return entity == neighbor && (face == WEST || face == UP) ? itemSource : null;
            }

            @Override
            public @Nullable GTFluidHandler adjacentFluids(BlockEntity entity, Direction face) {
                return !owner.isRemoved() && entity == neighbor && face == WEST ? source : null;
            }

            @Override
            public @Nullable GTFluidHandler liveFluids(BlockEntity entity, Direction face) {
                return entity == neighbor && (face == WEST || face == UP) ? source : null;
            }

            @Override
            public void popResource(BlockEntity host, ItemStack remainder) {
                poppedResources.add(remainder.copy());
            }

            @Override
            public void dropContents(BlockEntity host, MachineItemStore store) {
                for (var stack : BlockContents.take(store)) {
                    if (!stack.isEmpty()) droppedContents.add(stack);
                }
            }
        });
    }

    private CapabilityRelayBlockEntity relayToNeighbor() {
        var relay =
                new CapabilityRelayBlockEntity(BlockEntityType.BEACON, pos.east(), Blocks.BEACON.defaultBlockState()) {
                    @Override
                    protected Target target(Direction side) {
                        return new Target(pos, relayFace);
                    }

                    @Override
                    protected @Nullable GTItemHandler lookupItemHandler(BlockEntity entity, Direction side) {
                        return entity == neighbor && side == WEST ? relayItemTarget : null;
                    }

                    @Override
                    protected @Nullable GTFluidHandler lookupFluidHandler(BlockEntity entity, Direction side) {
                        return entity == neighbor && side == WEST ? relayFluidTarget : null;
                    }
                };
        when(level.hasChunkAt(pos.east())).thenReturn(true);
        when(level.getBlockEntity(pos.east())).thenReturn(relay);
        relay.seal();
        relay.setLevel(level);
        relay.onLoad();
        return relay;
    }

    private static final class TestOwner extends BlockEntity implements PanelCoverHost {
        private final PanelCoverRuntime panels = new PanelCoverRuntime(this);
        int changedCalls;

        TestOwner(BlockPos pos) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
        }

        @Override
        public void setChanged() {
            changedCalls++;
        }

        @Override
        public ItemStack getCover(Direction side) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean attachCover(Direction side, ItemStack stack) {
            return false;
        }

        @Override
        public ItemStack removeCover(Direction side) {
            return ItemStack.EMPTY;
        }

        @Override
        public PanelCoverRuntime panels() {
            return panels;
        }
    }

    private static final class TestNeighbor extends BlockEntity implements BoundMachinePort {
        boolean boundToOwner;

        TestNeighbor(BlockPos pos) {
            super(BlockEntityType.BEACON, pos, Blocks.BEACON.defaultBlockState());
        }

        @Override
        public boolean isBoundTo(BlockPos owner) {
            return boundToOwner && BlockPos.ZERO.equals(owner);
        }
    }

    private static class RecordingFluidHandler implements GTFluidHandler {
        int tankCount;
        IntFunction<FluidAmount> tankFluid = i -> FluidAmount.EMPTY;
        ToIntBiFunction<FluidAmount, FluidAction> onFill = (stack, action) -> 0;
        BiFunction<FluidAmount, FluidAction, FluidAmount> onDrainStack =
                (stack, action) -> action == SIMULATE ? stack : FluidAmount.EMPTY;
        BiFunction<Integer, FluidAction, FluidAmount> onDrainAmount = (amount, action) -> FluidAmount.EMPTY;
        final List<FluidAmount> simulatedFills = new ArrayList<>();
        final List<FluidAmount> executedFills = new ArrayList<>();
        final List<FluidAmount> simulatedDrains = new ArrayList<>();
        final List<FluidAmount> executedDrains = new ArrayList<>();

        void setTanks(FluidAmount... contents) {
            tankCount = contents.length;
            tankFluid = index -> index >= 0 && index < contents.length ? contents[index] : FluidAmount.EMPTY;
        }

        @Override
        public int getTanks() {
            return tankCount;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tankFluid.apply(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return 1000;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return true;
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (action == SIMULATE) simulatedFills.add(resource);
            else executedFills.add(resource);
            return onFill.applyAsInt(resource, action);
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (action == SIMULATE) simulatedDrains.add(resource);
            else executedDrains.add(resource);
            return onDrainStack.apply(resource, action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return onDrainAmount.apply(maxDrain, action);
        }
    }

    private static final class RebindingFluidHandler extends RecordingFluidHandler implements TransferSource.Fluids {
        private final Supplier<Object> ownerSupplier;
        int ownerChecks;

        RebindingFluidHandler(Supplier<Object> ownerSupplier) {
            this.ownerSupplier = ownerSupplier;
        }

        @Override
        public Object transferOwner() {
            ownerChecks++;
            return ownerSupplier.get();
        }
    }

    @FunctionalInterface
    private interface InsertFn {
        ItemStack apply(int slot, ItemStack stack, boolean simulate);
    }

    @FunctionalInterface
    private interface ExtractFn {
        ItemStack apply(int slot, int amount, boolean simulate);
    }

    private static final class RecordingItemHandler implements GTItemHandler {
        int slotCount;
        IntFunction<ItemStack> slotStack = i -> ItemStack.EMPTY;
        InsertFn onInsert = (slot, stack, simulate) -> stack;
        ExtractFn onExtract = (slot, amount, simulate) -> ItemStack.EMPTY;
        int interactions;
        final List<Integer> simulatedInserts = new ArrayList<>();
        final List<Integer> executedInserts = new ArrayList<>();
        final List<Integer> simulatedExtracts = new ArrayList<>();
        final List<Integer> executedExtracts = new ArrayList<>();

        @Override
        public int getSlots() {
            interactions++;
            return slotCount;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            interactions++;
            return slotStack.apply(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            interactions++;
            if (simulate) simulatedInserts.add(slot);
            else executedInserts.add(slot);
            return onInsert.apply(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            interactions++;
            if (simulate) simulatedExtracts.add(slot);
            else executedExtracts.add(slot);
            return onExtract.apply(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            interactions++;
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            interactions++;
            return true;
        }
    }

    private static final class FakePortOwner implements MultiblockPortOwner {
        GTItemHandler items;
        GTFluidHandler fluids;

        @Override
        public boolean isStructureOk() {
            return true;
        }

        @Override
        public GTItemHandler portItems(MultiblockLayout.Role role) {
            return items;
        }

        @Override
        public GTFluidHandler portFluids(MultiblockLayout.Role role) {
            return fluids;
        }
    }

    private static final class SourcePort {
        final FakePortOwner first = new FakePortOwner();
        final FakePortOwner second = new FakePortOwner();
        FakePortOwner current = first;

        StructurePortHandlers.View view() {
            return new StructurePortHandlers.View(
                    current, MultiblockLayout.Role.ITEM_FLUID_IO, StructurePorts.DEFAULT, MachineFace.FRONT);
        }
    }

    @Test
    void onlyCommittedFillsCheckIdentityAndALostOwnerCannotCommitAfterExtraction() {
        var input = ports.fluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 100);
        resetOwnerLookups();
        assertEquals(100, input.fill(water, SIMULATE));
        assertTrue(input.getFluidInTank(0).isEmpty());
        assertEquals(0, ownerChunkLookups.get());
        assertEquals(0, ownerEntityLookups.get());
        assertEquals(100, input.fill(water, EXECUTE));
        assertEquals(100, input.getFluidInTank(0).amount());
        assertEquals(1, ownerChunkLookups.get());
        assertEquals(1, ownerEntityLookups.get());

        fluids.setTanks(water);
        fluids.onDrainStack = (stack, action) -> {
            if (action == SIMULATE) return stack;
            ownerSlotEntity = neighbor;
            return water;
        };
        fluids.onFill = (stack, action) -> action == EXECUTE && water.equals(stack) ? 100 : 0;
        io.inputFluids(EAST);
        assertEquals(List.of(water), fluids.executedFills);
        assertEquals(100, tanks.inputs()[0].getAmount());
        assertEquals(0, input.getTanks());
        assertEquals(0, input.fill(water, EXECUTE));
    }

    private enum PortWrite {
        INSERT,
        EXTRACT,
        FILL,
        DRAIN_STACK,
        DRAIN_AMOUNT,
        STRUCTURE_TANK,
        FUNNEL,
        TAP
    }

    @ParameterizedTest
    @EnumSource(PortWrite.class)
    void firstWriteAfterSilentReplacementRejectsAndRevokesCachedRecipeViews(PortWrite write) {
        var stack = new ItemStack(Items.IRON_INGOT, 3);
        var water = FluidAmount.of(Fluids.WATER, 100);
        items.setStackInSlot(items.inputCount(), stack.copy());
        tanks.outputs()[0].setFluid(water);
        var slots = ports.itemCapability(EAST);
        var pipe = ports.fluidCapability(EAST);
        var tank = ports.structureTank(MultiblockLayout.Role.ITEM_FLUID_IO, 2);
        var funnel = ports.tool(true);
        var tap = ports.tool(false);
        resetOwnerLookups();
        assertTrue(slots.insertItem(0, stack, true).isEmpty());
        assertEquals(3, slots.extractItem(items.inputCount(), 3, true).getCount());
        assertEquals(100, pipe.fill(water, SIMULATE));
        assertEquals(water, pipe.drain(water, SIMULATE));
        assertEquals(water, pipe.drain(100, SIMULATE));
        assertEquals(water, tank.drain(100, SIMULATE));
        assertEquals(100, funnel.fill(water, SIMULATE));
        assertEquals(water, tap.drain(100, SIMULATE));
        assertEquals(0, ownerChunkLookups.get());
        assertEquals(0, ownerEntityLookups.get());

        ownerSlotEntity = neighbor;
        switch (write) {
            case INSERT -> assertEquals(3, slots.insertItem(0, stack, false).getCount());
            case EXTRACT ->
                assertTrue(slots.extractItem(items.inputCount(), 3, false).isEmpty());
            case FILL -> assertEquals(0, pipe.fill(water, EXECUTE));
            case DRAIN_STACK -> assertTrue(pipe.drain(water, EXECUTE).isEmpty());
            case DRAIN_AMOUNT -> assertTrue(pipe.drain(100, EXECUTE).isEmpty());
            case STRUCTURE_TANK -> assertTrue(tank.drain(100, EXECUTE).isEmpty());
            case FUNNEL -> assertEquals(0, funnel.fill(water, EXECUTE));
            case TAP -> assertTrue(tap.drain(100, EXECUTE).isEmpty());
        }
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(3, items.getStackInSlot(items.inputCount()).getCount());
        assertTrue(tanks.inputs()[0].isEmpty());
        assertEquals(water, tanks.outputs()[0].getFluid());
        assertEquals(0, slots.getSlots());
        assertEquals(0, pipe.getTanks());
        assertEquals(0, tap.getTanks());
        assertEquals(1, ownerChunkLookups.get());
        assertEquals(1, ownerEntityLookups.get());
    }

    @Test
    void itemRelayBorrowsTheCurrentStackRatherThanCachingOrCopyingIt() {
        var view = relayToNeighbor().resolveItemCapability(EAST);
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        relayItemTarget = raw;
        assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
        raw.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
    }

    @Test
    void aRelayCannotExtractAfterTheItemProbeReplacesIt() {
        var relay = relayToNeighbor();
        var view = relay.resolveItemCapability(EAST);
        var iron = new ItemStack(Items.IRON_INGOT);
        stacks.slotCount = 1;
        stacks.slotStack = slot -> {
            when(level.getBlockEntity(relay.getBlockPos())).thenReturn(neighbor);
            return iron;
        };
        stacks.onExtract = (slot, amount, simulate) -> iron;
        relayItemTarget = stacks;
        assertTrue(view.extractItem(0, 1, false).isEmpty());
        assertTrue(stacks.executedExtracts.isEmpty());
        assertEquals(0, view.getSlots());
    }

    @Test
    void aRelayCannotDrainAfterTheFluidProbeReplacesIt() {
        var relay = relayToNeighbor();
        var view = relay.resolveGTFluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        fluids.onDrainAmount = (amount, action) -> {
            if (action == SIMULATE && amount == 500) {
                when(level.getBlockEntity(relay.getBlockPos())).thenReturn(neighbor);
                return water;
            }
            return FluidAmount.EMPTY;
        };
        fluids.onDrainStack = (stack, action) -> water;
        relayFluidTarget = fluids;
        assertTrue(view.drain(500, EXECUTE).isEmpty());
        assertTrue(fluids.executedDrains.isEmpty());
        assertEquals(0, view.getTanks());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRelayWillNotDrainTheOldTargetAfterItsRouteChanges(boolean replace) {
        var view = relayToNeighbor().resolveGTFluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        fluids.onDrainAmount = (amount, action) -> {
            if (action == SIMULATE && amount == 500) {
                if (replace) when(level.getBlockEntity(pos)).thenReturn(owner);
                else relayFace = UP;
                return water;
            }
            return FluidAmount.EMPTY;
        };
        fluids.onDrainStack = (stack, action) -> water;
        relayFluidTarget = fluids;
        assertTrue(view.drain(500, EXECUTE).isEmpty());
        assertTrue(fluids.executedDrains.isEmpty());
    }

    @Test
    void aProxyReplacedWhileRecheckingItsOwnerIsNotAValidSource() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var calls = new AtomicInteger();
        var proxy = new RebindingFluidHandler(() -> {
            if (calls.incrementAndGet() >= 2) when(level.getBlockEntity(pos)).thenReturn(owner);
            return neighbor;
        });
        proxy.setTanks(water);
        proxy.onDrainStack = (stack, action) -> water;
        source = proxy;
        io.inputFluids(EAST);
        assertEquals(2, proxy.ownerChecks);
        assertTrue(proxy.executedDrains.isEmpty());
    }

    @Test
    void nativeItemViewForwardsBorrowedStacksOnlyWhileReadable() {
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var readable = new AtomicBoolean(true);
        var view =
                NativeMachinePorts.items(readable::get, () -> true, side -> raw).view(EAST);
        assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
        readable.set(false);
        assertTrue(view.getStackInSlot(0).isEmpty());
    }

    @Test
    void routesRespectOrderLiveSwitchesAndRemovalBetweenSteps() {
        var calls = new ArrayList<String>();
        var routes = new MachineAutoIO.Routes(
                () -> calls.add("pull"), () -> calls.add("push"),
                () -> calls.add("fill"), () -> calls.add("drain"));
        io.run(routes);
        assertEquals(List.of("pull", "push", "fill", "drain"), calls);
        calls.clear();
        enabled.remove(Transfer.ITEM_INPUT);
        var custom = routes.withOutputs(
                () -> {
                    calls.add("outlet");
                    io.run(routes);
                    owner.setRemoved();
                },
                routes.fluidOutput());
        io.run(custom);
        io.run(custom);
        assertEquals(List.of("outlet"), calls);
    }

    @Test
    void failedReceiverUnlocksAndOnlyRealReceiptsAreSpentOnce() {
        var output = tanks.outputs()[0];
        output.setFluid(FluidAmount.of(Fluids.WATER, 3_000_000_000L));
        var offer = FluidAmount.of(Fluids.WATER, 500);
        var passive = ports.fluidCapability(EAST);
        var executeCalls = new AtomicInteger();
        fluids.onFill = (stack, action) -> {
            if (action == SIMULATE) return 500;
            assertEquals(offer, stack);
            if (executeCalls.incrementAndGet() == 1) return 501;
            io.outputFluids(EAST);
            assertTrue(passive.drain(500, EXECUTE).isEmpty());
            return 125;
        };
        assertThrows(IllegalStateException.class, () -> io.outputFluids(EAST));
        assertEquals(3_000_000_000L, output.getAmount());
        io.outputFluids(EAST);
        assertEquals(List.of(offer, offer), fluids.executedFills);
        assertEquals(2_999_999_875L, output.getAmount());
        assertEquals(offer, passive.drain(500, SIMULATE));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aSourceProbeCanReplaceTheMachineBeforeAnyInputIsTaken(boolean fluid) {
        if (fluid) {
            fluids.tankCount = 1;
            fluids.tankFluid = index -> {
                ownerSlotEntity = neighbor;
                return FluidAmount.of(Fluids.WATER, 500);
            };
            fluids.onDrainStack = (stack, action) -> action == SIMULATE ? stack : FluidAmount.EMPTY;
            io.inputFluids(EAST);
            assertTrue(fluids.executedDrains.isEmpty());
        } else {
            stacks.slotCount = 1;
            stacks.slotStack = slot -> {
                ownerSlotEntity = neighbor;
                return new ItemStack(Items.IRON_INGOT);
            };
            stacks.onExtract = (slot, amount, simulate) -> ItemStack.EMPTY;
            io.inputItems(EAST);
            assertTrue(stacks.executedExtracts.isEmpty());
        }
        assertFalse(runtime.context().canRead());
    }

    @ParameterizedTest
    @EnumSource(
            value = Transfer.class,
            names = {"ITEM_OUTPUT", "FLUID_OUTPUT"})
    void disablingAnOutputDuringSimulationPreventsDelivery(Transfer transfer) {
        if (transfer == Transfer.ITEM_OUTPUT) {
            items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT, 3));
            stacks.slotCount = 1;
            stacks.onInsert = (slot, stack, simulate) -> {
                if (simulate && slot == 0) {
                    enabled.remove(transfer);
                    return ItemStack.EMPTY;
                }
                return stack;
            };
            io.outputItems(EAST);
            assertEquals(List.of(0), stacks.simulatedInserts);
            assertTrue(stacks.executedInserts.isEmpty());
            assertEquals(3, items.getStackInSlot(items.inputCount()).getCount());
        } else {
            var water = FluidAmount.of(Fluids.WATER, 500);
            tanks.outputs()[0].setFluid(water);
            fluids.onFill = (stack, action) -> {
                if (action == SIMULATE && water.equals(stack)) {
                    enabled.remove(transfer);
                    return 500;
                }
                return 0;
            };
            io.outputFluids(EAST);
            assertEquals(List.of(water), fluids.simulatedFills);
            assertTrue(fluids.executedFills.isEmpty());
            assertEquals(water, tanks.outputs()[0].getFluid());
        }
    }

    @Test
    void aFluidProbeThatSilentlyReplacesTheMachineRevokesItsOutput() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        fluids.onFill = (stack, action) -> {
            if (action == SIMULATE && water.equals(stack)) {
                ownerSlotEntity = neighbor;
                return 500;
            }
            return 0;
        };
        io.outputFluids(EAST);
        assertTrue(fluids.executedFills.isEmpty());
        assertFalse(runtime.context().canRead());
        assertEquals(water, tanks.outputs()[0].getFluid());
    }

    @Test
    void automaticDrainSkipsTheSameFilteredTanksAsAPassivePipe() {
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        var water = taggedWater("allowed");
        var storage = new MachineTanks(0, 2, 0, 1000, fluid -> false, () -> {});
        storage.outputs()[0].setFluid(lava);
        storage.outputs()[1].setFluid(water);
        configureIO(MachineAutoIOTestAccess.ports(
                runtime.context(),
                new MachineInventory(items, storage),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> true,
                () -> formed,
                owner,
                MachinePorts.Access.SIDED,
                (side, stack) -> true,
                (side, fluid) -> ComponentCoverAccessTestAccess.allowsFluid(owner, side, fluid, false, water::equals)));
        fluids.onFill = (stack, action) -> water.equals(stack) ? (action == SIMULATE ? 500 : 125) : 0;
        io.outputFluids(EAST);
        assertFalse(fluids.simulatedFills.contains(lava));
        assertFalse(fluids.executedFills.contains(lava));
        assertEquals(List.of(water), fluids.executedFills);
        assertEquals(lava, storage.outputs()[0].getFluid());
        assertEquals(water.minus(125), storage.outputs()[1].getFluid());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aRefusedFluidDoesNotStarveAnotherTankOrRedirectItToANewReceiver(boolean replace) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        var storage = new MachineTanks(0, 2, 0, 1000, fluid -> false, () -> {});
        storage.outputs()[0].setFluid(water);
        storage.outputs()[1].setFluid(lava);
        configureIO(new MachinePorts(
                runtime.context(),
                new MachineInventory(items, storage),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> true,
                () -> formed,
                null));
        fluids.onFill = (stack, action) -> {
            if (water.equals(stack) && action == SIMULATE) {
                if (replace) when(level.getBlockEntity(pos)).thenReturn(new TestNeighbor(pos));
                return 0;
            }
            if (lava.equals(stack) && action == SIMULATE) return 300;
            if (lava.equals(stack) && action == EXECUTE) {
                assertTrue(storage.purge(1000).isEmpty());
                assertTrue(storage.tool(false).drain(1000, EXECUTE).isEmpty());
                return 100;
            }
            return 0;
        };
        io.outputFluids(EAST);
        assertEquals(
                replace ? 0 : 1,
                fluids.simulatedFills.stream().filter(lava::equals).count());
        assertEquals(water, storage.outputs()[0].getFluid());
        assertEquals(replace ? lava : lava.minus(100), storage.outputs()[1].getFluid());
    }

    @Test
    void pullUsesTheIntersectionOfSourceQuoteAndReservedRoom() {
        var water = FluidAmount.of(Fluids.WATER, 900);
        tanks.inputs()[0].setFluid(water);
        fluids.setTanks(water);
        fluids.onDrainStack = (stack, action) -> {
            if (action == SIMULATE && water.withAmount(100).equals(stack)) return water.withAmount(60);
            if (action == EXECUTE && water.withAmount(60).equals(stack)) {
                assertTrue(tanks.purge(1000).isEmpty());
                assertEquals(0, tanks.port().fill(water, EXECUTE));
                return water.withAmount(50);
            }
            return FluidAmount.EMPTY;
        };
        io.inputFluids(EAST);
        assertEquals(List.of(water.withAmount(60)), fluids.executedDrains);
        assertEquals(950, tanks.inputs()[0].getAmount());
    }

    @Test
    void outputOnlySourceIsDebitedOnceEvenWhenDrainingBreaksTheStructure() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        fluids.setTanks(water);
        var executeCalls = new AtomicInteger();
        fluids.onDrainStack = (stack, action) -> {
            if (action == SIMULATE) return stack;
            if (executeCalls.incrementAndGet() >= 2) formed = false;
            return water;
        };
        runtime.serverTick(level, l -> io.inputFluids(EAST));
        assertEquals(water, tanks.inputs()[0].getFluid());
        assertTrue(fluids.executedFills.isEmpty());

        runtime.serverTick(level, l -> io.inputFluids(EAST));
        assertTrue(fluids.executedFills.isEmpty());
        assertEquals(
                water.withAmount(1000),
                new MachineInventory(items, tanks).inputFluids().get(0));
        formed = true;
        runtime.serverTick(level, l -> io.inputFluids(EAST));
        assertEquals(List.of(water, water), fluids.executedDrains);
        assertEquals(water.withAmount(1000), tanks.inputs()[0].getFluid());
    }

    private void drainDuring(FluidAmount stack, Runnable callback) {
        fluids.setTanks(stack);
        fluids.onDrainStack = (requested, action) -> {
            if (action == SIMULATE) return requested;
            if (stack.equals(requested)) {
                callback.run();
                return stack;
            }
            return FluidAmount.EMPTY;
        };
        runtime.serverTick(level, l -> io.inputFluids(EAST));
    }

    @Test
    void committedInputSurvivesReloadWithoutWaitingForTheRouteToReopen() {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var water = taggedWater("feed");
        drainDuring(water, () -> formed = false);
        var inventory = new MachineInventory(items, tanks);
        assertEquals(water, inventory.inputFluids().get(0));
        runtime.suspend();
        var saved = new CompoundTag();
        inventory.save(saved, lookup);
        inventory.load(new CompoundTag(), lookup);
        assertTrue(tanks.inputs()[0].isEmpty());
        inventory.load(saved, lookup);
        runtime.attach();
        io.inputFluids(EAST);
        assertEquals(water, inventory.getFluidInTank(0));
        assertEquals(water, inventory.inputFluids().get(0));
        assertEquals(List.of(water), fluids.executedDrains);
        assertTrue(fluids.executedFills.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void suspensionKeepsTheReceiptButPermanentRemovalRefundsTheOriginalSource(boolean removed) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        fluids.onFill = (stack, action) -> action == EXECUTE && water.equals(stack) ? 125 : 0;
        drainDuring(water, () -> {
            if (removed) {
                runtime.retire();
                io.dropContents();
            } else runtime.suspend();
        });
        assertEquals(List.of(water), fluids.executedDrains);
        assertEquals(removed ? List.of(water) : List.of(), fluids.executedFills);
        assertEquals(removed ? FluidAmount.EMPTY : water, tanks.inputs()[0].getFluid());
    }

    @Test
    void plungerDrainsOneOutputBeforeTouchingAnInputFromAnInterruptedPull() {
        var water = taggedWater("reserved");
        var lava = FluidAmount.of(Fluids.LAVA, 1300);
        var input = new MachineTanks(1, 1, 1000, 2000, fluid -> !fluid.sameFluid(water) || facing == NORTH, () -> {});
        var inventory = new MachineInventory(items, input);
        configureIO(new MachinePorts(
                runtime.context(), inventory, FaceConfig.ALL_SIDES, () -> facing, stack -> true, () -> formed, null));
        drainDuring(water, () -> facing = Direction.SOUTH);
        input.outputs()[0].setFluid(lava);
        drainDuring(lava, () -> formed = false);
        assertEquals(1, fluids.executedDrains.size());
        assertEquals(lava.withAmount(1000), input.purge(1000));
        assertEquals(lava.minus(1000), input.purge(1000));
        assertEquals(water, inventory.inputFluids().get(0));
        assertEquals(water.withAmount(125), input.purge(125));
        assertEquals(water.minus(125), input.purge(1000));
        assertTrue(input.inputs()[0].isEmpty());
        assertTrue(input.outputs()[0].isEmpty());
    }

    @Test
    void drainingAnInputPreservesTheRefillFromTheChangeListener() {
        var water = taggedWater("feed");
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        drainDuring(water, () -> formed = false);
        var input = tanks.inputs()[0];
        input.setPreventDraining(true);
        assertTrue(tanks.purge(1000).isEmpty());
        assertEquals(water, input.getFluid());
        input.setPreventDraining(false);
        input.setOnChanged(() -> {
            if (input.isEmpty()) input.fill(lava, EXECUTE);
        });
        assertEquals(water, tanks.tool(false).drain(1000, EXECUTE));
        assertEquals(lava, input.getFluid());
    }

    @Test
    void destinationAdmissionCannotSpendAnOutputAfterClosingTheSourceRoute() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        int[] checks = {0};
        var destination = new MachineTanks(
                1,
                0,
                1000,
                0,
                fluid -> {
                    if (++checks[0] == 2) enabled.remove(Transfer.FLUID_OUTPUT);
                    return true;
                },
                () -> {});
        source = destination.port();
        io.outputFluids(EAST);
        assertEquals(2, checks[0]);
        assertEquals(water, tanks.outputs()[0].getFluid());
        assertTrue(destination.inputs()[0].isEmpty());

        var slots = new MachineItemStore(1, 0, () -> {});
        slots.setInputFilter(stack -> {
            if (++checks[0] == 4) enabled.remove(Transfer.ITEM_OUTPUT);
            return true;
        });
        itemSource = slots.view();
        items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT));
        io.outputItems(EAST);
        assertFalse(enabled.contains(Transfer.ITEM_OUTPUT));
        assertEquals(1, items.getStackInSlot(items.inputCount()).getCount());
        assertTrue(slots.getStackInSlot(0).isEmpty());
    }

    @Test
    void failedAdmissionRefundsAnExtractedItemBeforePropagatingTheException() {
        var extractedSource = new GTItemStackHandler();
        extractedSource.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        itemSource = extractedSource;
        configureIO(new MachinePorts(
                runtime.context(),
                new MachineInventory(items, tanks),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> {
                    if (extractedSource.getStackInSlot(0).isEmpty()) throw new IllegalArgumentException("admission");
                    return true;
                },
                () -> formed,
                null));
        assertThrows(IllegalArgumentException.class, () -> io.inputItems(EAST));
        assertEquals(2, extractedSource.getStackInSlot(0).getCount());
        assertTrue(items.getStackInSlot(0).isEmpty());
    }

    @Test
    void changingTheReservedTankDuringExtractionRefundsWithoutOverwritingItsNewContents() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 125);
        fluids.onFill = (stack, action) -> {
            if (action == EXECUTE && water.equals(stack)) {
                ownerSlotEntity = neighbor;
                return 125;
            }
            return 0;
        };
        drainDuring(water, () -> tanks.inputs()[0].setFluid(lava));
        assertEquals(List.of(water), fluids.executedFills);
        assertEquals(lava, tanks.inputs()[0].getFluid());
        assertTrue(runtime.removed());
    }

    @Test
    void failedNotificationDoesNotRefundACommittedFluidInput() {
        var water = taggedWater("feed");
        tanks.inputs()[0].setOnChanged(() -> {
            throw new IllegalStateException("notification");
        });
        assertThrows(IllegalStateException.class, () -> drainDuring(water, () -> formed = false));
        assertTrue(fluids.executedFills.isEmpty());
        assertEquals(water, tanks.inputs()[0].getFluid());
        tanks.inputs()[0].setOnChanged(() -> {});
        assertEquals(water, tanks.purge(1000));
    }

    @Test
    void malformedReceiptsAreOfferedBackButNeverBecomeInputs() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var excess = water.withAmount(501);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        fluids.setTanks(water);
        Queue<FluidAmount> receipts = new ArrayDeque<>(List.of(excess, lava));
        fluids.onDrainStack = (stack, action) -> action == SIMULATE ? stack : receipts.remove();
        io.inputFluids(EAST);
        io.inputFluids(EAST);
        assertEquals(List.of(excess, lava), fluids.executedFills);
        assertTrue(tanks.inputs()[0].isEmpty());
    }

    @Test
    void twoInterruptedReceiptsUseTwoRealTanksAndNeverExceedTheirCapacity() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        drainDuring(water, () -> formed = false);
        formed = true;
        assertEquals(500, ports.fluidCapability(UP).fill(water.withAmount(1000), EXECUTE));
        assertEquals(1000, tanks.inputs()[0].getAmount());
        drainDuring(lava, () -> formed = false);
        assertEquals(List.of(water.withAmount(1000), lava), new MachineInventory(items, tanks).inputFluids());
        assertTrue(fluids.executedFills.isEmpty());
        assertEquals(List.of(water, lava), fluids.executedDrains);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void committedFluidNeverReturnsToARetiredHandlerOrItsReplacement(boolean declared) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var retired = new FluidTankGT(1000);
        var replacement = new FluidTankGT(1000);
        retired.setFluid(water);
        source = retired;
        retired.setOnChanged(() -> {
            formed = false;
            source = replacement;
        });
        if (declared) io.inputFluidsAt(pos, UP);
        else io.inputFluids(EAST);
        assertTrue(retired.isEmpty());
        assertTrue(replacement.isEmpty());
        assertEquals(water, tanks.inputs()[0].getFluid());
        formed = true;
        io.inputFluids(EAST);
        assertEquals(water, tanks.inputs()[0].getFluid());
    }

    @Test
    void fluidOutputRequiresANewQuoteAfterTheReceivingPortRebinds() {
        var port = new SourcePort();
        var second = new FluidTankGT(1000);
        port.first.fluids = fluids;
        port.second.fluids = second;
        source = StructurePortHandlers.fluids(port::view);
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        fluids.onFill = (stack, action) -> {
            if (action == SIMULATE && water.equals(stack)) {
                port.current = port.second;
                return 500;
            }
            return 0;
        };

        io.outputFluids(EAST);
        assertEquals(List.of(water), fluids.simulatedFills);
        assertTrue(fluids.executedFills.isEmpty());
        assertTrue(second.isEmpty());
        assertEquals(water, tanks.outputs()[0].getFluid());

        io.outputFluids(EAST);
        assertTrue(tanks.outputs()[0].isEmpty());
        assertEquals(water, second.getFluid());
    }

    @Test
    void itemOutputRequiresANewQuoteAfterTheReceivingPortRebinds() {
        var port = new SourcePort();
        var second = new GTItemStackHandler();
        port.first.items = stacks;
        port.second.items = second;
        itemSource = StructurePortHandlers.items(port::view);
        int output = items.inputCount();
        items.setStackInSlot(output, new ItemStack(Items.IRON_INGOT, 3));
        stacks.slotCount = 1;
        stacks.onInsert = (slot, stack, simulate) -> {
            if (simulate && slot == 0) {
                port.current = port.second;
                return ItemStack.EMPTY;
            }
            return stack;
        };

        io.outputItems(EAST);
        assertEquals(List.of(0), stacks.simulatedInserts);
        assertTrue(stacks.executedInserts.isEmpty());
        assertTrue(second.getStackInSlot(0).isEmpty());
        assertEquals(3, items.getStackInSlot(output).getCount());

        io.outputItems(EAST);
        assertTrue(items.getStackInSlot(output).isEmpty());
        assertEquals(3, second.getStackInSlot(0).getCount());
    }

    private enum RefundRoute {
        SAME,
        REPLACED_ENTITY,
        REPLACED_PORT,
        REBOUND_CONTROLLER
    }

    private void removeReceiverDuringPull(SourcePort port, RefundRoute route) {
        owner.setRemoved();
        runtime.retire();
        io.dropContents();
        switch (route) {
            case SAME -> {}
            case REPLACED_ENTITY -> when(level.getBlockEntity(pos)).thenReturn(new TestNeighbor(pos));
            case REPLACED_PORT -> {
                source = StructurePortHandlers.fluids(port::view);
                itemSource = StructurePortHandlers.items(port::view);
            }
            case REBOUND_CONTROLLER -> port.current = port.second;
        }
    }

    @ParameterizedTest
    @EnumSource(RefundRoute.class)
    void removalDuringAdjacentDrainRefundsOnlyTheSameLivePortAndController(RefundRoute route) {
        var port = new SourcePort();
        var water = taggedWater("refund");
        var first = new FluidTankGT(1000);
        var second = new FluidTankGT(1000);
        port.first.fluids = first;
        port.second.fluids = second;
        first.setFluid(water);
        first.setOnChanged(() -> {
            if (first.isEmpty()) removeReceiverDuringPull(port, route);
        });
        source = StructurePortHandlers.fluids(port::view);
        io.inputFluids(EAST);
        assertTrue(owner.isRemoved());
        assertEquals(route == RefundRoute.SAME ? water : FluidAmount.EMPTY, first.getFluid());
        assertTrue(second.isEmpty());
        assertTrue(tanks.inputs()[0].isEmpty());
    }

    @ParameterizedTest
    @EnumSource(RefundRoute.class)
    void removalDuringAdjacentExtractionRefundsOrDropsExactlyOnce(RefundRoute route) {
        var port = new SourcePort();
        var first = new GTItemStackHandler() {
            @Override
            protected void onContentsChanged(int slot) {
                if (getStackInSlot(slot).isEmpty()) removeReceiverDuringPull(port, route);
            }
        };
        first.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var second = new GTItemStackHandler();
        port.first.items = first;
        port.second.items = second;
        itemSource = StructurePortHandlers.items(port::view);
        io.inputItems(EAST);
        assertTrue(owner.isRemoved());
        assertEquals(route == RefundRoute.SAME ? 3 : 0, first.getStackInSlot(0).getCount());
        assertTrue(second.getStackInSlot(0).isEmpty());
        assertTrue(items.getStackInSlot(0).isEmpty());
        if (route == RefundRoute.SAME) {
            assertTrue(poppedResources.isEmpty());
        } else {
            assertEquals(1, poppedResources.size());
            assertTrue(poppedResources.get(0).is(Items.IRON_INGOT));
            assertEquals(3, poppedResources.get(0).getCount());
        }
    }

    @ParameterizedTest
    @CsvSource({"false, false", "true, false", "false, true", "true, true"})
    void aStructureChangeDuringDrainDoesNotUndoTheCommittedInput(boolean declared, boolean rebind) {
        var port = new SourcePort();
        var water = taggedWater("feed");
        var first = new FluidTankGT(1000);
        var second = new FluidTankGT(1000);
        port.first.fluids = first;
        port.second.fluids = second;
        first.setFluid(water);
        first.setOnChanged(() -> {
            formed = false;
            if (rebind) port.current = port.second;
        });
        var proxy = StructurePortHandlers.fluids(port::view);
        if (declared) {
            source = NativeMachinePorts.fluids(() -> true, () -> true, side -> proxy)
                    .view(UP);
            io.inputFluidsAt(pos, UP);
        } else {
            source = proxy;
            io.inputFluids(EAST);
        }
        assertTrue(second.isEmpty());
        assertTrue(first.isEmpty());
        assertEquals(water, tanks.inputs()[0].getFluid());
        assertEquals(water, new MachineInventory(items, tanks).inputFluids().get(0));
    }

    @Test
    void relayedPullKeepsTheReceiptButDoesNotDrainTheNextControllersTank() {
        var port = new SourcePort();
        var water = FluidAmount.of(Fluids.WATER, 500);
        var first = new MachineTanks(0, 2, 1000, 1000, fluid -> true, () -> {});
        var second = new MachineTanks(0, 2, 1000, 1000, fluid -> true, () -> {});
        first.outputs()[0].setFluid(water);
        second.outputs()[1].setFluid(water);
        first.outputs()[0].setOnChanged(() -> port.current = port.second);
        port.first.fluids = first.port();
        port.second.fluids = second.port();
        relayFluidTarget = StructurePortHandlers.fluids(port::view);
        source = relayToNeighbor().resolveGTFluidCapability(EAST);
        io.inputFluids(EAST);
        assertTrue(first.outputs()[0].isEmpty());
        assertEquals(water, second.outputs()[1].getFluid());
        assertEquals(water, tanks.inputs()[0].getFluid());
        io.inputFluids(EAST);
        assertTrue(second.outputs()[1].isEmpty());
        assertEquals(1000, tanks.inputs()[0].getAmount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void relayedItemRefundRechecksTheControllerAfterSimulation(boolean rebind) {
        var port = new SourcePort();
        var first = new GTItemStackHandler() {
            @Override
            protected void onContentsChanged(int slot) {
                if (getStackInSlot(slot).isEmpty()) enabled.remove(Transfer.ITEM_INPUT);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate && rebind) port.current = port.second;
                return super.insertItem(slot, stack, simulate);
            }
        };
        first.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        port.first.items = first;
        port.second.items = stacks;
        relayItemTarget = StructurePortHandlers.items(port::view);
        itemSource = ItemHandlerAdapters.fromNative(relayToNeighbor().resolveItemCapability(EAST));
        io.inputItems(EAST);
        assertEquals(rebind ? 0 : 3, first.getStackInSlot(0).getCount());
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(0, stacks.interactions);
        if (rebind) {
            assertEquals(1, poppedResources.size());
            assertTrue(poppedResources.get(0).is(Items.IRON_INGOT));
            assertEquals(3, poppedResources.get(0).getCount());
        } else {
            assertTrue(poppedResources.isEmpty());
        }
    }

    @ParameterizedTest
    @CsvSource({"false, false", "true, false", "false, true", "true, true"})
    void reboundItemPortCannotReceiveARefundOrSupplyAnotherSlot(boolean declared, boolean disable) {
        var port = new SourcePort();
        var first = new GTItemStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                if (!getStackInSlot(slot).isEmpty()) return;
                port.current = port.second;
                if (disable) enabled.remove(Transfer.ITEM_INPUT);
            }
        };
        var second = new GTItemStackHandler(2);
        first.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        second.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 5));
        port.first.items = first;
        port.second.items = second;
        var proxy = StructurePortHandlers.items(port::view);
        itemSource = declared
                ? NativeMachinePorts.items(() -> true, () -> true, side -> proxy)
                        .view(UP)
                : proxy;
        if (declared) io.inputItemsAt(pos, UP);
        else io.inputItems(EAST);
        assertTrue(first.getStackInSlot(0).isEmpty());
        assertTrue(second.getStackInSlot(0).isEmpty());
        assertEquals(5, second.getStackInSlot(1).getCount());
        assertEquals(disable ? 0 : 3, items.getStackInSlot(0).getCount());
        if (disable) {
            assertEquals(1, poppedResources.size());
            assertTrue(poppedResources.get(0).is(Items.IRON_INGOT));
            assertEquals(3, poppedResources.get(0).getCount());
        } else {
            assertTrue(poppedResources.isEmpty());
        }
    }

    private void routeInputs(FaceConfig faces) {
        configureIO(new MachinePorts(
                runtime.context(),
                new MachineInventory(items, tanks),
                faces,
                () -> facing,
                stack -> true,
                () -> formed,
                null,
                MachinePorts.Access.UNSIDED));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void changingRouteDuringDrainKeepsOnlyTheCommittedReceipt(boolean rotate) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        routeInputs(FaceConfig.builder()
                .fluidIn(FaceConfig.LEFT)
                .fluidAutoIn(FaceConfig.LEFT)
                .build());
        var lava = FluidAmount.of(Fluids.LAVA, 250);
        fluids.setTanks(water, lava);
        fluids.onDrainStack = (stack, action) -> {
            if (action == SIMULATE) return stack;
            if (water.equals(stack)) {
                if (rotate) facing = Direction.SOUTH;
                else enabled.remove(Transfer.FLUID_INPUT);
                return water;
            }
            return FluidAmount.EMPTY;
        };
        io.run(io.adjacent());
        assertEquals(water, new MachineInventory(items, tanks).inputFluids().get(0));
        assertTrue(tanks.inputs()[1].isEmpty());
        assertEquals(List.of(water), fluids.executedDrains);
        assertFalse(fluids.simulatedDrains.contains(lava));
        assertFalse(fluids.executedDrains.contains(lava));
        assertTrue(fluids.executedFills.isEmpty());
    }

    @Test
    void intakeSkipsFullTanksAndReturnsUnexpectedFluidRatherThanChangingIdentity() {
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        tanks.inputs()[0].setFluid(water);
        fluids.setTanks(water, lava);
        Queue<FluidAmount> receipts = new ArrayDeque<>(List.of(water.withAmount(10), lava.withAmount(120)));
        fluids.onDrainStack = (stack, action) -> {
            if (action == SIMULATE) return stack;
            return lava.equals(stack) ? receipts.remove() : FluidAmount.EMPTY;
        };
        fluids.onFill =
                (stack, action) -> action == EXECUTE && water.withAmount(10).equals(stack) ? 10 : 0;
        io.inputFluids(EAST);
        assertEquals(List.of(water.withAmount(10)), fluids.executedFills);
        assertTrue(tanks.inputs()[1].isEmpty());
        io.inputFluids(EAST);
        assertFalse(fluids.executedDrains.contains(water));
        assertEquals(water, tanks.inputs()[0].getFluid());
        assertEquals(lava.withAmount(120), tanks.inputs()[1].getFluid());
    }

    private enum ItemCallback {
        UNCHANGED,
        DISABLE,
        ROTATE,
        REBIND,
        REBIND_EMPTY
    }

    @ParameterizedTest
    @CsvSource({
        "false, UNCHANGED",
        "true, UNCHANGED",
        "false, DISABLE",
        "true, DISABLE",
        "false, ROTATE",
        "true, ROTATE",
        "false, REBIND",
        "true, REBIND",
        "false, REBIND_EMPTY",
        "true, REBIND_EMPTY"
    })
    void itemInputRequiresTheOriginalRouteAndSourceForEachDebit(boolean declared, ItemCallback callback) {
        routeInputs(
                declared
                        ? FaceConfig.ALL_SIDES
                        : FaceConfig.builder().itemAutoIn(FaceConfig.LEFT).build());
        var handler = new GTItemStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                if (slot != 0 || !getStackInSlot(slot).isEmpty()) return;
                switch (callback) {
                    case DISABLE -> enabled.remove(Transfer.ITEM_INPUT);
                    case ROTATE -> facing = Direction.SOUTH;
                    case REBIND -> itemSource = MachineAutoIOTest.this.stacks;
                    default -> {}
                }
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot == 0 && callback == ItemCallback.REBIND_EMPTY) {
                    itemSource = MachineAutoIOTest.this.stacks;
                    return ItemStack.EMPTY;
                }
                return super.extractItem(slot, amount, simulate);
            }
        };
        handler.setStackInSlot(0, new ItemStack(Items.POTION));
        handler.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
        itemSource = handler;
        if (declared) io.inputItemsAt(pos, UP);
        else io.run(io.adjacent());
        int accepted = callback == ItemCallback.UNCHANGED ? 8 : 0;
        assertEquals(8 - accepted, handler.getStackInSlot(1).getCount());
        assertEquals(accepted, items.getStackInSlot(0).getCount());
        boolean received = callback == ItemCallback.UNCHANGED || callback == ItemCallback.REBIND;
        assertEquals(!received, handler.getStackInSlot(0).is(Items.POTION));
        assertEquals(received, items.getStackInSlot(1).is(Items.POTION));
        assertEquals(0, stacks.interactions);
    }

    @Test
    void itemInputDropsTheReceiptRatherThanRefundingARetiredSourceOrItsReplacement() {
        var retired = new GTItemStackHandler() {
            @Override
            protected void onContentsChanged(int slot) {
                if (getStackInSlot(slot).getCount() != 5) return;
                enabled.remove(Transfer.ITEM_INPUT);
                itemSource = MachineAutoIOTest.this.stacks;
            }
        };
        retired.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        itemSource = retired;
        items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 61));
        io.inputItems(EAST);
        assertEquals(1, poppedResources.size());
        assertTrue(poppedResources.get(0).is(Items.IRON_INGOT));
        assertEquals(3, poppedResources.get(0).getCount());
        assertEquals(5, retired.getStackInSlot(0).getCount());
        assertEquals(61, items.getStackInSlot(0).getCount());
        assertEquals(0, stacks.interactions);
    }

    @Test
    void replacingMachineDuringInsertionDropsOnlyUnacceptedItems() {
        assertRemovalDropsRemainder(() -> io.outputItems(EAST));
    }

    @Test
    void structuredOutputSettlesAgainstPhysicalSlotsAfterRemovalClosesCover() {
        TrackedMultiblock machine = new TrackedMultiblock() {
            @Override
            public BlockEntity trackedEntity() {
                return owner;
            }

            @Override
            public StructureDefinition structureDefinition() {
                return null;
            }
        };
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, pos, WEST, true);
        var access = new StructureOutputsTestAccess.Access() {
            @Override
            public @Nullable GTItemHandler itemHandler(Level world, BlockPos at, Direction side) {
                return pos.equals(at) && WEST == side ? stacks : null;
            }
        };
        assertRemovalDropsRemainder(ports.structureOutput(() -> assertEquals(
                3, StructureOutputsTestAccess.items(machine, outlet, items.view(), items.inputCount(), access))));
        assertEquals(0, owner.changedCalls);
    }

    private void assertRemovalDropsRemainder(Runnable output) {
        items.setStackInSlot(1, new ItemStack(Items.POTION));
        items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT, 5));
        stacks.slotCount = 2;
        stacks.onInsert = (slot, stack, simulate) -> {
            if (slot != 0) return stack;
            if (simulate) return ItemStack.EMPTY;
            assertTrue(ports.itemCapability(null)
                    .extractItem(items.inputCount(), 1, false)
                    .isEmpty());
            runtime.retire();
            io.dropContents();
            assertTrue(items.getStackInSlot(1).is(Items.POTION));
            owner.setRemoved();
            assertEquals(5, items.getStackInSlot(items.inputCount()).getCount());
            return stack.copyWithCount(2);
        };
        io.run(new MachineAutoIO.Routes(NONE, output, NONE, NONE));
        assertEquals(2, droppedContents.size());
        assertTrue(droppedContents.stream().anyMatch(s -> s.is(Items.IRON_INGOT) && s.getCount() == 2));
        assertTrue(droppedContents.stream().anyMatch(s -> s.is(Items.POTION) && s.getCount() == 1));
        assertEquals(List.of(0), stacks.executedInserts);
        assertTrue(items.getStackInSlot(1).isEmpty());
        assertTrue(items.getStackInSlot(items.inputCount()).isEmpty());
    }

    @Test
    void automaticOutputNeverCommitsToOwnPartOrRemovedDestination() {
        items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT, 5));
        neighbor.boundToOwner = true;
        io.outputItems(EAST);
        assertEquals(0, stacks.interactions);
        neighbor.boundToOwner = false;
        stacks.slotCount = 1;
        stacks.onInsert = (slot, stack, simulate) -> {
            if (simulate && slot == 0) {
                neighbor.setRemoved();
                return ItemStack.EMPTY;
            }
            return stack;
        };
        io.outputItems(EAST);
        assertEquals(List.of(0), stacks.simulatedInserts);
        assertTrue(stacks.executedInserts.isEmpty());
        assertEquals(5, items.getStackInSlot(items.inputCount()).getCount());
    }
}

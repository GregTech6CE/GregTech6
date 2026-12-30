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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.StructurePorts;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.world.GarbageData;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineAutoIO;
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
import gregtech.engine.multiblock.StructurePortHandlers;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.util.GTItemDrops;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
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
    private final BlockEntity owner = mock(BlockEntity.class, withSettings().extraInterfaces(PanelCoverHost.class));
    private final RecordingRuntime runtime = new RecordingRuntime(owner);
    private final BlockEntity neighbor =
            mock(BlockEntity.class, withSettings().extraInterfaces(BoundMachinePort.class));
    private final ServerLevel level = MachineRuntimeTest.serverLevel(owner);
    private final BlockPos pos = BlockPos.ZERO.east();
    private final MachineItemStore items = new MachineItemStore(
            1, 1, new MachineItemStore.DedicatedInputs("bottles", 1, stack -> stack.is(Items.POTION), true), () -> {});
    private final MachineTanks tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, fluid -> true, () -> {});
    private boolean formed = true;
    private final MachinePorts ports = new MachinePorts(
            runtime.context(),
            new MachineInventory(items, tanks),
            FaceConfig.ALL_SIDES,
            () -> NORTH,
            stack -> true,
            () -> formed,
            null,
            MachinePorts.Access.UNSIDED);
    private final GTFluidHandler fluids = mock(GTFluidHandler.class);
    private GTFluidHandler source = fluids;
    private final GTItemHandler stacks = mock(GTItemHandler.class);
    private GTItemHandler itemSource = stacks;
    private Direction relayFace = WEST;
    private Direction facing = NORTH;
    private final EnumSet<Transfer> enabled = EnumSet.allOf(Transfer.class);
    private MachineAutoIO io;

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @BeforeEach
    void configure() {
        runtime.seal();
        runtime.attach();
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(neighbor);
        when(neighbor.getBlockPos()).thenReturn(pos);
        when(fluids.drain(any(FluidAmount.class), eq(SIMULATE))).thenAnswer(call -> call.getArgument(0));
        when(fluids.fill(any(), any(), any())).thenCallRealMethod();
        when(stacks.insertItem(anyInt(), any(), eq(false), any())).thenCallRealMethod();
        configureIO(ports);
    }

    @Test
    void onlyCommittedFillsCheckIdentityAndALostOwnerCannotCommitAfterExtraction() {
        var input = ports.fluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 100);
        clearInvocations(level);
        assertEquals(100, input.fill(water, SIMULATE));
        assertTrue(input.getFluidInTank(0).isEmpty());
        verify(level, never()).hasChunkAt(BlockPos.ZERO);
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        assertEquals(100, input.fill(water, EXECUTE));
        assertEquals(100, input.getFluidInTank(0).amount());
        verify(level).hasChunkAt(BlockPos.ZERO);
        verify(level).getBlockEntity(BlockPos.ZERO);
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.drain(any(FluidAmount.class), eq(EXECUTE))).thenAnswer(call -> {
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
            return water;
        });
        when(fluids.fill(water, EXECUTE)).thenReturn(100);
        io.inputFluids(EAST);
        verify(fluids).fill(water, EXECUTE);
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
        clearInvocations(level);
        assertTrue(slots.insertItem(0, stack, true).isEmpty());
        assertEquals(3, slots.extractItem(items.inputCount(), 3, true).getCount());
        assertEquals(100, pipe.fill(water, SIMULATE));
        assertEquals(water, pipe.drain(water, SIMULATE));
        assertEquals(water, pipe.drain(100, SIMULATE));
        assertEquals(water, tank.drain(100, SIMULATE));
        assertEquals(100, funnel.fill(water, SIMULATE));
        assertEquals(water, tap.drain(100, SIMULATE));
        verify(level, never()).hasChunkAt(BlockPos.ZERO);
        verify(level, never()).getBlockEntity(BlockPos.ZERO);

        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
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
        verify(level).hasChunkAt(BlockPos.ZERO);
        verify(level).getBlockEntity(BlockPos.ZERO);
    }

    @SuppressWarnings("unchecked")
    private void configureIO(MachinePorts configured) {
        AdjacentCapabilityCache<GTItemHandler> adjacentItems = mock(AdjacentCapabilityCache.class);
        AdjacentCapabilityCache<GTFluidHandler> adjacentFluids = mock(AdjacentCapabilityCache.class);
        // The real adjacent cache is scoped to the receiving host, including while settling a pull.
        when(adjacentItems.get(neighbor, WEST)).thenAnswer(call -> owner.isRemoved() ? null : itemSource);
        when(adjacentItems.get(neighbor, UP)).thenAnswer(call -> owner.isRemoved() ? null : itemSource);
        when(adjacentFluids.get(neighbor, WEST)).thenAnswer(call -> owner.isRemoved() ? null : source);
        try (var caches = mockStatic(AdjacentCapabilityCache.class)) {
            caches.when(() -> AdjacentCapabilityCache.items(owner)).thenReturn(adjacentItems);
            caches.when(() -> AdjacentCapabilityCache.fluids(owner)).thenReturn(adjacentFluids);
            io = new MachineAutoIO(configured, enabled::contains);
        }
    }

    private CapabilityRelayBlockEntity relayToNeighbor() {
        var state = Blocks.BARREL.defaultBlockState();
        var relay = new CapabilityRelayBlockEntity(BlockEntityType.BARREL, pos.east(), state) {
            @Override
            protected Target target(Direction side) {
                return new Target(pos, relayFace);
            }
        };
        when(level.hasChunkAt(pos.east())).thenReturn(true);
        when(level.getBlockEntity(pos.east())).thenReturn(relay);
        relay.seal();
        relay.setLevel(level);
        relay.onLoad();
        return relay;
    }

    @Test
    void itemRelayBorrowsTheCurrentStackRatherThanCachingOrCopyingIt() {
        var view = relayToNeighbor().resolveItemCapability(EAST);
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(neighbor, WEST))
                    .thenReturn(raw);
            org.junit.jupiter.api.Assertions.assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
            raw.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
            org.junit.jupiter.api.Assertions.assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
        }
    }

    @Test
    void aRelayCannotExtractAfterTheItemProbeReplacesIt() {
        var relay = relayToNeighbor();
        var view = relay.resolveItemCapability(EAST);
        var iron = new ItemStack(Items.IRON_INGOT);
        when(stacks.getSlots()).thenReturn(1);
        when(stacks.getStackInSlot(0)).thenAnswer(call -> {
            when(level.getBlockEntity(relay.getBlockPos())).thenReturn(neighbor);
            return iron;
        });
        when(stacks.extractItem(0, 1, false)).thenReturn(iron);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(neighbor, WEST))
                    .thenReturn(stacks);
            assertTrue(view.extractItem(0, 1, false).isEmpty());
        }
        verify(stacks, never()).extractItem(anyInt(), anyInt(), eq(false));
        assertEquals(0, view.getSlots());
    }

    @Test
    void aRelayCannotDrainAfterTheFluidProbeReplacesIt() {
        var relay = relayToNeighbor();
        var view = relay.resolveGTFluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        when(fluids.drain(500, SIMULATE)).thenAnswer(call -> {
            when(level.getBlockEntity(relay.getBlockPos())).thenReturn(neighbor);
            return water;
        });
        when(fluids.drain(water, EXECUTE)).thenReturn(water);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, WEST))
                    .thenReturn(fluids);
            assertTrue(view.drain(500, EXECUTE).isEmpty());
        }
        verify(fluids, never()).drain(any(FluidAmount.class), eq(EXECUTE));
        assertEquals(0, view.getTanks());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRelayWillNotDrainTheOldTargetAfterItsRouteChanges(boolean replace) {
        var view = relayToNeighbor().resolveGTFluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 500);
        when(fluids.drain(500, SIMULATE)).thenAnswer(call -> {
            if (replace) when(level.getBlockEntity(pos)).thenReturn(owner);
            else relayFace = UP;
            return water;
        });
        when(fluids.drain(water, EXECUTE)).thenReturn(water);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, WEST))
                    .thenReturn(fluids);
            assertTrue(view.drain(500, EXECUTE).isEmpty());
        }
        verify(fluids, never()).drain(any(FluidAmount.class), eq(EXECUTE));
    }

    @Test
    void aProxyReplacedWhileRecheckingItsOwnerIsNotAValidSource() {
        var proxy = mock(TransferSource.Fluids.class);
        source = proxy;
        var water = FluidAmount.of(Fluids.WATER, 500);
        when(proxy.getTanks()).thenReturn(1);
        when(proxy.getFluidInTank(0)).thenReturn(water);
        when(proxy.transferOwner()).thenReturn(neighbor).thenAnswer(call -> {
            when(level.getBlockEntity(pos)).thenReturn(owner);
            return neighbor;
        });
        when(proxy.drain(water, SIMULATE)).thenReturn(water);
        when(proxy.drain(water, EXECUTE)).thenReturn(water);
        io.inputFluids(EAST);
        verify(proxy, times(2)).transferOwner();
        verify(proxy, never()).drain(any(FluidAmount.class), eq(EXECUTE));
    }

    @Test
    void nativeItemViewForwardsBorrowedStacksOnlyWhileReadable() {
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var readable = new java.util.concurrent.atomic.AtomicBoolean(true);
        var view =
                NativeMachinePorts.items(readable::get, () -> true, side -> raw).view(EAST);
        org.junit.jupiter.api.Assertions.assertSame(raw.getStackInSlot(0), view.getStackInSlot(0));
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
                    when(owner.isRemoved()).thenReturn(true);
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
        when(fluids.fill(any(), eq(SIMULATE))).thenReturn(500);
        when(fluids.fill(offer, EXECUTE)).thenReturn(501).thenAnswer(call -> {
            io.outputFluids(EAST);
            assertTrue(passive.drain(500, EXECUTE).isEmpty());
            return 125;
        });
        assertThrows(IllegalStateException.class, () -> io.outputFluids(EAST));
        assertEquals(3_000_000_000L, output.getAmount());
        io.outputFluids(EAST);
        verify(fluids, times(2)).fill(offer, EXECUTE);
        assertEquals(2_999_999_875L, output.getAmount());
        assertEquals(offer, passive.drain(500, SIMULATE));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aSourceProbeCanReplaceTheMachineBeforeAnyInputIsTaken(boolean fluid) {
        if (fluid) {
            when(fluids.getTanks()).thenReturn(1);
            when(fluids.getFluidInTank(0)).thenAnswer(call -> {
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
                return FluidAmount.of(Fluids.WATER, 500);
            });
            when(fluids.drain(any(FluidAmount.class), eq(EXECUTE))).thenReturn(FluidAmount.EMPTY);
            io.inputFluids(EAST);
            verify(fluids, never()).drain(any(FluidAmount.class), eq(EXECUTE));
        } else {
            when(stacks.getSlots()).thenReturn(1);
            when(stacks.getStackInSlot(0)).thenAnswer(call -> {
                when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
                return new ItemStack(Items.IRON_INGOT);
            });
            when(stacks.extractItem(0, 1, false)).thenReturn(ItemStack.EMPTY);
            io.inputItems(EAST);
            verify(stacks, never()).extractItem(anyInt(), anyInt(), eq(false));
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
            when(stacks.getSlots()).thenReturn(1);
            when(stacks.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
            when(stacks.insertItem(eq(0), any(), eq(true))).thenAnswer(call -> {
                enabled.remove(transfer);
                return ItemStack.EMPTY;
            });
            io.outputItems(EAST);
            verify(stacks).insertItem(eq(0), any(), eq(true));
            verify(stacks, never()).insertItem(eq(0), any(), eq(false));
            assertEquals(3, items.getStackInSlot(items.inputCount()).getCount());
        } else {
            var water = FluidAmount.of(Fluids.WATER, 500);
            tanks.outputs()[0].setFluid(water);
            when(fluids.fill(water, SIMULATE)).thenAnswer(call -> {
                enabled.remove(transfer);
                return 500;
            });
            io.outputFluids(EAST);
            verify(fluids).fill(water, SIMULATE);
            verify(fluids, never()).fill(any(), eq(EXECUTE));
            assertEquals(water, tanks.outputs()[0].getFluid());
        }
    }

    @Test
    void aFluidProbeThatSilentlyReplacesTheMachineRevokesItsOutput() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        when(fluids.fill(water, SIMULATE)).thenAnswer(call -> {
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
            return 500;
        });
        io.outputFluids(EAST);
        verify(fluids, never()).fill(any(), eq(EXECUTE));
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
        var host = (PanelCoverHost) owner;
        when(host.coverOwner()).thenReturn(owner);
        when(host.panels()).thenReturn(new PanelCoverRuntime(host));
        when(host.getCover(EAST)).thenReturn(ItemStack.EMPTY);
        configureIO(new MachinePorts(
                runtime.context(),
                new MachineInventory(items, storage),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> true,
                () -> formed,
                host));
        var lookup = level.registryAccess();
        try (var filter = mockStatic(CoverUtilityBehaviors.class)) {
            filter.when(() -> CoverUtilityBehaviors.fluidFilterPermits(ItemStack.EMPTY, false, water, lookup))
                    .thenReturn(true);
            when(fluids.fill(water, SIMULATE)).thenReturn(500);
            when(fluids.fill(water, EXECUTE)).thenReturn(125);
            io.outputFluids(EAST);
            verify(fluids, never()).fill(eq(lava), any());
            verify(fluids).fill(water, EXECUTE);
            assertEquals(lava, storage.outputs()[0].getFluid());
            assertEquals(water.minus(125), storage.outputs()[1].getFluid());
        }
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
        when(fluids.fill(water, SIMULATE)).thenAnswer(call -> {
            if (replace) when(level.getBlockEntity(pos)).thenReturn(mock(BlockEntity.class));
            return 0;
        });
        when(fluids.fill(lava, SIMULATE)).thenReturn(300);
        when(fluids.fill(lava, EXECUTE)).thenAnswer(call -> {
            assertTrue(storage.purge(1000).isEmpty());
            assertTrue(storage.tool(false).drain(1000, EXECUTE).isEmpty());
            return 100;
        });
        io.outputFluids(EAST);
        verify(fluids, times(replace ? 0 : 1)).fill(lava, SIMULATE);
        assertEquals(water, storage.outputs()[0].getFluid());
        assertEquals(replace ? lava : lava.minus(100), storage.outputs()[1].getFluid());
    }

    @Test
    void pullUsesTheIntersectionOfSourceQuoteAndReservedRoom() {
        var water = FluidAmount.of(Fluids.WATER, 900);
        tanks.inputs()[0].setFluid(water);
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.drain(water.withAmount(100), SIMULATE)).thenReturn(water.withAmount(60));
        when(fluids.drain(water.withAmount(60), EXECUTE)).thenAnswer(call -> {
            assertTrue(tanks.purge(1000).isEmpty());
            assertEquals(0, tanks.port().fill(water, EXECUTE));
            return water.withAmount(50);
        });
        io.inputFluids(EAST);
        verify(fluids).drain(water.withAmount(60), EXECUTE);
        assertEquals(950, tanks.inputs()[0].getAmount());
    }

    @Test
    void outputOnlySourceIsDebitedOnceEvenWhenDrainingBreaksTheStructure() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.drain(water, EXECUTE)).thenReturn(water).thenAnswer(call -> {
            formed = false;
            return water;
        });
        runtime.serverTick(level, l -> io.inputFluids(EAST));
        assertEquals(water, tanks.inputs()[0].getFluid());
        verify(fluids, never()).fill(any(), eq(EXECUTE));

        runtime.serverTick(level, l -> io.inputFluids(EAST));
        verify(fluids).fill(water, EXECUTE);
        assertEquals(water.withAmount(1000), tanks.inputs()[0].getFluid());
        assertEquals(water, new MachineInventory(items, tanks).inputFluids().get(0));
        assertEquals(water, tanks.heldInput(0));
        formed = true;
        runtime.serverTick(level, l -> io.inputFluids(EAST));
        verify(fluids, times(2)).drain(water, EXECUTE);
        assertEquals(water.withAmount(1000), tanks.inputs()[0].getFluid());
    }

    private void drainDuring(FluidAmount stack, Runnable callback) {
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(stack);
        when(fluids.drain(stack, EXECUTE)).thenAnswer(call -> {
            callback.run();
            return stack;
        });
        runtime.serverTick(level, l -> io.inputFluids(EAST));
    }

    @Test
    void partialRefundSurvivesUnloadAndReloadWithTheOriginalFluidData() {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var water = taggedWater("feed");
        when(fluids.fill(water, EXECUTE)).thenReturn(125);
        drainDuring(water, () -> formed = false);
        var inventory = new MachineInventory(items, tanks);
        assertEquals(water.withAmount(375), inventory.getFluidInTank(0));
        assertTrue(inventory.inputFluids().get(0).isEmpty());
        runtime.suspend();
        var saved = new CompoundTag();
        inventory.save(saved, lookup);
        assertEquals(375, saved.getCompound("gt.tanks_input0").getLong("Held"));
        inventory.load(new CompoundTag(), lookup);
        assertTrue(tanks.heldInput(0).isEmpty());
        inventory.load(saved, lookup);
        runtime.attach();
        io.inputFluids(EAST);
        assertEquals(water.withAmount(375), tanks.heldInput(0));
        assertTrue(inventory.inputFluids().get(0).isEmpty());
        formed = true;
        io.inputFluids(EAST);
        assertEquals(water.withAmount(375), inventory.inputFluids().get(0));
        assertTrue(tanks.heldInput(0).isEmpty());
        verify(fluids).drain(water, EXECUTE);
        verify(fluids).fill(water, EXECUTE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void losingTheHostStillRefundsTheSourceWithoutWritingToTheWorld(boolean removed) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        try (var garbage = mockStatic(GarbageData.class)) {
            when(fluids.fill(water, EXECUTE)).thenReturn(125);
            drainDuring(water, () -> {
                if (removed) {
                    runtime.retire();
                    io.dropContents();
                } else runtime.suspend();
            });
            verify(fluids).drain(water, EXECUTE);
            verify(fluids).fill(water, EXECUTE);
            var expected = removed ? FluidAmount.EMPTY : water.minus(125);
            assertEquals(expected, tanks.inputs()[0].getFluid());
            assertEquals(expected, tanks.heldInput(0));
            garbage.verifyNoInteractions();
        }
    }

    @Test
    void aHeldInputOwnsTheRealSlotAndCanBePurgedBeforeUnrelatedProducts() {
        var water = taggedWater("reserved");
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        var input = new MachineTanks(1, 1, 1000, 1000, fluid -> !fluid.sameFluid(water) || facing == NORTH, () -> {});
        var inventory = new MachineInventory(items, input);
        configureIO(new MachinePorts(
                runtime.context(), inventory, FaceConfig.ALL_SIDES, () -> facing, stack -> true, () -> formed, null));
        drainDuring(water, () -> formed = false);
        facing = Direction.SOUTH;
        formed = true;
        input.outputs()[0].setFluid(lava);
        drainDuring(lava, () -> formed = false);
        verify(fluids, never()).drain(lava, EXECUTE);
        assertEquals(water, inventory.getFluidInTank(0));
        assertTrue(inventory.inputFluids().get(0).isEmpty());
        assertEquals(water.withAmount(125), input.purge(125));
        assertEquals(water.minus(125), input.heldInput(0));
        assertEquals(water.minus(125), input.purge(1000));
        assertEquals(lava, input.outputs()[0].getFluid());
        assertTrue(input.heldInput(0).isEmpty());
        io.inputFluids(EAST);
        assertEquals(lava, input.heldInput(0));
        verify(fluids).drain(lava, EXECUTE);
    }

    @Test
    void drainingHeldFluidDoesNotRestrictARefillFromTheChangeListener() {
        var water = taggedWater("feed");
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        drainDuring(water, () -> formed = false);
        var input = tanks.inputs()[0];
        input.setPreventDraining(true);
        assertTrue(tanks.purge(1000).isEmpty());
        assertEquals(water, tanks.heldInput(0));
        input.setPreventDraining(false);
        input.setOnChanged(() -> {
            if (input.isEmpty()) input.fill(lava, EXECUTE);
        });
        assertEquals(water, tanks.tool(false).drain(1000, EXECUTE));
        assertTrue(tanks.heldInput(0).isEmpty());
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
        var source = new GTItemStackHandler();
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        itemSource = source;
        configureIO(new MachinePorts(
                runtime.context(),
                new MachineInventory(items, tanks),
                FaceConfig.ALL_SIDES,
                () -> NORTH,
                stack -> {
                    if (source.getStackInSlot(0).isEmpty()) throw new IllegalArgumentException("admission");
                    return true;
                },
                () -> formed,
                null));
        assertThrows(IllegalArgumentException.class, () -> io.inputItems(EAST));
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(items.getStackInSlot(0).isEmpty());
    }

    @Test
    void aReplacementDuringTheRefundCannotLeaveAPendingReceiptOnTheOldHost() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        when(fluids.fill(water, EXECUTE)).thenAnswer(call -> {
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(neighbor);
            return 125;
        });
        drainDuring(water, () -> formed = false);
        verify(fluids).fill(water, EXECUTE);
        assertTrue(tanks.heldInput(0).isEmpty());
        assertTrue(tanks.inputs()[0].isEmpty());
    }

    @Test
    void malformedReceiptsAreOfferedBackButNeverBecomePendingInputs() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var excess = water.withAmount(501);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.drain(water, EXECUTE)).thenReturn(excess, lava);
        try (var garbage = mockStatic(GarbageData.class)) {
            io.inputFluids(EAST);
            io.inputFluids(EAST);
            verify(fluids).fill(excess, EXECUTE);
            verify(fluids).fill(lava, EXECUTE);
            assertTrue(tanks.inputs()[0].isEmpty());
            assertTrue(tanks.heldInput(0).isEmpty());
            garbage.verifyNoInteractions();
        }
    }

    @Test
    void twoInterruptedReceiptsUseTwoRealTanksAndNeverExceedTheirCapacity() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        drainDuring(water, () -> formed = false);
        formed = true;
        assertEquals(500, ports.fluidCapability(UP).fill(water.withAmount(1000), EXECUTE));
        assertEquals(1000, tanks.inputs()[0].getAmount());
        // Opening the route first releases the original receipt without another extraction.
        io.inputFluids(EAST);
        assertTrue(tanks.heldInput(0).isEmpty());
        drainDuring(lava, () -> formed = false);
        assertEquals(lava, tanks.heldInput(1));
        formed = true;
        io.inputFluids(EAST);
        assertEquals(lava, tanks.inputs()[1].getFluid());
        assertTrue(tanks.heldInput(1).isEmpty());
        verify(fluids).drain(water, EXECUTE);
        verify(fluids).drain(lava, EXECUTE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void refundNeverCreditsARetiredHandlerOrItsReplacement(boolean declared) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var retired = new FluidTankGT(1000);
        var replacement = new FluidTankGT(1000);
        retired.setFluid(water);
        source = retired;
        retired.setOnChanged(() -> {
            formed = false;
            source = replacement;
        });
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, UP))
                    .thenAnswer(call -> source);
            if (declared) io.inputFluidsAt(pos, UP);
            else io.inputFluids(EAST);
        }
        assertTrue(retired.isEmpty());
        assertTrue(replacement.isEmpty());
        assertEquals(water, tanks.heldInput(0));
        formed = true;
        io.inputFluids(EAST);
        assertEquals(water, tanks.inputs()[0].getFluid());
    }

    private static final class SourcePort {
        final MultiblockPortOwner first = mock(MultiblockPortOwner.class);
        final MultiblockPortOwner second = mock(MultiblockPortOwner.class);
        MultiblockPortOwner current = first;

        StructurePortHandlers.View view() {
            return new StructurePortHandlers.View(
                    current, MultiblockLayout.Role.ITEM_FLUID_IO, StructurePorts.DEFAULT, MachineFace.FRONT);
        }
    }

    @Test
    void fluidOutputRequiresANewQuoteAfterTheReceivingPortRebinds() {
        var port = new SourcePort();
        var second = new FluidTankGT(1000);
        when(port.first.portFluids(any(), any())).thenReturn(fluids);
        when(port.second.portFluids(any(), any())).thenReturn(second);
        source = StructurePortHandlers.fluids(port::view);
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        when(fluids.fill(water, SIMULATE)).thenAnswer(call -> {
            port.current = port.second;
            return 500;
        });

        io.outputFluids(EAST);
        verify(fluids).fill(water, SIMULATE);
        verify(fluids, never()).fill(any(), eq(EXECUTE));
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
        when(port.first.portItems(any(), any())).thenReturn(stacks);
        when(port.second.portItems(any(), any())).thenReturn(second);
        itemSource = StructurePortHandlers.items(port::view);
        int output = items.inputCount();
        items.setStackInSlot(output, new ItemStack(Items.IRON_INGOT, 3));
        when(stacks.getSlots()).thenReturn(1);
        when(stacks.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(true))).thenAnswer(call -> {
            port.current = port.second;
            return ItemStack.EMPTY;
        });

        io.outputItems(EAST);
        verify(stacks).insertItem(eq(0), any(), eq(true));
        verify(stacks, never()).insertItem(eq(0), any(), eq(false));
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
        when(owner.isRemoved()).thenReturn(true);
        runtime.retire();
        io.dropContents();
        switch (route) {
            case SAME -> {}
            case REPLACED_ENTITY -> {
                var replacement = mock(BlockEntity.class);
                when(replacement.getBlockPos()).thenReturn(pos);
                when(level.getBlockEntity(pos)).thenReturn(replacement);
            }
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
        when(port.first.portFluids(any(), any())).thenReturn(first);
        when(port.second.portFluids(any(), any())).thenReturn(second);
        first.setFluid(water);
        first.setOnChanged(() -> {
            if (first.isEmpty()) removeReceiverDuringPull(port, route);
        });
        source = StructurePortHandlers.fluids(port::view);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, WEST))
                    .thenAnswer(call -> source);
            io.inputFluids(EAST);
        }
        assertTrue(owner.isRemoved());
        assertEquals(route == RefundRoute.SAME ? water : FluidAmount.EMPTY, first.getFluid());
        assertTrue(second.isEmpty());
        assertTrue(tanks.inputs()[0].isEmpty());
        assertTrue(tanks.heldInput(0).isEmpty());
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
        when(port.first.portItems(any(), any())).thenReturn(first);
        when(port.second.portItems(any(), any())).thenReturn(second);
        itemSource = StructurePortHandlers.items(port::view);
        try (var capabilities = mockStatic(BlockCapabilities.class);
                var drops = mockStatic(Block.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(neighbor, WEST))
                    .thenAnswer(call -> itemSource);
            io.inputItems(EAST);
            assertTrue(owner.isRemoved());
            assertEquals(
                    route == RefundRoute.SAME ? 3 : 0, first.getStackInSlot(0).getCount());
            assertTrue(second.getStackInSlot(0).isEmpty());
            assertTrue(items.getStackInSlot(0).isEmpty());
            if (route != RefundRoute.SAME)
                drops.verify(() -> Block.popResource(
                        eq(level),
                        eq(BlockPos.ZERO),
                        argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 3)));
            drops.verifyNoMoreInteractions();
        }
    }

    @ParameterizedTest
    @CsvSource({"false, false", "true, false", "false, true", "true, true"})
    void fluidRefundRequiresTheOriginalControllerBehindThePort(boolean declared, boolean rebind) {
        var port = new SourcePort();
        var water = taggedWater("feed");
        var first = new FluidTankGT(1000);
        var second = new FluidTankGT(1000);
        when(port.first.portFluids(any(), any())).thenReturn(first);
        when(port.second.portFluids(any(), any())).thenReturn(second);
        first.setFluid(water);
        first.setOnChanged(() -> {
            formed = false;
            if (rebind) port.current = port.second;
        });
        var proxy = StructurePortHandlers.fluids(port::view);
        if (declared) {
            var nativeView = NativeMachinePorts.fluids(() -> true, () -> true, side -> proxy)
                    .view(UP);
            try (var capabilities = mockStatic(BlockCapabilities.class)) {
                capabilities
                        .when(() -> BlockCapabilities.fluidHandler(neighbor, UP))
                        .thenReturn(nativeView);
                io.inputFluidsAt(pos, UP);
            }
        } else {
            source = proxy;
            io.inputFluids(EAST);
        }
        assertTrue(second.isEmpty());
        assertEquals(rebind ? FluidAmount.EMPTY : water, first.getFluid());
        assertEquals(rebind ? water : FluidAmount.EMPTY, tanks.heldInput(0));
        if (rebind) {
            formed = true;
            io.inputFluids(EAST);
            assertEquals(water, tanks.inputs()[0].getFluid());
        }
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
        when(port.first.portFluids(any(), any())).thenReturn(first.port());
        when(port.second.portFluids(any(), any())).thenReturn(second.port());
        source = relayToNeighbor().resolveGTFluidCapability(EAST);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, WEST))
                    .thenReturn(StructurePortHandlers.fluids(port::view));
            io.inputFluids(EAST);
            assertTrue(first.outputs()[0].isEmpty());
            assertEquals(water, second.outputs()[1].getFluid());
            assertEquals(water, tanks.inputs()[0].getFluid());
            io.inputFluids(EAST);
            assertTrue(second.outputs()[1].isEmpty());
            assertEquals(1000, tanks.inputs()[0].getAmount());
        }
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
        when(port.first.portItems(any(), any())).thenReturn(first);
        when(port.second.portItems(any(), any())).thenReturn(stacks);
        itemSource = ItemHandlerAdapters.fromNative(relayToNeighbor().resolveItemCapability(EAST));
        try (var capabilities = mockStatic(BlockCapabilities.class);
                var drops = mockStatic(Block.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(neighbor, WEST))
                    .thenReturn(StructurePortHandlers.items(port::view));
            io.inputItems(EAST);
            assertEquals(rebind ? 0 : 3, first.getStackInSlot(0).getCount());
            assertTrue(items.getStackInSlot(0).isEmpty());
            verifyNoInteractions(stacks);
            if (rebind)
                drops.verify(() -> Block.popResource(
                        eq(level),
                        eq(BlockPos.ZERO),
                        argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 3)));
            drops.verifyNoMoreInteractions();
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
        when(port.first.portItems(any(), any())).thenReturn(first);
        when(port.second.portItems(any(), any())).thenReturn(second);
        var proxy = StructurePortHandlers.items(port::view);
        itemSource = declared
                ? NativeMachinePorts.items(() -> true, () -> true, side -> proxy)
                        .view(UP)
                : proxy;
        try (var drops = mockStatic(Block.class)) {
            if (declared) io.inputItemsAt(pos, UP);
            else io.inputItems(EAST);
            assertTrue(first.getStackInSlot(0).isEmpty());
            assertTrue(second.getStackInSlot(0).isEmpty());
            assertEquals(5, second.getStackInSlot(1).getCount());
            assertEquals(disable ? 0 : 3, items.getStackInSlot(0).getCount());
            if (disable)
                drops.verify(() -> Block.popResource(
                        eq(level),
                        eq(BlockPos.ZERO),
                        argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 3)));
            drops.verifyNoMoreInteractions();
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
    void changingRouteDuringDrainDefersTheReceiptUntilAuthorized(boolean rotate) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        routeInputs(FaceConfig.builder()
                .fluidIn(FaceConfig.LEFT)
                .fluidAutoIn(FaceConfig.LEFT)
                .build());
        when(fluids.getTanks()).thenReturn(1);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.drain(water, EXECUTE)).thenAnswer(call -> {
            if (rotate) facing = Direction.SOUTH;
            else enabled.remove(Transfer.FLUID_INPUT);
            return water;
        });
        var routes = io.adjacent();
        io.run(routes);
        assertEquals(water, tanks.heldInput(0));
        assertTrue(new MachineInventory(items, tanks).inputFluids().get(0).isEmpty());
        enabled.add(Transfer.FLUID_INPUT);
        io.run(routes);
        assertEquals(water, tanks.inputs()[0].getFluid());
        verify(fluids).drain(water, EXECUTE);
    }

    @Test
    void intakeSkipsFullTanksAndReturnsUnexpectedFluidRatherThanChangingIdentity() {
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        tanks.inputs()[0].setFluid(water);
        when(fluids.getTanks()).thenReturn(2);
        when(fluids.getFluidInTank(0)).thenReturn(water);
        when(fluids.getFluidInTank(1)).thenReturn(lava);
        when(fluids.drain(lava, EXECUTE)).thenReturn(water.withAmount(10), lava.withAmount(120));
        when(fluids.fill(water.withAmount(10), EXECUTE)).thenReturn(10);
        io.inputFluids(EAST);
        verify(fluids).fill(water.withAmount(10), EXECUTE);
        assertTrue(tanks.inputs()[1].isEmpty());
        io.inputFluids(EAST);
        verify(fluids, never()).drain(water, EXECUTE);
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
        var source = new GTItemStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                if (slot != 0 || !getStackInSlot(slot).isEmpty()) return;
                switch (callback) {
                    case DISABLE -> enabled.remove(Transfer.ITEM_INPUT);
                    case ROTATE -> facing = Direction.SOUTH;
                    case REBIND -> itemSource = MachineAutoIOTest.this.stacks;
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
        source.setStackInSlot(0, new ItemStack(Items.POTION));
        source.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
        itemSource = source;
        if (declared) io.inputItemsAt(pos, UP);
        else io.run(io.adjacent());
        int accepted = callback == ItemCallback.UNCHANGED ? 8 : 0;
        assertEquals(8 - accepted, source.getStackInSlot(1).getCount());
        assertEquals(accepted, items.getStackInSlot(0).getCount());
        boolean received = callback == ItemCallback.UNCHANGED || callback == ItemCallback.REBIND;
        assertEquals(!received, source.getStackInSlot(0).is(Items.POTION));
        assertEquals(received, items.getStackInSlot(1).is(Items.POTION));
        verifyNoInteractions(stacks);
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
        try (var drops = mockStatic(Block.class)) {
            io.inputItems(EAST);
            drops.verify(() -> Block.popResource(
                    eq(level),
                    eq(BlockPos.ZERO),
                    argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 3)));
        }
        assertEquals(5, retired.getStackInSlot(0).getCount());
        assertEquals(61, items.getStackInSlot(0).getCount());
        verifyNoInteractions(stacks);
    }

    @Test
    void replacingMachineDuringInsertionDropsOnlyUnacceptedItems() {
        assertRemovalDropsRemainder(() -> io.outputItems(EAST));
    }

    @Test
    void structuredOutputSettlesAgainstPhysicalSlotsAfterRemovalClosesCover() {
        var machine = mock(TrackedMultiblock.class);
        when(machine.trackedEntity()).thenReturn(owner);
        when(owner.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        var host = (PanelCoverHost) owner;
        when(host.coverOwner()).thenReturn(owner);
        when(host.panels()).thenReturn(new PanelCoverRuntime(host));
        when(host.getCover(EAST)).thenReturn(ItemStack.EMPTY);
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, pos, WEST, true);
        // The mock level has no mixin-provided structure index. This is a buffered outlet.
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(level, pos, WEST))
                    .thenReturn(stacks);
            assertRemovalDropsRemainder(ports.structureOutput(
                    () -> assertEquals(3, StructureOutputs.items(machine, outlet, items.view(), items.inputCount()))));
        }
        verify(owner, never()).setChanged();
    }

    private void assertRemovalDropsRemainder(Runnable output) {
        items.setStackInSlot(1, new ItemStack(Items.POTION));
        items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT, 5));
        when(stacks.getSlots()).thenReturn(2);
        when(stacks.getStackInSlot(anyInt())).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(true))).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(false))).thenAnswer(call -> {
            assertTrue(ports.itemCapability(null)
                    .extractItem(items.inputCount(), 1, false)
                    .isEmpty());
            runtime.retire();
            io.dropContents();
            assertTrue(items.getStackInSlot(1).is(Items.POTION));
            when(owner.isRemoved()).thenReturn(true);
            assertEquals(5, items.getStackInSlot(items.inputCount()).getCount());
            return call.<ItemStack>getArgument(1).copyWithCount(2);
        });
        try (var drops = mockStatic(GTItemDrops.class)) {
            io.run(new MachineAutoIO.Routes(NONE, output, NONE, NONE));
            drops.verify(() -> GTItemDrops.dropItemStack(
                    eq(level),
                    eq(0.5),
                    eq(0.5),
                    eq(0.5),
                    argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 2)));
            drops.verify(() -> GTItemDrops.dropItemStack(
                    eq(level), eq(0.5), eq(0.5), eq(0.5), argThat(stack -> stack.is(Items.POTION))));
            drops.verifyNoMoreInteractions();
        }
        verify(stacks, never()).insertItem(eq(1), any(), eq(false));
        assertTrue(items.getStackInSlot(1).isEmpty());
        assertTrue(items.getStackInSlot(items.inputCount()).isEmpty());
    }

    @Test
    void automaticOutputNeverCommitsToOwnPartOrRemovedDestination() {
        items.setStackInSlot(items.inputCount(), new ItemStack(Items.IRON_INGOT, 5));
        when(((BoundMachinePort) neighbor).isBoundTo(BlockPos.ZERO)).thenReturn(true);
        io.outputItems(EAST);
        verifyNoInteractions(stacks);
        when(((BoundMachinePort) neighbor).isBoundTo(BlockPos.ZERO)).thenReturn(false);
        when(stacks.getSlots()).thenReturn(1);
        when(stacks.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(true))).thenAnswer(call -> {
            when(neighbor.isRemoved()).thenReturn(true);
            return ItemStack.EMPTY;
        });
        io.outputItems(EAST);
        verify(stacks).insertItem(eq(0), any(), eq(true));
        verify(stacks, never()).insertItem(eq(0), any(), eq(false));
        assertEquals(5, items.getStackInSlot(items.inputCount()).getCount());
    }
}

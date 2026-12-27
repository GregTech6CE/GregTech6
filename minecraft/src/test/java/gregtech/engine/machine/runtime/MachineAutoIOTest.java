package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.engine.machine.MachineAutoIO.Routes.NONE;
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
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity;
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
import java.util.Set;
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
    private final MachineEffects effects = mock(MachineEffects.class);
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, effects);
    private final BlockEntity neighbor =
            mock(BlockEntity.class, withSettings().extraInterfaces(BoundMachinePort.class));
    private final ServerLevel level = MachineRuntimeTest.serverLevel(owner);
    private final BlockPos pos = BlockPos.ZERO.east();
    private final MachineItemStore items = new MachineItemStore(1, 1, 1, () -> {});
    private final MachineTanks tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, fluid -> true, () -> {});
    private boolean formed = true;
    private final MachinePorts ports = new MachinePorts(
            runtime.context(),
            new MachineInventory(items, tanks),
            FaceConfig.ALL_SIDES,
            () -> NORTH,
            stack -> true,
            () -> formed,
            null);
    private final GTFluidHandler fluids = mock(GTFluidHandler.class);
    private GTFluidHandler source = fluids;
    private final GTItemHandler stacks = mock(GTItemHandler.class);
    private GTItemHandler itemSource = stacks;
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
        configureIO(ports);
    }

    @SuppressWarnings("unchecked")
    private void configureIO(MachinePorts configured) {
        AdjacentCapabilityCache<GTItemHandler> adjacentItems = mock(AdjacentCapabilityCache.class);
        AdjacentCapabilityCache<GTFluidHandler> adjacentFluids = mock(AdjacentCapabilityCache.class);
        when(adjacentItems.get(neighbor, WEST)).thenAnswer(call -> itemSource);
        when(adjacentItems.get(neighbor, UP)).thenAnswer(call -> itemSource);
        when(adjacentFluids.get(neighbor, WEST)).thenAnswer(call -> source);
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
                return new Target(pos, WEST);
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
    void itemRelayCopiesRawStorageButForwardsAnIndependentSnapshotAsIs() {
        var view = relayToNeighbor().resolveItemCapability(EAST);
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var snapshots = mock(GTItemHandler.Snapshot.class);
        var snapshot = raw.getStackInSlot(0).copy();
        when(snapshots.getSlots()).thenReturn(1);
        when(snapshots.getStackInSlot(0)).thenReturn(snapshot);
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(neighbor, WEST))
                    .thenReturn(raw, snapshots);
            view.getStackInSlot(0).shrink(1);
            assertEquals(3, raw.getStackInSlot(0).getCount());
            org.junit.jupiter.api.Assertions.assertSame(snapshot, view.getStackInSlot(0));
        }
    }

    @Test
    void nativeItemViewIsolatesRawStacksAndReusesSnapshots() {
        var raw = new GTItemStackHandler();
        raw.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var view = NativeMachinePorts.items(() -> true, () -> true, side -> raw).view(EAST);
        view.getStackInSlot(0).shrink(1);
        assertEquals(3, raw.getStackInSlot(0).getCount());

        var snapshots = mock(GTItemHandler.Snapshot.class);
        var stack = raw.getStackInSlot(0).copy();
        when(snapshots.getStackInSlot(0)).thenReturn(stack);
        var wrapped = NativeMachinePorts.items(() -> true, () -> true, side -> snapshots)
                .view(EAST);
        org.junit.jupiter.api.Assertions.assertSame(stack, wrapped.getStackInSlot(0));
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
        assertEquals(water, tanks.inputs()[0].getFluid());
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

    private static FluidAmount taggedWater(String value) {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var data = new CompoundTag();
        data.putString("FluidName", "minecraft:water");
        data.putInt("Amount", 500);
        var marker = new CompoundTag();
        marker.putString("marker", value);
        data.put("Tag", marker);
        var water = NbtCompat.readFluid(data, lookup);
        assertFalse(water.isPlain());
        return water;
    }

    @Test
    void partialRefundSurvivesUnloadAndReloadWithTheOriginalFluidData() {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var water = taggedWater("feed");
        when(fluids.fill(water, EXECUTE)).thenReturn(125);
        drainDuring(water, () -> formed = false);
        verify(effects).flushChanges(Set.of(Change.SAVE));
        runtime.detach(DetachReason.UNLOAD);
        var saved = new CompoundTag();
        io.save(saved, lookup);
        io.load(new CompoundTag(), lookup);
        var empty = new CompoundTag();
        io.save(empty, lookup);
        assertTrue(empty.isEmpty());
        io.load(saved, lookup);
        runtime.attach();
        io.inputFluids(EAST);
        assertTrue(tanks.inputs()[0].isEmpty());
        formed = true;
        io.inputFluids(EAST);
        assertEquals(water.withAmount(375), tanks.inputs()[0].getFluid());
        verify(fluids).drain(water, EXECUTE);
        verify(fluids).fill(water, EXECUTE);
        io.save(empty, lookup);
        assertTrue(empty.isEmpty());
    }

    @ParameterizedTest
    @EnumSource(DetachReason.class)
    void losingTheHostBeforeTheReceiptReturnsSettlesOnlyTheUnreturnedPart(DetachReason reason) {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var recovery = new GarbageData();
        try (var garbage = mockStatic(GarbageData.class)) {
            garbage.when(() -> GarbageData.get(level)).thenReturn(recovery);
            when(fluids.fill(water, EXECUTE)).thenReturn(125);
            drainDuring(water, () -> {
                runtime.detach(reason);
                if (reason == DetachReason.REMOVE) io.dropContents();
            });
            if (reason == DetachReason.REMOVE) io.dropContents();
            assertTrue(tanks.inputs()[0].isEmpty());
            assertEquals(water.withAmount(375), recovery.viewFluid(0));
            verify(fluids).drain(water, EXECUTE);
        }
    }

    @Test
    void removingAMachineWithPendingInputSettlesItOnlyOnce() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        drainDuring(water, () -> formed = false);
        var recovery = new GarbageData();
        try (var garbage = mockStatic(GarbageData.class)) {
            garbage.when(() -> GarbageData.get(level)).thenReturn(recovery);
            runtime.detach(DetachReason.REMOVE);
            io.dropContents();
            io.dropContents();
            assertEquals(water, recovery.viewFluid(0));
            assertTrue(tanks.inputs()[0].isEmpty());
        }
    }

    private static final class Recovery extends GarbageData {
        GarbageData reload() {
            var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            return GarbageData.load(saveData(new CompoundTag(), lookup), lookup);
        }
    }

    private void dumpTo(GarbageData data, GTFluidHandler target, long gameTime) {
        when(level.getGameTime()).thenReturn(gameTime);
        try (var garbage = mockStatic(GarbageData.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            garbage.when(() -> GarbageData.get(level)).thenReturn(data);
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(neighbor, UP))
                    .thenReturn(target);
            EnderGarbageDumpBlockEntity.serverTick(
                    level, pos.above(), Blocks.AIR.defaultBlockState(), mock(EnderGarbageDumpBlockEntity.class));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1000, 125})
    void dumpChargesRecoveredWaterEvenWhenLavaBecomesTheFirstPile(int capacity) {
        var data = new Recovery();
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        data.recoverInput(water);
        var target = new FluidTankGT(capacity);
        target.setOnChanged(() -> {
            target.setOnChanged(() -> {});
            data.trash(lava);
        });

        dumpTo(data, target, 0);
        var first = List.of(target.getFluid(), data.viewFluid(0), data.viewFluid(1));
        dumpTo(data, target, 10);
        var second = List.of(target.getFluid(), data.viewFluid(0), data.viewFluid(1));
        var accepted = Math.min(500, capacity);
        var expected = List.of(water.withAmount(accepted), lava, water.minus(accepted));
        assertEquals(
                List.of(expected, expected), List.of(first, second), "target, ordinary pile, recovery at t=0 and 10");

        var reloaded = data.reload();
        assertEquals(lava, reloaded.drain(500, false));
        assertEquals(water.minus(accepted), reloaded.drain(500, false));
        assertEquals(0, reloaded.fluidCount());
    }

    @Test
    void dumpKeepsRefusedWaterInRecoveryEvenWhenIdenticalTrashFillsTheBin() {
        var data = new Recovery();
        var water = taggedWater("feed");
        data.recoverInput(water);
        var target = new FluidTankGT(125).setOnChanged(() -> data.trash(water));
        dumpTo(data, target, 0);
        assertEquals(water.withAmount(125), target.getFluid());
        assertEquals(water, data.viewFluid(0));
        assertEquals(water.withAmount(375), data.viewFluid(1));

        for (int i = 0; i < GarbageData.MAX_ENTRIES; i++) data.trash(taggedWater("other" + i));
        var reloaded = data.reload();
        assertEquals(GarbageData.MAX_ENTRIES + 1, reloaded.fluidCount());
        assertEquals(water.withAmount(375), reloaded.viewFluid(GarbageData.MAX_ENTRIES));
    }

    @Test
    void dumpOnlyExposesTheUnreservedRemainderDuringFill() {
        var data = new Recovery();
        var water = FluidAmount.of(Fluids.WATER, 16_010);
        data.recoverInput(water);
        var target = new FluidTankGT(125).setOnChanged(() -> {
            assertEquals(water.withAmount(10), data.viewFluid(0));
            assertEquals(water.withAmount(10), data.drain(500, false));
            assertTrue(data.drainAt(0, 500, false).isEmpty());
            data.recoverInput(water.withAmount(20));
        });
        dumpTo(data, target, 0);
        assertEquals(water.withAmount(125), target.getFluid());
        assertEquals(water.withAmount(16_000 - 125 + 20), data.reload().viewFluid(0));
    }

    @Test
    void dumpDoesNotDebitTheNextPileIfTheBinEvictsTheSourceDuringFill() {
        var data = new Recovery();
        for (int i = 0; i < GarbageData.MAX_ENTRIES; i++) data.trash(taggedWater("pile" + i));
        var newest = taggedWater("new");
        var target = new FluidTankGT(500).setOnChanged(() -> data.trash(newest));
        dumpTo(data, target, 0);
        assertEquals(taggedWater("pile0"), target.getFluid());
        assertEquals(GarbageData.MAX_ENTRIES, data.fluidCount());
        assertEquals(taggedWater("pile1"), data.viewFluid(0));
        assertEquals(newest, data.viewFluid(GarbageData.MAX_ENTRIES - 1));
    }

    @Test
    void dumpReleasesTheOfferWhenTheReceiverFails() {
        var data = new Recovery();
        var water = FluidAmount.of(Fluids.WATER, 500);
        data.recoverInput(water);
        when(fluids.fill(water, EXECUTE))
                .thenThrow(new IllegalArgumentException())
                .thenReturn(501);
        assertThrows(IllegalArgumentException.class, () -> dumpTo(data, fluids, 0));
        assertThrows(IllegalStateException.class, () -> dumpTo(data, fluids, 10));
        assertEquals(water, data.drain(500, false));
    }

    @Test
    void repeatedRecoveryKeepsLongAmountsAcrossIntSizedDrains() {
        var recovery = new Recovery();
        var water = taggedWater("feed");
        recovery.recoverInput(water.withAmount(Integer.MAX_VALUE));
        recovery.recoverInput(water);
        var reloaded = recovery.reload();
        assertEquals(1, reloaded.fluidCount());
        assertEquals(Integer.MAX_VALUE, reloaded.drain(Integer.MAX_VALUE, true).amount());
        assertEquals(Integer.MAX_VALUE, reloaded.drain(Integer.MAX_VALUE, false).amount());
        assertEquals(water, reloaded.drain(500, false));
        assertEquals(0, reloaded.fluidCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void recoverySurvivesFullGarbagePilesAndReload(boolean removeAfterReceipt) {
        var recovery = new Recovery();
        var water = taggedWater("feed");
        var existing = water.withAmount(Integer.MAX_VALUE - 100L);
        recovery.trash(existing);
        try (var garbage = mockStatic(GarbageData.class)) {
            garbage.when(() -> GarbageData.get(level)).thenReturn(recovery);
            when(fluids.fill(water, EXECUTE)).thenReturn(125);
            drainDuring(water, () -> {
                if (removeAfterReceipt) formed = false;
                else runtime.detach(DetachReason.UNLOAD);
            });
            if (removeAfterReceipt) {
                runtime.detach(DetachReason.REMOVE);
                io.dropContents();
                io.dropContents();
            }
        }
        var reloaded = recovery.reload();
        long total = 0;
        while (reloaded.fluidCount() > 0) {
            var drained = reloaded.drain(Integer.MAX_VALUE, false);
            assertTrue(water.sameFluid(drained));
            total += drained.amount();
        }
        assertEquals(existing.amount() + 375, total);

        for (int i = 0; i < GarbageData.MAX_ENTRIES; i++) recovery.trash(taggedWater("garbage" + i));
        reloaded = recovery.reload();
        assertEquals(GarbageData.MAX_ENTRIES + 1, reloaded.fluidCount());
        assertEquals(water.withAmount(375), reloaded.drainAt(GarbageData.MAX_ENTRIES, 500, false));
    }

    @Test
    void aBlockedReceiptDoesNotHideAnotherFluidOrOverwriteItsReceipt() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 300);
        drainDuring(water, () -> formed = false);
        formed = true;
        assertEquals(1000, ports.fluidCapability(UP).fill(water.withAmount(1000), EXECUTE));
        drainDuring(lava, () -> formed = false);
        verify(fluids).drain(lava, EXECUTE);

        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var saved = new CompoundTag();
        io.save(saved, lookup);
        io.load(saved, lookup);
        formed = true;
        io.inputFluids(EAST);
        assertEquals(lava, tanks.inputs()[1].getFluid());
        tanks.inputs()[0].remove(500);
        io.inputFluids(EAST);
        assertEquals(1000, tanks.inputs()[0].getAmount());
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
        assertTrue(tanks.inputs()[0].isEmpty());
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
        assertTrue(tanks.inputs()[0].isEmpty());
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
            assertTrue(items.items().getStackInSlot(0).isEmpty());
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
            assertEquals(disable ? 0 : 3, items.items().getStackInSlot(0).getCount());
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
                null));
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
        assertTrue(tanks.inputs()[0].isEmpty());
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
        assertEquals(accepted, items.items().getStackInSlot(0).getCount());
        boolean received = callback == ItemCallback.UNCHANGED || callback == ItemCallback.REBIND;
        assertEquals(!received, source.getStackInSlot(0).is(Items.POTION));
        assertEquals(received, items.potionInput().getStackInSlot(0).is(Items.POTION));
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
        items.items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 61));
        try (var drops = mockStatic(Block.class)) {
            io.inputItems(EAST);
            drops.verify(() -> Block.popResource(
                    eq(level),
                    eq(BlockPos.ZERO),
                    argThat(stack -> stack.is(Items.IRON_INGOT) && stack.getCount() == 3)));
        }
        assertEquals(5, retired.getStackInSlot(0).getCount());
        assertEquals(61, items.items().getStackInSlot(0).getCount());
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
            assertRemovalDropsRemainder(ports.structureOutput(() ->
                    assertEquals(3, StructureOutputs.items(machine, outlet, items.view(), items.visibleInputs()))));
        }
        verify(owner, never()).setChanged();
    }

    private void assertRemovalDropsRemainder(Runnable output) {
        items.items().setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 5));
        when(stacks.getSlots()).thenReturn(2);
        when(stacks.getStackInSlot(anyInt())).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(true))).thenReturn(ItemStack.EMPTY);
        when(stacks.insertItem(eq(0), any(), eq(false))).thenAnswer(call -> {
            assertTrue(ports.itemCapability(null)
                    .extractItem(items.visibleInputs(), 1, false)
                    .isEmpty());
            runtime.detach(DetachReason.REMOVE);
            io.dropContents();
            when(owner.isRemoved()).thenReturn(true);
            assertEquals(5, items.items().getStackInSlot(1).getCount());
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
            drops.verifyNoMoreInteractions();
        }
        verify(stacks, never()).insertItem(eq(1), any(), eq(false));
        assertTrue(items.items().getStackInSlot(1).isEmpty());
    }

    @Test
    void automaticOutputNeverCommitsToOwnPartOrRemovedDestination() {
        items.items().setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 5));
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
        assertEquals(5, items.items().getStackInSlot(1).getCount());
    }
}

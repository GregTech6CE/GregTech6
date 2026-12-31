package gregtech.content.blockentity.machine;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.DOWN;
import static net.minecraft.core.Direction.UP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.multiblock.PortChannel;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.HeatExchangerData;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.TransferSource;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.StructurePortHandlers;
import gregtech.engine.multiblock.tracking.StructureTracker;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testcompat.TestGameCompat;
import gregtech.util.GTItemDrops;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StructureOutputSettlementTest {
    private final BlockEntity controller = mock(BlockEntity.class);
    private final TrackedMultiblock machine = mock(TrackedMultiblock.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private final BlockPos target = BlockPos.ZERO.above();
    private final PartContext context = mock(PartContext.class);
    private final MachineTanks tanks = MachineTanks.pair(context, 1000, 1000, stack -> stack.fluid() == Fluids.WATER);
    private final GTFluidHandler sink = mock(GTFluidHandler.class);

    @BeforeAll
    static void bootstrapRegistries() {
        TestGameCompat.bootstrapRegistries();
    }

    @BeforeEach
    void configure() {
        when(sink.fill(any(), any(), any())).thenCallRealMethod();
        when(machine.trackedEntity()).thenReturn(controller);
        when(controller.getLevel()).thenReturn(level);
        when(controller.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        when(controller.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.hasChunkAt(target)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(controller);
        when(context.owner()).thenReturn(controller);
        when(context.canRead()).thenReturn(true);
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
    }

    @Test
    void thermalShellsRetainTheirPortableSettingsButNotLiveContents() {
        var boiler = mock(OriginalLargeBoilerControllerBlockEntity.class, CALLS_REAL_METHODS);
        var exchanger = mock(LargeHeatExchangerControllerBlockEntity.class, CALLS_REAL_METHODS);
        var boilerShell = ProtocolSlot.DROPS.find(boiler, null);
        var exchangerShell = ProtocolSlot.DROPS.find(exchanger, null);
        for (var key : boiler.saveItemConfig().getAllKeys()) assertTrue(boilerShell.keepsMachineItemField(key));
        var settings = new CompoundTag();
        HeatExchangerData.save(settings, HeatExchangerRules.DEFAULTS);
        for (var key : settings.getAllKeys()) assertTrue(exchangerShell.keepsMachineItemField(key));
        assertFalse(boilerShell.keepsMachineItemField("gt.steam"));
        assertFalse(boilerShell.keepsMachineItemField("gt.energy"));
        assertFalse(exchangerShell.keepsMachineItemField("gt.hot"));
        assertFalse(exchangerShell.keepsMachineItemField("gt.energy"));
    }

    @Test
    void layoutValidationCanCountUnformedTanksButNeverUseThem() {
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var generator = MachineTanks.singleInput(context, 500, 2, 2000, stack -> true);
        generator.inputs()[0].setFluid(water);
        var port = generator.port(-1, true, true, () -> false);
        var steam = tanks.port(1, false, true, () -> false);
        tanks.outputs()[0].setFluid(water);
        when(controller.getLevel()).thenReturn(null);
        when(context.canRead()).thenReturn(false);
        when(context.canMutate()).thenReturn(false);
        assertEquals(3, port.getTanks());
        assertEquals(1, steam.getTanks());
        assertEquals(500, port.getTankCapacity(0));
        assertEquals(2000, port.getTankCapacity(2));
        assertEquals(0, port.fill(water, EXECUTE));

        // NeoForge can compile a controller layout after setLevel but before its first onLoad.
        when(controller.getLevel()).thenReturn(level);
        assertEquals(3, port.declaredTanks());
        assertEquals(1, steam.declaredTanks());
        assertEquals(0, steam.getTanks());
        assertTrue(steam.getFluidInTank(0).isEmpty());
        assertTrue(steam.drain(500, SIMULATE).isEmpty());
        assertEquals(0, port.fill(water, EXECUTE));

        when(context.canRead()).thenReturn(true);
        when(context.canMutate()).thenReturn(true);
        assertEquals(1, steam.getTanks());
        assertTrue(steam.drain(500, EXECUTE).isEmpty());
        assertEquals(water, tanks.outputs()[0].getFluid());
        assertEquals(500, generator.port().getTankCapacity(0));
        assertEquals(1000, generator.port().getFluidAmountLong(0));
        assertEquals(0, generator.port().fill(water, EXECUTE));
    }

    @Test
    void retainedFluidPortsDistinguishProbesFromCommits() {
        var water = FluidAmount.of(Fluids.WATER, 500);
        var recipes = mock(RecipeMap.class);
        when(recipes.containsInput(water)).thenReturn(true);
        var generator = MachineTanks.singleInput(context, 1000, 0, 1000, recipes::containsInput);
        generator.inputs()[0].setFluid(water);
        tanks.outputs()[0].setFluid(water);
        var pipe = tanks.port();
        var inlet = tanks.inputPort();
        assertEquals(1, inlet.getTanks());
        assertEquals(0, inlet.fill(FluidAmount.of(Fluids.LAVA, 500), SIMULATE));
        assertTrue(inlet.drain(500, SIMULATE).isEmpty());
        var tap = tanks.tool(false);
        when(context.canMutate()).thenReturn(false);
        assertEquals(500, generator.tool(true).fill(water, SIMULATE));
        assertEquals(500, generator.tool(false).drain(500, SIMULATE).amountInt());
        assertEquals(500, pipe.fill(water, SIMULATE));
        assertEquals(500, inlet.fill(water, SIMULATE));
        assertEquals(500, tap.drain(water, SIMULATE).amountInt());
        verify(context, never()).revalidate();

        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(false);
        assertEquals(0, generator.tool(true).fill(water, EXECUTE));
        assertTrue(generator.tool(false).drain(water, EXECUTE).isEmpty());
        assertEquals(0, pipe.fill(water, EXECUTE));
        assertEquals(0, inlet.fill(water, EXECUTE));
        assertTrue(tap.drain(500, EXECUTE).isEmpty());

        when(context.canRead()).thenReturn(false);
        when(context.canMutate()).thenReturn(false);
        assertEquals(0, generator.tool(true).fill(water, SIMULATE));
        assertTrue(generator.tool(false).drain(500, SIMULATE).isEmpty());
        assertEquals(0, pipe.getTanks());
        assertEquals(0, inlet.getTanks());
        assertEquals(0, tap.getTankCapacityLong(0));
        assertTrue(tap.getFluidInTank(0).isEmpty());
        assertTrue(pipe.drain(500, SIMULATE).isEmpty());
    }

    @Test
    void simulationThatDetachesTheSourcePreventsCommit() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(sink.fill(any(), eq(SIMULATE))).thenAnswer(call -> {
            when(context.revalidate()).thenReturn(false);
            return 500;
        });
        tanks.pushUpTo(target, 500, () -> sink, () -> true);
        verify(sink).fill(any(), eq(SIMULATE));
        verify(sink, never()).fill(any(), eq(EXECUTE));
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @Test
    void processPlungerWaitsForTheReceiptThenEmptiesOneWholeTankOutputFirst() {
        var storage = MachineTanks.pair(context, 1000, Long.MAX_VALUE, fluid -> true);
        long amount = 3_000_000_000L;
        storage.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, amount));
        storage.inputs()[0].setFluid(FluidAmount.of(Fluids.LAVA, 500));
        when(sink.fill(any(), eq(EXECUTE))).thenAnswer(call -> {
            assertEquals(0, storage.purgeProcessTank());
            return 125;
        });
        storage.pushOutput(sink);
        assertEquals(amount - 125, storage.outputs()[0].getAmount());
        when(context.revalidate()).thenReturn(false);
        assertEquals(0, storage.purgeProcessTank());
        when(context.revalidate()).thenReturn(true);
        assertEquals(amount - 125, storage.purgeProcessTank());
        assertTrue(storage.outputs()[0].isEmpty());
        assertEquals(500, storage.inputs()[0].getAmount());
        assertEquals(500, storage.purgeProcessTank());
        assertEquals(0, storage.purgeProcessTank());
    }

    @Test
    void aStaleDirectExhaustCannotOfferItsContents() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(context.revalidate()).thenReturn(false);
        tanks.pushOutput(sink);
        verify(sink, never()).fill(any(), any());
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @Test
    void aThrowingInvalidationListenerCannotUndoTheReceiversReceipt() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        var failure = new IllegalStateException("invalidation");
        when(sink.fill(any(), eq(EXECUTE))).thenAnswer(call -> {
            when(context.revalidate()).thenThrow(failure);
            return 325;
        });
        assertSame(failure, assertThrows(IllegalStateException.class, () -> tanks.pushOutput(sink)));
        assertEquals(675, tanks.outputs()[0].getAmount());
    }

    @Test
    void aCommitThatDetachesTheSourceStillSettlesTheReceipt() {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(sink.fill(any(), eq(EXECUTE))).thenAnswer(call -> {
            when(context.revalidate()).thenReturn(false);
            return 325;
        });
        tanks.pushOutput(sink);
        var order = org.mockito.Mockito.inOrder(sink, context);
        order.verify(sink).fill(any(), eq(EXECUTE));
        order.verify(context).revalidate();
        assertEquals(675, tanks.outputs()[0].getAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 501})
    void aReceiverCannotSettleMoreThanOffered(int invalid) {
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(sink.fill(any(), eq(SIMULATE))).thenReturn(invalid, 500);
        when(sink.fill(any(), eq(EXECUTE))).thenReturn(invalid);
        assertThrows(IllegalStateException.class, () -> tanks.pushUpTo(target, 500, () -> sink, () -> true));
        assertThrows(IllegalStateException.class, () -> tanks.pushUpTo(target, 500, () -> sink, () -> true));
        assertEquals(1000, tanks.outputs()[0].getAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 375, 1000})
    void structureFluidReceiptExcludesAllRetainedOutputViews(int accepted) {
        var pipe = tanks.port();
        var inlet = tanks.inputPort();
        assertEquals(1, inlet.getTanks());
        assertEquals(0, inlet.fill(FluidAmount.of(Fluids.LAVA, 500), SIMULATE));
        assertTrue(inlet.drain(500, SIMULATE).isEmpty());
        var tap = tanks.tool(false);
        var single = tanks.outputPort();
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var received = new AtomicInteger();
        when(sink.fill(eq(water), any())).thenAnswer(call -> {
            assertTrue(pipe.drain(1000, EXECUTE).isEmpty());
            assertTrue(tap.drain(water, EXECUTE).isEmpty());
            assertTrue(single.drain(1000, SIMULATE).isEmpty());
            assertEquals(0, tanks.pushStructure(machine, outlet, 1, 1000));
            if (call.getArgument(1) == SIMULATE) return 1000;
            received.addAndGet(accepted);
            return accepted;
        });
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(level, target, DOWN))
                    .thenReturn(sink);
            assertEquals(accepted, tanks.pushStructure(machine, outlet, 1, 1000));
        }
        assertEquals(accepted, received.get());
        assertEquals(1000, received.get() + tanks.outputs()[0].getAmount());
        assertEquals(1000 - accepted, tap.drain(1000, EXECUTE).amountInt());
    }

    private void installCoveredOutlet() {
        var covered = mock(BlockEntity.class, withSettings().extraInterfaces(PanelCoverHost.class));
        var host = (PanelCoverHost) covered;
        when(machine.trackedEntity()).thenReturn(covered);
        when(covered.getLevel()).thenReturn(level);
        when(covered.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        when(covered.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(covered);
        when(host.coverOwner()).thenReturn(covered);
        when(host.panels()).thenReturn(new PanelCoverRuntime(host));
        when(host.getCover(UP)).thenReturn(ItemStack.EMPTY);
    }

    @Test
    void coveredAmountDrainFindsTheFirstPermittedOutputAndPreservesItsMetadata() {
        installCoveredOutlet();
        var host = (PanelCoverHost) machine.trackedEntity();
        var storage = new MachineTanks(1, 2, 1000, 1000, fluid -> true, () -> {});
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        var water = TestGameCompat.taggedWater("output");
        storage.inputs()[0].setFluid(TestGameCompat.taggedWater("input"));
        storage.outputs()[0].setFluid(lava);
        storage.outputs()[1].setFluid(water);
        var pipe = ComponentCoverAccess.fluids(host, UP, storage.port());
        var lookup = level.registryAccess();
        try (var filter = mockStatic(CoverUtilityBehaviors.class)) {
            filter.when(() ->
                            CoverUtilityBehaviors.fluidFilterPermits(eq(ItemStack.EMPTY), eq(false), any(), eq(lookup)))
                    .thenAnswer(call -> call.<FluidAmount>getArgument(2).fluid() == Fluids.WATER);
            assertEquals(water.withAmount(125), pipe.drain(125, SIMULATE));
            assertEquals(water.withAmount(125), pipe.drain(125, EXECUTE));
        }
        assertEquals(500, storage.inputs()[0].getAmount());
        assertEquals(lava, storage.outputs()[0].getFluid());
        assertEquals(water.withAmount(375), storage.outputs()[1].getFluid());
    }

    @Test
    void aFilterClosingDuringSimulationBlocksTheRealFluidTransfer() {
        installCoveredOutlet();
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        var lookup = level.registryAccess();
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class);
                var filter = mockStatic(CoverUtilityBehaviors.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(level, target, DOWN))
                    .thenReturn(sink);
            filter.when(() -> CoverUtilityBehaviors.fluidFilterPermits(ItemStack.EMPTY, false, water, lookup))
                    .thenReturn(true, false);
            when(sink.fill(water, SIMULATE)).thenReturn(1000);
            assertEquals(0, tanks.pushStructure(machine, outlet, 1, 1000));
        }
        verify(sink).fill(water, SIMULATE);
        verify(sink, never()).fill(any(), eq(EXECUTE));
        assertEquals(water, tanks.outputs()[0].getFluid());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aClosedItemOutletOnlyOwesDeliveriesBeforeTheFilterChanged(boolean closeDuringSimulation) {
        installCoveredOutlet();
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, target, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = new GTItemStackHandler(2) {
            boolean closed;

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate == closeDuringSimulation) closed = true;
                if (simulate) return ItemStack.EMPTY;
                super.insertItem(slot, stack.copyWithCount(2), false);
                return stack.copyWithCount(stack.getCount() - 2);
            }
        };
        var lookup = level.registryAccess();
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class);
                var filter = mockStatic(CoverUtilityBehaviors.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(level, target, DOWN))
                    .thenReturn(receiver);
            filter.when(() ->
                            CoverUtilityBehaviors.itemFilterPermits(eq(ItemStack.EMPTY), eq(false), any(), eq(lookup)))
                    .thenAnswer(call -> !receiver.closed);
            int sent = StructureOutputs.items(machine, outlet, stock, 0);
            assertTrue(receiver.closed);
            assertEquals(closeDuringSimulation ? 0 : 2, sent);
            assertEquals(sent, receiver.getStackInSlot(0).getCount());
            assertTrue(receiver.getStackInSlot(1).isEmpty());
            assertEquals(5 - sent, stock.getStackInSlot(0).getCount());
        }
    }

    @Test
    void changingTheReceivingControllerAfterAPartialInsertStopsTheRemainingSlots() {
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, target, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = mock(TransferSource.Items.class);
        when(receiver.transferOwner()).thenReturn(new Object());
        when(receiver.getSlots()).thenReturn(2);
        when(receiver.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        when(receiver.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        when(receiver.insertItem(eq(0), any(), eq(false), any())).thenCallRealMethod();
        when(receiver.insertItem(eq(0), any(), eq(true))).thenReturn(ItemStack.EMPTY);
        when(receiver.insertItem(eq(0), any(), eq(false))).thenAnswer(call -> {
            when(receiver.transferOwner()).thenReturn(new Object());
            return call.<ItemStack>getArgument(1).copyWithCount(3);
        });
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(level, target, DOWN))
                    .thenReturn(receiver);
            assertEquals(2, StructureOutputs.items(machine, outlet, stock, 0));
        }
        verify(receiver, never()).insertItem(eq(1), any(), eq(false));
        assertEquals(3, stock.getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aReboundFluidReceiverCannotInheritTheOriginalQuote(boolean structure) {
        var receiver = mock(TransferSource.Fluids.class);
        when(receiver.transferOwner()).thenReturn(new Object());
        var water = FluidAmount.of(Fluids.WATER, 500);
        tanks.outputs()[0].setFluid(water);
        when(receiver.fill(water, SIMULATE)).thenAnswer(call -> {
            when(receiver.transferOwner()).thenReturn(new Object());
            return 500;
        });
        if (structure) {
            var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
            try (var tracking = mockStatic(StructureTracking.class);
                    var capabilities = mockStatic(BlockCapabilities.class)) {
                capabilities
                        .when(() -> BlockCapabilities.fluidHandler(level, target, DOWN))
                        .thenReturn(receiver);
                assertEquals(0, tanks.pushStructure(machine, outlet, 1, 500));
            }
        } else {
            tanks.pushUpTo(target, 500, () -> receiver, () -> true);
        }
        verify(receiver).fill(water, SIMULATE);
        verify(receiver, never()).fill(any(), eq(EXECUTE));
        assertEquals(water, tanks.outputs()[0].getFluid());
    }

    @Test
    void replacingTheOutletDuringAPartialInsertStopsTheRemainingSlots() {
        var face = BlockPos.ZERO.east();
        var destination = face.above();
        when(level.hasChunkAt(face)).thenReturn(true);
        when(level.hasChunkAt(destination)).thenReturn(true);
        when(level.getBlockEntity(face)).thenReturn(mock(BlockEntity.class));
        var outlet = StructureOutputs.at(machine, PortChannel.ITEM_OUTPUT, destination, DOWN, true);
        var stock = new GTItemStackHandler(1);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var receiver = new GTItemStackHandler(2) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate || slot != 0) return super.insertItem(slot, stack, simulate);
                when(level.getBlockEntity(face)).thenReturn(mock(BlockEntity.class));
                super.insertItem(slot, stack.copyWithCount(2), false);
                return stack.copyWithCount(stack.getCount() - 2);
            }
        };
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(level, destination, DOWN))
                    .thenReturn(receiver);
            assertEquals(2, StructureOutputs.items(machine, outlet, stock, 0));
        }
        assertEquals(2, receiver.getStackInSlot(0).getCount());
        assertTrue(receiver.getStackInSlot(1).isEmpty());
        assertEquals(3, stock.getStackInSlot(0).getCount());
    }

    @Test
    void aWallMustStopEmittingWhenTheFirstReceiverSilentlyReplacesTheController() {
        var face = BlockPos.ZERO.east();
        var wall = mock(MultiblockPortBlockEntity.class);
        var tracker = mock(StructureTracker.class);
        when(tracker.energyOutputs()).thenReturn(List.of(face));
        when(level.hasChunkAt(face)).thenReturn(true);
        when(level.getBlockEntity(face)).thenReturn(wall);
        when(wall.isBoundTo(BlockPos.ZERO)).thenReturn(true);
        for (var side : List.of(DOWN, UP)) {
            var destination = face.relative(side);
            var receiver = mock(BlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
            when(wall.isEnergyEmittingTo(EU, side, false)).thenReturn(true);
            when(level.hasChunkAt(destination)).thenReturn(true);
            when(level.getBlockEntity(destination)).thenReturn(receiver);
            when(((EnergyBlock) receiver)
                            .doEnergyInjection(
                                    eq(EU),
                                    eq(side.getOpposite()),
                                    eq(32L),
                                    org.mockito.ArgumentMatchers.anyLong(),
                                    eq(true)))
                    .thenAnswer(call -> {
                        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
                        return 1L;
                    });
        }
        try (var tracking = mockStatic(StructureTracking.class)) {
            tracking.when(() -> StructureTracking.tracker(controller)).thenReturn(tracker);
            assertEquals(1, StructurePortHandlers.emitEnergy(machine, EU, 32, 2));
        }
    }

    @Test
    void aRemovedControllerSettlesTheFluidReceiptWithoutMarkingTheReplacementDirty() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.outputs()[0].setFluid(water);
        when(sink.fill(water, SIMULATE)).thenReturn(1000);
        when(sink.fill(water, EXECUTE)).thenAnswer(call -> {
            when(controller.isRemoved()).thenReturn(true);
            return 375;
        });
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(level, target, DOWN))
                    .thenReturn(sink);
            assertEquals(375, tanks.pushStructure(machine, outlet, 1, 1000));
        }
        assertEquals(625, tanks.outputs()[0].getAmount());
        verify(controller, never()).setChanged();
    }

    @Test
    void aFailingFluidReceiverDoesNotStrandTheLock() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var pipe = tanks.port();
        tanks.outputs()[0].setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(sink.fill(any(), eq(SIMULATE))).thenReturn(600);
        when(sink.fill(any(), eq(EXECUTE))).thenThrow(new IllegalStateException("receiver"));
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities
                    .when(() -> BlockCapabilities.fluidHandler(level, target, DOWN))
                    .thenReturn(sink);
            assertThrows(IllegalStateException.class, () -> tanks.pushStructure(machine, outlet, 1, 1000));
        }
        assertEquals(1000, pipe.drain(1000, EXECUTE).amountInt());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 3, 5})
    void removingADrillDuringDeliveryOnlyDropsTheUnacceptedStock(int accepted) {
        var stock = new BedrockDrillControllerBlockEntity.Output(machine);
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        var port = stock.port(context);
        var held = port.view(null);
        var dropped = new AtomicInteger();
        var receiver = new GTItemStackHandler(1) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                assertSame(held, port.view(null));
                assertTrue(held.extractItem(0, 5, false).isEmpty());
                if (simulate) return ItemStack.EMPTY;
                super.insertItem(slot, stack.copyWithCount(accepted), false);
                stock.drop();
                when(controller.isRemoved()).thenReturn(true);
                assertEquals(0, dropped.get());
                return stack.copyWithCount(stack.getCount() - accepted);
            }
        };
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class);
                var drops = mockStatic(GTItemDrops.class)) {
            capabilities
                    .when(() -> BlockCapabilities.itemHandler(level, target, DOWN))
                    .thenReturn(receiver);
            drops.when(() -> GTItemDrops.dropItemStack(eq(level), eq(0.5), eq(0.5), eq(0.5), any()))
                    .thenAnswer(call -> {
                        dropped.addAndGet(call.<ItemStack>getArgument(4).getCount());
                        return null;
                    });
            stock.push();
            assertTrue(stock.getStackInSlot(0).isEmpty());
            assertEquals(5 - accepted, dropped.get());
            stock.drop();
        }
        int received = receiver.getStackInSlot(0).getCount();
        assertEquals(accepted, received);
        assertEquals(5, received + dropped.get() + stock.getStackInSlot(0).getCount());
        assertEquals(5 - accepted, dropped.get());
    }
}

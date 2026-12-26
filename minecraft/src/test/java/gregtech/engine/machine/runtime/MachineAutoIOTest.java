package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.engine.machine.MachineAutoIO.Routes.NONE;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

import gregtech.api.multiblock.PortChannel;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.multiblock.BoundMachinePort;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.util.GTItemDrops;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MachineAutoIOTest {
    private final BlockEntity owner = mock(BlockEntity.class, withSettings().extraInterfaces(PanelCoverHost.class));
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, mock(MachineEffects.class));
    private final BlockEntity neighbor =
            mock(BlockEntity.class, withSettings().extraInterfaces(BoundMachinePort.class));
    private final ServerLevel level = MachineRuntimeTest.serverLevel(owner);
    private final BlockPos pos = BlockPos.ZERO.east();
    private final MachineItemStore items = new MachineItemStore(1, 1, 1, () -> {});
    private final MachineTanks tanks = new MachineTanks(2, 1, 1000, Long.MAX_VALUE, fluid -> true, () -> {});
    private final MachinePorts ports = new MachinePorts(
            runtime.context(),
            new MachineInventory(items, tanks),
            FaceConfig.ALL_SIDES,
            () -> NORTH,
            stack -> true,
            () -> true,
            null);
    private final GTFluidHandler fluids = mock(GTFluidHandler.class);
    private final GTItemHandler stacks = mock(GTItemHandler.class);
    private final EnumSet<Transfer> enabled = EnumSet.allOf(Transfer.class);
    private MachineAutoIO io;

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void configure() {
        runtime.seal();
        runtime.attach();
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(neighbor);
        when(neighbor.getBlockPos()).thenReturn(pos);
        AdjacentCapabilityCache<GTItemHandler> adjacentItems = mock(AdjacentCapabilityCache.class);
        AdjacentCapabilityCache<GTFluidHandler> adjacentFluids = mock(AdjacentCapabilityCache.class);
        when(adjacentItems.get(neighbor, WEST)).thenReturn(stacks);
        when(adjacentFluids.get(neighbor, WEST)).thenReturn(fluids);
        try (var caches = mockStatic(AdjacentCapabilityCache.class)) {
            caches.when(() -> AdjacentCapabilityCache.items(owner)).thenReturn(adjacentItems);
            caches.when(() -> AdjacentCapabilityCache.fluids(owner)).thenReturn(adjacentFluids);
            io = new MachineAutoIO(ports, enabled::contains);
        }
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

    @Test
    void declaredInputUsesTheSourceFaceAndTheSamePotionAndOrdinarySlots() {
        var source = new GTItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.POTION));
        source.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
        try (var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.itemHandler(neighbor, UP)).thenReturn(source);
            io.inputItemsAt(pos, UP);
        }
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertTrue(source.getStackInSlot(1).isEmpty());
        assertTrue(items.potionInput().getStackInSlot(0).is(Items.POTION));
        assertEquals(8, items.items().getStackInSlot(0).getCount());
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
            io.dropItems();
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

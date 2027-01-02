package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.StructurePorts;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.CapabilityRelayBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.StructurePortHandlers;
import gregtech.testjunit.VanillaTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CapabilityRelayTest {
    private static final BlockPos DESTINATION = BlockPos.ZERO.east();
    private final BlockEntity neighbor = mock(BlockEntity.class);
    private final MultiblockPortOwner first = mock(MultiblockPortOwner.class);
    private final MultiblockPortOwner second = mock(MultiblockPortOwner.class);
    private final FluidAmount water = FluidAmount.of(Fluids.WATER, 1000);
    private MultiblockPortOwner controller = first;
    private boolean connected = true;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static BlockEntityType<?> validType() {
        var type = mock(BlockEntityType.class);
        when(type.isValid(any())).thenReturn(true);
        return type;
    }

    private void attach(MachineBlockEntity machine) {
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(machine);
        when(level.getBlockState(BlockPos.ZERO)).thenReturn(machine.getBlockState());
        when(level.hasChunkAt(DESTINATION)).thenReturn(true);
        when(level.getBlockEntity(DESTINATION)).thenReturn(neighbor);
        when(neighbor.getLevel()).thenReturn(level);
        machine.seal();
        machine.setLevel(level);
        machine.onLoad();
    }

    private CapabilityRelayBlockEntity relay() {
        var machine = new CapabilityRelayBlockEntity(validType(), BlockPos.ZERO, mock(BlockState.class)) {
            @Override
            protected Target target(Direction side) {
                return connected ? new Target(DESTINATION, Direction.WEST) : null;
            }
        };
        attach(machine);
        return machine;
    }

    private StructurePortHandlers.View binding() {
        return new StructurePortHandlers.View(
                controller, MultiblockLayout.Role.ITEM_FLUID_IO, StructurePorts.DEFAULT, MachineFace.FRONT);
    }

    @Test
    void theCasingCanChangeControllerDuringFluidPreviewButNotChargeItsReplacement() {
        var machine = relay();
        var a = new FluidTankGT(1000) {
            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                var sample = super.drain(amount, action);
                if (action.simulate()) controller = second;
                return sample;
            }
        };
        var b = new FluidTankGT(1000);
        a.setFluid(water);
        b.setFluid(water);
        when(first.portFluids(any(), any())).thenReturn(a);
        when(second.portFluids(any(), any())).thenReturn(b);
        var casing = StructurePortHandlers.fluids(this::binding);
        try (var caps = mockStatic(BlockCapabilities.class)) {
            caps.when(() -> BlockCapabilities.fluidHandler(neighbor, Direction.WEST))
                    .thenReturn(casing);
            var held = machine.resolveGTFluidCapability(Direction.UP);
            assertTrue(held.drain(1000, EXECUTE).isEmpty());
            assertEquals(water, a.getFluid());
            assertEquals(water, b.getFluid());
            assertEquals(water, held.drain(1000, EXECUTE));
            assertTrue(b.isEmpty());
        }
    }

    @Test
    void aFilterPreviewDoesNotAuthorizeAnItemFromAnotherController() {
        var machine = relay();
        var a = new GTItemStackHandler(1) {
            @Override
            public ItemStack getStackInSlot(int slot) {
                controller = second;
                return super.getStackInSlot(slot);
            }
        };
        var b = new GTItemStackHandler(1);
        a.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        b.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        when(first.portItems(any(), any())).thenReturn(a);
        when(second.portItems(any(), any())).thenReturn(b);
        var casing = StructurePortHandlers.items(this::binding);
        try (var caps = mockStatic(BlockCapabilities.class)) {
            caps.when(() -> BlockCapabilities.itemHandler(neighbor, Direction.WEST))
                    .thenReturn(casing);
            var held = machine.resolveItemCapability(Direction.UP);
            assertTrue(held.extractItem(0, 1, false).isEmpty());
            assertTrue(a.getStackInSlot(0).is(Items.IRON_INGOT));
            assertTrue(b.getStackInSlot(0).is(Items.GOLD_INGOT));
            assertTrue(held.extractItem(0, 1, false).is(Items.GOLD_INGOT));
            assertTrue(b.getStackInSlot(0).isEmpty());
        }
    }

    @Test
    void aCoveredTargetMustStillHaveTheOriginalRouteAfterAdmission() {
        var machine = relay();
        var cover = mock(PanelCoverHost.class);
        when(cover.coverOwner()).thenReturn(neighbor);
        when(cover.panels()).thenReturn(new PanelCoverRuntime(cover));
        when(cover.getCover(Direction.WEST)).thenReturn(ItemStack.EMPTY);
        var store = new MachineItemStore(1, 0, () -> {});
        store.setInputFilter(stack -> {
            connected = false;
            return true;
        });
        var tanks = new MachineTanks(
                1,
                0,
                1000,
                0,
                fluid -> {
                    connected = false;
                    return true;
                },
                () -> {});
        var items = ComponentCoverAccess.items(cover, Direction.WEST, store.view());
        var fluids = ComponentCoverAccess.fluids(cover, Direction.WEST, tanks.port());
        try (var caps = mockStatic(BlockCapabilities.class)) {
            caps.when(() -> BlockCapabilities.itemHandler(neighbor, Direction.WEST))
                    .thenReturn(items);
            caps.when(() -> BlockCapabilities.fluidHandler(neighbor, Direction.WEST))
                    .thenReturn(fluids);
            var held = machine.resolveItemCapability(Direction.UP);
            assertEquals(
                    16,
                    held.insertItem(0, new ItemStack(Items.IRON_INGOT, 16), false)
                            .getCount());
            assertTrue(store.getStackInSlot(0).isEmpty());
            connected = true;
            assertEquals(0, machine.resolveGTFluidCapability(Direction.UP).fill(water, EXECUTE));
            assertTrue(tanks.inputs()[0].isEmpty());
        }
    }

    private BlockEntity toolController(MachineTanks tanks) {
        var host = mock(
                BlockEntity.class, withSettings().extraInterfaces(MultiblockPortOwner.class, FluidToolTarget.class));
        when(((MultiblockPortOwner) host).isStructureOk()).thenReturn(true);
        when(((FluidToolTarget) host).fluidToolHandler(Direction.UP, true)).thenReturn(tanks.tool(true));
        return host;
    }

    @Test
    void aFunnelFollowsANewControllerOnlyOnTheNextRequest() {
        var wall = new MultiblockPortBlockEntity(validType(), BlockPos.ZERO, mock(BlockState.class)) {
            @Override
            protected BlockPos controllerPos() {
                return DESTINATION;
            }
        };
        attach(wall);
        var a = new MachineTanks(
                1,
                0,
                1000,
                0,
                fluid -> {
                    controller = second;
                    return true;
                },
                () -> {});
        var b = new MachineTanks(1, 0, 1000, 0, fluid -> true, () -> {});
        var oldHost = toolController(a);
        var nextHost = toolController(b);
        when(wall.getLevel().getBlockEntity(DESTINATION)).thenAnswer(call -> controller == first ? oldHost : nextHost);
        var held = wall.fluidToolHandler(Direction.UP, true);
        assertEquals(0, held.fill(water, EXECUTE));
        assertTrue(a.inputs()[0].isEmpty());
        assertTrue(b.inputs()[0].isEmpty());
        assertEquals(1000, held.fill(water, EXECUTE));
        assertEquals(water, b.inputs()[0].getFluid());
    }
}

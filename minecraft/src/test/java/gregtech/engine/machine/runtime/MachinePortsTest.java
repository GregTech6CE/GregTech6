package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemStore;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MachinePortsTest {
    private final PartContext context = mock(PartContext.class);
    private final MachineTanks tanks = new MachineTanks(1, 2, 1000, 1000, stack -> true, () -> {});
    private final MachineInventory inventory = new MachineInventory(new MachineItemStore(1, 1, 0, () -> {}), tanks);
    private final FaceConfig faces =
            FaceConfig.builder().fluidOut(FaceConfig.BOTTOM).build();

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    MachinePortsTest() {
        var owner = mock(BlockEntity.class);
        var level = mock(Level.class);
        when(context.owner()).thenReturn(owner);
        when(owner.getLevel()).thenReturn(level);
        when(context.canRead()).thenReturn(true);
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

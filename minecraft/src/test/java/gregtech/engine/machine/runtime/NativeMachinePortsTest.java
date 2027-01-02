package gregtech.engine.machine.runtime;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.EAST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.testjunit.VanillaTestBootstrap;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.inventory.GTItemStackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class NativeMachinePortsTest {
    private static final class Host extends MachineBlockEntity {
        final GTItemStackHandler items = new GTItemStackHandler();
        final FluidTankGT tank = new FluidTankGT(1000);
        final GTEnergyStorage energy = mock(GTEnergyStorage.class);

        Host() {
            super(null, BlockPos.ZERO, mock(BlockState.class), StateFormat.FLAT);
            exposeItems(side -> items);
            exposeFluids(side -> tank);
            exposeEnergy(side -> energy);
            seal();
        }

//? if >=1.21.1 {
        /*@Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
*///?}
    }

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void validNativeWriteChecksIdentityOnceWithoutChargingSubsequentReads() {
        var host = new Host();
        var level = MachineRuntimeTest.serverLevel(mock(BlockEntity.class));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(host);
        host.setLevel(level);
        host.onLoad();
        var view = host.resolveGTFluidCapability(EAST);
        var water = FluidAmount.of(Fluids.WATER, 100);
        clearInvocations(level);
        assertEquals(100, view.fill(water, EXECUTE));
        assertEquals(water, host.tank.getFluid());
        assertEquals(water, view.getFluidInTank(0));
        assertEquals(water, view.drain(water, SIMULATE));
        verify(level).hasChunkAt(BlockPos.ZERO);
        verify(level).getBlockEntity(BlockPos.ZERO);
    }

    private enum Write {
        INSERT,
        EXTRACT,
        FILL,
        DRAIN_STACK,
        DRAIN_AMOUNT,
        RECEIVE_FE,
        EXTRACT_FE
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void cachedNativeViewsRecheckTheWorldOnlyWhenCommitting(Write write) {
        var host = new Host();
        var replacement = mock(BlockEntity.class);
        var level = MachineRuntimeTest.serverLevel(replacement);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(host);
        host.setLevel(level);
        host.onLoad();

        var stack = new ItemStack(Items.IRON_INGOT, 3);
        var water = FluidAmount.of(Fluids.WATER, 100);
        host.items.setStackInSlot(0, stack.copy());
        host.tank.setFluid(water);
        when(host.energy.receiveEnergy(10, true)).thenReturn(10);
        when(host.energy.extractEnergy(10, true)).thenReturn(10);
        var items = host.resolveItemCapability(EAST);
        var fluids = host.resolveGTFluidCapability(EAST);
        var energy = host.resolveEnergyCapability(EAST);
        clearInvocations(level);
        assertEquals(3, items.getStackInSlot(0).getCount());
        assertTrue(items.insertItem(0, stack, true).isEmpty());
        assertEquals(3, items.extractItem(0, 3, true).getCount());
        assertEquals(water, fluids.getFluidInTank(0));
        assertEquals(100, fluids.fill(water, SIMULATE));
        assertEquals(water, fluids.drain(water, SIMULATE));
        assertEquals(water, fluids.drain(100, SIMULATE));
        assertEquals(10, energy.receiveEnergy(10, true));
        assertEquals(10, energy.extractEnergy(10, true));
        verify(level, never()).hasChunkAt(BlockPos.ZERO);
        verify(level, never()).getBlockEntity(BlockPos.ZERO);

        // The old instance has not received setRemoved or an unload notification yet.
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        switch (write) {
            case INSERT -> assertEquals(3, items.insertItem(0, stack, false).getCount());
            case EXTRACT -> assertTrue(items.extractItem(0, 3, false).isEmpty());
            case FILL -> assertEquals(0, fluids.fill(water, EXECUTE));
            case DRAIN_STACK -> assertTrue(fluids.drain(water, EXECUTE).isEmpty());
            case DRAIN_AMOUNT -> assertTrue(fluids.drain(100, EXECUTE).isEmpty());
            case RECEIVE_FE -> assertEquals(0, energy.receiveEnergy(10, false));
            case EXTRACT_FE -> assertEquals(0, energy.extractEnergy(10, false));
        }
        assertEquals(3, host.items.getStackInSlot(0).getCount());
        assertEquals(water, host.tank.getFluid());
        verify(host.energy, never()).receiveEnergy(10, false);
        verify(host.energy, never()).extractEnergy(10, false);
        assertEquals(0, items.getSlots());
        assertEquals(0, fluids.getTanks());
        assertNull(host.resolveEnergyCapability(EAST));
        verify(level).hasChunkAt(BlockPos.ZERO);
        verify(level).getBlockEntity(BlockPos.ZERO);
    }
}

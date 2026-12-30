package gregtech.engine.multiblock;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortRule;
import gregtech.api.multiblock.StructurePorts;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineTanks;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StructurePortHandlersTest {
    private final MultiblockPortOwner owner = mock(MultiblockPortOwner.class);
    private StructurePortHandlers.View binding;

    @BeforeAll
    static void bootstrapRegistries() {
        TestGameCompat.bootstrapRegistries();
    }

    private StructurePortHandlers.View view(StructurePorts rules) {
        return new StructurePortHandlers.View(owner, MultiblockLayout.Role.ITEM_FLUID_IO, rules, MachineFace.FRONT);
    }

    @Test
    void itemPreviewDoesNotAuthorizeExtractionUnderChangedCellRules() {
        var stock = new GTItemStackHandler(1) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                var result = super.extractItem(slot, amount, simulate);
                if (simulate)
                    binding = view(StructurePorts.builder()
                            .itemOutput(PortRule.ALL.filter("minecraft:gold_ingot"))
                            .build());
                return result;
            }
        };
        stock.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        when(owner.portItems(any(), any())).thenReturn(stock);
        binding = view(StructurePorts.DEFAULT);
        var port = StructurePortHandlers.items(() -> binding);
        assertTrue(port.extractItem(0, 1, false).isEmpty());
        assertEquals(1, stock.getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void losingTheBindingBetweenTanksStopsAtTheAmountAlreadyTransferred(boolean filling) {
        var tanks = new MachineTanks(filling ? 2 : 0, filling ? 0 : 2, 250, 250, f -> true, () -> binding = null);
        var physical = filling ? tanks.inputs() : tanks.outputs();
        var water = FluidAmount.of(Fluids.WATER, 500);
        if (!filling) for (var tank : physical) tank.setFluid(water.withAmount(250));
        when(owner.portFluids(any(), any())).thenReturn(tanks.port());
        when(owner.portFluidTank(any(), anyInt(), any())).thenAnswer(call -> physical[call.<Integer>getArgument(1)]);
        binding = view(StructurePorts.builder()
                .fluidInput(PortRule.ALL.slots(0, 1))
                .fluidOutput(PortRule.ALL.slots(0, 1))
                .build());
        var port = StructurePortHandlers.fluids(() -> binding);
        assertEquals(
                500,
                filling ? port.fill(water, SIMULATE) : port.drain(500, SIMULATE).amountInt());
        assertEquals(
                250,
                filling ? port.fill(water, EXECUTE) : port.drain(500, EXECUTE).amountInt());
        assertEquals(filling ? 250 : 0, physical[0].getAmount());
        assertEquals(filling ? 0 : 250, physical[1].getAmount());
        assertEquals(0, port.getTanks());
    }
}

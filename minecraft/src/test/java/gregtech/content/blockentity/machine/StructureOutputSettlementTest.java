package gregtech.content.blockentity.machine;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.content.blockentity.machine.LightningRodControllerBlockEntity.PACKET;
import static gregtech.content.multiblock.OriginalMultiblockOutputRules.LIGHTNING_ENERGY;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.DOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import gregtech.api.multiblock.PortChannel;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.util.GTItemDrops;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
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
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

class StructureOutputSettlementTest {
    private final BlockEntity controller = mock(BlockEntity.class);
    private final TrackedMultiblock machine = mock(TrackedMultiblock.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private final BlockPos target = BlockPos.ZERO.above();
    private final PartContext context = mock(PartContext.class);
    private final ProcessTanks tanks = new ProcessTanks(context, 1000, 1000);
    private final GTFluidHandler sink = mock(GTFluidHandler.class);

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
        /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
            Bootstrap.bootStrap();
        }
*///?} else {
        try (var ignored = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
//?}
    }

    @BeforeEach
    void configure() {
        when(machine.trackedEntity()).thenReturn(controller);
        when(controller.getLevel()).thenReturn(level);
        when(controller.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        when(controller.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.hasChunkAt(target)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(controller);
        when(context.canRead()).thenReturn(true);
        when(context.canMutate()).thenReturn(true);
    }

    @Test
    void lightningOutputCannotBeExtractedAgainDuringDelivery() {
        var rod = mock(LightningRodControllerBlockEntity.class, CALLS_REAL_METHODS);
        doReturn(true).when(rod).isStructureOk();
        doReturn(true).when(rod).permitsTransfer(true);
        doNothing().when(rod).setChanged();
        var saved = new CompoundTag();
        saved.putLong("gt.energy", 2 * PACKET);
        rod.readMachine(saved, null);
        try (var outputs = mockStatic(StructureOutputs.class)) {
            outputs.when(() -> StructureOutputs.energy(rod, LIGHTNING_ENERGY, EU, PACKET, 2))
                    .thenAnswer(call -> {
                        assertEquals(0, rod.doEnergyExtraction(EU, DOWN, PACKET, 2, true));
                        return 1L;
                    });
            rod.tickServer(level);
            outputs.verify(() -> StructureOutputs.energy(rod, LIGHTNING_ENERGY, EU, PACKET, 2));
        }
        assertEquals(1, rod.doEnergyExtraction(EU, DOWN, PACKET, 2, true));
        assertEquals(0, rod.getEnergyStored(EU, DOWN));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 375, 1000})
    void structureFluidReceiptExcludesAllRetainedOutputViews(int accepted) {
        var pipe = tanks.ports(stack -> true);
        var tap = pipe.tool(false);
        var single = tanks.outputPort();
        var water = FluidAmount.of(Fluids.WATER, 1000);
        tanks.output.setFluid(water);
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
            capabilities.when(() -> BlockCapabilities.fluidHandler(level, target, DOWN)).thenReturn(sink);
            assertEquals(accepted, tanks.pushStructure(machine, outlet, 1, 1000));
        }
        assertEquals(accepted, received.get());
        assertEquals(1000, received.get() + tanks.output.getAmount());
        assertEquals(1000 - accepted, tap.drain(1000, EXECUTE).amountInt());
    }

    @Test
    void aFailingFluidReceiverDoesNotStrandTheLock() {
        var outlet = StructureOutputs.at(machine, PortChannel.FLUID_OUTPUT, target, DOWN, true);
        var pipe = tanks.ports(stack -> true);
        tanks.output.setFluid(FluidAmount.of(Fluids.WATER, 1000));
        when(sink.fill(any(), eq(SIMULATE))).thenReturn(600);
        when(sink.fill(any(), eq(EXECUTE))).thenThrow(new IllegalStateException("receiver"));
        try (var tracking = mockStatic(StructureTracking.class);
                var capabilities = mockStatic(BlockCapabilities.class)) {
            capabilities.when(() -> BlockCapabilities.fluidHandler(level, target, DOWN)).thenReturn(sink);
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
            capabilities.when(() -> BlockCapabilities.itemHandler(level, target, DOWN)).thenReturn(receiver);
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

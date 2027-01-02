package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.RU;
import static net.minecraft.core.Direction.DOWN;
import static net.minecraft.core.Direction.UP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.content.blockentity.machine.KineticRotationEngineBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FuelCycle;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.RotationEngineSpec;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EnergySettlementTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private final MachineBlockEntity source =
            mock(MachineBlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
    private final ServerLevel level = MachineRuntimeTest.serverLevel(source);

    private EnergyBlock receiver(Direction side) {
        var target = BlockPos.ZERO.relative(side);
        var block = mock(BlockEntity.class, withSettings().extraInterfaces(EnergyBlock.class));
        when(level.hasChunkAt(target)).thenReturn(true);
        when(level.getBlockEntity(target)).thenReturn(block);
        return (EnergyBlock) block;
    }

    @Test
    void aConfirmedPacketIsPaidEvenIfRevokingTheEmitterThrows() {
        var failure = new IllegalStateException("invalidation");
        var runtime = new DefaultMachineRuntime(source) {
            @Override
            protected void flushChanges(Set<Change> changes) {}

            @Override
            protected void invalidatePorts() {
                if (!context().canRead()) throw failure;
            }
        };
        runtime.seal();
        runtime.attach();
        when(source.revalidateAfterCallback())
                .thenAnswer(call -> runtime.context().revalidate());
        when(receiver(UP).doEnergyInjection(EU, DOWN, 32, 1, true)).thenAnswer(call -> {
            when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(false);
            return 1L;
        });
        var buffer = EnergyBuffer.generator(
                runtime.context(),
                32,
                1,
                2,
                (size, count, receipt) -> EnergyTransfer.emitEnergyToSide(EU, UP, size, count, source, receipt));
        buffer.restore(64);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> buffer.emit(1)));
        assertEquals(32, buffer.stored());
        assertEquals(32, buffer.meter().output(2));
        assertFalse(buffer.sending());
    }

    @Test
    void aLaterFaceFailurePaysOnlyEarlierReceiptsAtTheInputCost() {
        var runtime = new RecordingRuntime(source);
        runtime.seal();
        runtime.attach();
        var emitter = (EnergyBlock) source;
        when(source.permitsTransfer(false)).thenReturn(true);
        when(source.revalidateAfterCallback())
                .thenAnswer(call -> runtime.context().revalidate());
        when(emitter.isEnergyEmittingTo(EU, DOWN, false)).thenReturn(true);
        when(emitter.isEnergyEmittingTo(EU, UP, false)).thenReturn(true);
        when(receiver(DOWN).doEnergyInjection(EU, UP, 32, 3, true)).thenReturn(1L);
        var failure = new IllegalStateException("receiver");
        when(receiver(UP).doEnergyInjection(EU, DOWN, 32, 2, true)).thenThrow(failure);
        var buffer = new EnergyBuffer(runtime.context());
        var meter = new EnergyConversionMeter();
        buffer.restore(48);
        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> buffer.dispatchPackets(
                                16,
                                32,
                                3,
                                1,
                                meter,
                                (size, count, receipt) ->
                                        EnergyTransfer.emitEnergyToNetwork(EU, size, count, emitter, receipt))));
        assertEquals(32, buffer.stored());
        assertEquals(32, meter.output(2));
        assertFalse(buffer.sending());
        assertEquals(List.of(Set.of(Change.SAVE)), runtime.changes);
    }

    @Test
    void rotationEngineKeepsThePulledPacketWhenItsSourceSuspendsIt() {
        var type = mock(BlockEntityType.class);
        when(type.isValid(any())).thenReturn(true);
        var spec = new RotationEngineSpec("rotation", null, 1, 32, 16, 1, 1);
        var engine = new KineticRotationEngineBlockEntity(type, BlockPos.ZERO, mock(BlockState.class), spec);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(engine);
        engine.seal();
        engine.setLevel(level);
        engine.onLoad();
        var supplier = receiver(DOWN);
        when(supplier.isEnergyEmittingTo(RU, UP, false)).thenReturn(true);
        when(supplier.getEnergyOffered(RU, UP, 32)).thenReturn(2L);
        when(supplier.doEnergyExtraction(RU, UP, 32, 2, true)).thenAnswer(call -> {
            assertEquals(0, engine.doEnergyInjection(RU, DOWN, 32, 2, true));
            engine.onChunkUnloaded();
            return 1L;
        });
        engine.tick();
        assertEquals(32, engine.storedRu());
        assertEquals(32, engine.conversionMeter().input(1));
        engine.onLoad();
        assertEquals(1, engine.doEnergyInjection(RU, DOWN, 32, 2, true));
    }

    @Test
    void fuelChargesDebitTheLongTankRatherThanReplacingItWithTheMatchingWindow() {
        var runtime = new RecordingRuntime(source);
        runtime.seal();
        runtime.attach();
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var map = new RecipeMap(RecipeMapSpec.builder("test.long_tank", "Fuel", "test")
                .fluids(1, 0, 1)
                .build());
        try {
            var recipe = map.addRecipe(new Recipe(null, null, null, new FluidAmount[] {water}, null, 1, -32, 0));
            var tanks = new MachineTanks(1, 0, 4_000_000_000L, 0, fluid -> true, () -> {});
            var tank = tanks.inputs()[0];
            tank.setFluid(water.withAmount(3_000_000_000L));
            var output = new EnergyBuffer(runtime.context());
            var fuel = new FuelCycle(runtime.context(), map, 10000, tanks, output);
            runtime.serverTick(level, ignored -> fuel.burn(32, false));
            assertEquals(32, output.stored());
            assertEquals(water.withAmount(2_999_999_000L), tank.getFluid());

            recipe.withPresenceFluidInputs(0);
            runtime.serverTick(level, ignored -> fuel.burn(32, false));
            assertEquals(32, output.stored());
            assertEquals(water.withAmount(2_999_999_000L), tank.getFluid());
        } finally {
            RecipeMap.unregister(map);
        }
    }
}

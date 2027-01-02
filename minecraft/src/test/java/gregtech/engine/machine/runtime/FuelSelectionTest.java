package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.HotFluidFuelCycle;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FuelCycle;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FuelSelectionTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private final RecipeMap map = new RecipeMap(RecipeMapSpec.builder("test.fuel.selection", "Fuel", "test")
            .fluids(1, 1, 1)
            .build());
    private final FluidAmount fuel = FluidAmount.of(Fluids.LAVA, 10);
    private final FluidAmount water = FluidAmount.of(Fluids.WATER, 1);
    private final FluidTankGT hot = new FluidTankGT(100);
    private final FluidTankGT cold = new FluidTankGT(Long.MAX_VALUE);
    private final HeatExchangerRules.Settings settings =
            new HeatExchangerRules.Settings(64, 10000, map.internalName, "HU");

    @AfterEach
    void unregister() {
        RecipeMap.unregister(map);
    }

    private static Recipe row(FluidAmount input, FluidAmount output, int ticks, int priority) {
        return new Recipe(null, null, null, new FluidAmount[] {input}, new FluidAmount[] {output}, ticks, -32, 0)
                .withPriority(priority);
    }

    @Test
    void exchangerRechecksTheSurvivingBaselineRowAfterReloadAndWhenTheColdTankChanges() {
        var first = map.addRecipe(row(fuel, water, 1, 0));
        map.captureBaseline(null);
        hot.setFluid(fuel);
        assertEquals(32, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertEquals(water, cold.getFluid());

        var better = map.addRecipe(row(fuel, fuel.withAmount(1), 2, 10));
        assertSame(better, map.findRecipe(List.of(), List.of(fuel), false, 0, 0));
        hot.setFluid(fuel);
        assertEquals(32, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertEquals(water.withAmount(2), cold.getFluid());
        cold.setEmpty();
        hot.setFluid(fuel);
        assertEquals(64, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertEquals(fuel.withAmount(1), cold.getFluid());

        assertEquals(1, map.restoreBaseline());
        assertSame(first, map.findRecipe(List.of(), List.of(fuel), false, 0, 0));
        hot.setFluid(fuel);
        assertFalse(HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).active());
        assertEquals(fuel, hot.getFluid());
        cold.setEmpty();
        assertEquals(32, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertTrue(hot.isEmpty());
    }

    @Test
    void aShortBatchCanExpireButACompleteSmallerVariantCanRun() {
        map.addRecipe(row(fuel.withAmount(20), water, 2, 10));
        hot.setFluid(fuel);
        assertFalse(HotFluidFuelCycle.charge(settings, hot, cold, 0, 1).active());
        assertEquals(fuel, hot.getFluid());
        assertFalse(HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).active());
        assertTrue(hot.isEmpty());
        map.addRecipe(row(fuel, water, 1, 0));
        hot.setFluid(fuel);
        assertEquals(32, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        hot.setFluid(fuel.withAmount(20));
        assertEquals(64, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertEquals(water.withAmount(2), cold.getFluid());
    }

    @Test
    void disabledDisplayAndRetainedRowsNeverProduceHeat() {
        var disabled = map.addRecipe(row(fuel, water, 5, 50));
        disabled.enabled = false;
        map.addRecipe(row(fuel, water, 4, 40), RecipeMap.Registration.DISPLAY);
        map.addRecipe(row(fuel, water, 3, 30).withPresenceFluidInputs(0));
        map.addRecipe(row(fuel, water, 2, 20).withCatalystFluidInputs(0));
        hot.setFluid(fuel);
        assertFalse(HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).active());
        assertEquals(fuel, hot.getFluid());
        assertTrue(cold.isEmpty());
        map.addRecipe(row(fuel, water, 1, 0));
        assertEquals(32, HotFluidFuelCycle.charge(settings, hot, cold, 0, 0).heat());
        assertEquals(water, cold.getFluid());
    }

    @Test
    void generatorFallsThroughBlockedExhaustAndHardEnergyLimitWithoutPurgingFuel() {
        var owner = mock(BlockEntity.class);
        var level = MachineRuntimeTest.serverLevel(owner);
        var runtime = new RecordingRuntime(owner);
        runtime.seal();
        runtime.attach();
        var energy = new EnergyBuffer(runtime.context(), 48);
        var tanks = MachineTanks.pair(runtime.context(), 10, 2, map::containsInput);
        var cycle = new FuelCycle(runtime.context(), map, 10000, tanks, energy);
        var high = map.addRecipe(row(fuel, fuel.withAmount(1), 2, 10));
        var low = map.addRecipe(row(water.withAmount(10), water, 1, 0)
                .withFluidChoices(0, new InputChoices<>(Set.of(Fluids.WATER, Fluids.LAVA), Set.of())));
        assertSame(high, map.findRecipe(List.of(), List.of(fuel), false, 0, 0));
        tanks.inputs()[0].setFluid(fuel);
        tanks.outputs()[0].setFluid(water.withAmount(2));
        runtime.serverTick(level, ignored -> cycle.burn());
        assertEquals(0, energy.stored());
        assertEquals(fuel, tanks.inputs()[0].getFluid());
        tanks.outputs()[0].setFluid(water);
        runtime.serverTick(level, ignored -> cycle.burn());
        assertEquals(32, energy.stored());
        assertTrue(tanks.inputs()[0].isEmpty());
        assertEquals(water.withAmount(2), tanks.outputs()[0].getFluid());

        energy.restore(0);
        tanks.inputs()[0].setFluid(fuel);
        tanks.outputs()[0].setEmpty();
        runtime.serverTick(level, ignored -> cycle.burn());
        assertEquals(32, energy.stored());
        assertEquals(water, tanks.outputs()[0].getFluid());
        low.enabled = false;
        tanks.inputs()[0].setFluid(fuel);
        runtime.serverTick(level, ignored -> cycle.burn());
        assertEquals(fuel, tanks.inputs()[0].getFluid());
    }
}

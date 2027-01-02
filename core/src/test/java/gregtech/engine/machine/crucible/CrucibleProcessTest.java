package gregtech.engine.machine.crucible;

import static gregtech.api.material.GTValues.U;
import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.engine.machine.OriginalCrucibleDefinitions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CrucibleProcessTest {
    private final List<CrucibleMaterialStack> charge = new ArrayList<>();

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void onlyNewSolidFeedLosesMassInAHotVessel() {
        var state = new ThermalState(620, 620, 0, 100);
        for (int i = 0; i < 27; i++) {
            state = feed(state, U / 9, 289);
            CrucibleProcess.process(charge, state, false);
            state = ThermalStep.advance(state, 289, hullMass() + CrucibleMaterialStack.weight(charge));
        }
        assertEquals(2 * U, CrucibleMaterialStack.total(charge));
        CrucibleProcess.process(charge, state, false);
        assertEquals(2 * U, CrucibleMaterialStack.total(charge));
    }

    @Test
    void heatingAndFeedingInTheSameTickRespectEachPortionsPhase() {
        for (long feedTemperature : new long[] {289, 620}) {
            charge.clear();
            charge.add(CrucibleMaterialStack.of(Materials.Rubber, 3 * U));
            var state = feed(new ThermalState(620, 289, 0, 100), 3 * U, feedTemperature);
            CrucibleProcess.process(charge, state, false);
            // The old 3 U melt to 2 U. Only a cold second portion should lose another 1 U.
            assertEquals(feedTemperature == 289 ? 4 * U : 5 * U, CrucibleMaterialStack.total(charge));
        }
    }

    @Test
    void aColdFeedCannotUndoAPendingMelt() {
        long melting = Materials.Rubber.getMeltingPoint();
        charge.add(CrucibleMaterialStack.of(Materials.Rubber, 3 * U));
        var state = CrucibleProcess.admit(
                charge,
                List.of(CrucibleMaterialStack.of(Materials.Rubber, 3 * U)),
                CrucibleHazards.SMALL.capacity(),
                hullMass(),
                new ThermalState(melting, melting - 1, 0, 100),
                289);
        assertNotNull(state);
        assertTrue(state.temperatureK() < melting);
        assertEquals(5 * U, CrucibleMaterialStack.total(charge));
    }

    @Test
    void aRealRemeltStillAppliesTheYield() {
        charge.add(CrucibleMaterialStack.of(Materials.Rubber, 9 * U));
        var hot = CrucibleProcess.settleHeating(charge, new ThermalState(620, 289, 0, 100));
        assertEquals(6 * U, CrucibleMaterialStack.total(charge));
        CrucibleProcess.process(charge, hot, false);
        assertEquals(6 * U, CrucibleMaterialStack.total(charge));
        CrucibleProcess.process(charge, new ThermalState(289, 620, 0, 100), false);
        CrucibleProcess.process(charge, new ThermalState(620, 289, 0, 100), false);
        assertEquals(4 * U, CrucibleMaterialStack.total(charge));
    }

    @Test
    void soulariumCrucibleAlloyStillProducesWhileRetiredEioAlloysDoNot() {
        charge.add(CrucibleMaterialStack.of(Materials.Soulsand, 9 * U));
        charge.add(CrucibleMaterialStack.of(Materials.Gold, U));
        CrucibleProcess.process(charge, new ThermalState(1400, 1400, 0, 100), false);
        assertEquals(1, charge.size());
        assertSame(Materials.Soularium, charge.get(0).material.resolve());
        assertEquals(U, charge.get(0).amount);

        charge.clear();
        charge.add(CrucibleMaterialStack.of(Materials.Steel, U));
        charge.add(CrucibleMaterialStack.of(Materials.Silicon, U));
        CrucibleProcess.process(charge, new ThermalState(1900, 1900, 0, 100), false);
        assertEquals(2, charge.size());
        assertTrue(charge.stream().anyMatch(s -> s.material.resolve() == Materials.Steel && s.amount == U));
        assertTrue(charge.stream().anyMatch(s -> s.material.resolve() == Materials.Silicon && s.amount == U));

        charge.clear();
        charge.add(CrucibleMaterialStack.of(Materials.WroughtIron, U));
        charge.add(CrucibleMaterialStack.of(Materials.Redstone, U));
        CrucibleProcess.process(charge, new ThermalState(1300, 1300, 0, 100), false);
        assertEquals(2, charge.size());
        assertTrue(charge.stream().anyMatch(s -> s.material.resolve() == Materials.WroughtIron && s.amount == U));
        assertTrue(charge.stream().anyMatch(s -> s.material.resolve() == Materials.Redstone && s.amount == U));
    }

    @Test
    void unpackSolidAppliesSelfMeltYieldOnceAndRespectsDirectThresholds() {
        var bronze = List.of(CrucibleMaterialStack.of(Materials.Bronze, U));
        assertFalse(CrucibleProcess.shouldUnpackDirectly(bronze, 293, false));
        assertTrue(CrucibleProcess.shouldUnpackDirectly(bronze, Materials.Bronze.getMeltingPoint(), false));

        var gunpowder = List.of(CrucibleMaterialStack.of(Materials.Gunpowder, U));
        assertFalse(CrucibleProcess.shouldUnpackDirectly(gunpowder, 293, false));
        assertTrue(CrucibleProcess.shouldUnpackDirectly(gunpowder, 320, false));

        var acid = List.of(CrucibleMaterialStack.of(Materials.SulfuricAcid, U));
        long frozenAcidTemp = Materials.SulfuricAcid.getMeltingPoint() - 10L;
        assertTrue(CrucibleProcess.shouldUnpackDirectly(acid, frozenAcidTemp, false));
        assertFalse(CrucibleProcess.shouldUnpackDirectly(acid, frozenAcidTemp, true));

        charge.clear();
        var state = CrucibleProcess.unpackSolid(
                charge, List.of(CrucibleMaterialStack.of(Materials.Rubber, 3 * U)), new ThermalState(620, 289, 0, 100));
        assertEquals(2 * U, CrucibleMaterialStack.total(charge));
        assertEquals(620, state.previousTemperatureK());
        CrucibleProcess.process(charge, state, false);
        assertEquals(2 * U, CrucibleMaterialStack.total(charge));
    }

    private ThermalState feed(ThermalState state, long amount, long temperature) {
        var mixed = CrucibleProcess.admit(
                charge,
                List.of(CrucibleMaterialStack.of(Materials.Rubber, amount)),
                CrucibleHazards.SMALL.capacity(),
                hullMass(),
                state,
                temperature);
        assertNotNull(mixed);
        assertTrue(mixed.temperatureK() >= Materials.Rubber.getMeltingPoint());
        return mixed;
    }

    private static double hullMass() {
        return OriginalCrucibleDefinitions.get("smelting_crucible_steel").smeltingThermalMassKg();
    }
}

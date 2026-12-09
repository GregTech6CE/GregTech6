package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.material.MaterialDecompositionRule;
import gregtech.api.addon.material.MaterialKey;
import gregtech.api.addon.material.MaterialProcessKeys;
import gregtech.api.material.GTValues;
import gregtech.content.material.MaterialDefinitions;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.material.MaterialInfoRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MaterialDecompositionPlannerTest {
    @BeforeAll
    static void init() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void everyRoutedMaterialHasOneCompleteDeclaration() {
        int routed = 0;
        int phaseOnly = 0;
        for (var declaration : MaterialDefinitions.declarations()) {
            var declarationProcess = declaration.info().processes().findSingle(MaterialProcessKeys.DECOMPOSITION);
            if (declarationProcess.isEmpty()) continue;
            var rule = declarationProcess.orElseThrow().value();
            boolean centrifuge = rule.routes().contains(MaterialDecompositionRule.Route.CENTRIFUGE);
            boolean electrolyser = rule.routes().contains(MaterialDecompositionRule.Route.ELECTROLYSER);
            if (centrifuge || electrolyser) routed++;
            else phaseOnly++;
            var published = MaterialInfoRegistry.processes(new MaterialKey(declaration.name()))
                    .findSingle(MaterialProcessKeys.DECOMPOSITION)
                    .orElseThrow(() -> new AssertionError("missing decomposition rule: " + declaration.name()));
            assertEquals(rule, published.value());
            if (centrifuge || electrolyser)
                assertFalse(declaration.info().composition().parts().isEmpty(), declaration.name());
        }
        assertEquals(250, routed);
        assertEquals(11, phaseOnly);
    }

    @Test
    void powelliteSolidPlanKeepsElectrolyserSelectorAndOrderedOutputs() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("Powellite");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Powellite"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 6, 2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        var plan = result.plan();
        assertEquals(6L, plan.divider());
        assertEquals(6L * GTValues.U, plan.inputUnits());
        assertTrue(plan.electrolyserCatalyst());
        assertEquals(
                java.util.List.of(
                        new MaterialDecompositionPlanner.DustOutput(new MaterialKey("Calcium"), GTValues.U),
                        new MaterialDecompositionPlanner.DustOutput(new MaterialKey("Molybdenum"), GTValues.U)),
                plan.itemOutputs());
        assertEquals(
                java.util.List.of(new MaterialDecompositionPlanner.FluidOutput(
                        new MaterialKey("Oxygen"), MaterialDecompositionRule.Phase.GAS, "oxygen", 4000, true)),
                plan.fluidOutputs());
        assertEquals(0, plan.droppedItemOutputs());
        assertEquals(0, plan.droppedFluidOutputs());
    }

    @Test
    void declaredWaterPhasesRemainAvailableWithoutInventingARoute() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("Water");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Water"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        assertTrue(rule.routes().isEmpty());
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID, "minecraft:water", GTValues.U, 1000)));
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.GAS, "steam", GTValues.U, 160000)));
        assertEquals(
                MaterialDecompositionPlanner.Status.NO_PERMISSION,
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 2, 2)
                        .status());
    }

    @Test
    void decompositionReusesSharedFluidUnitFacts() {
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Chocolate"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        var shared = MaterialFluidUnits.explicit("Chocolate", "liquid").orElseThrow();
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID,
                        shared.registryName(),
                        shared.referenceUnits(),
                        shared.referenceMillibuckets())));
        assertEquals(144, UnitConversion.fluidAmount(GTValues.U, 144, GTValues.U, false));
    }

    @Test
    void hexafluorosilicicAcidElectrolysisRestoresSourceLiquidInput() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("HexafluorosilicicAcid");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("HexafluorosilicicAcid"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID, "hexafluorosilicicacid", GTValues.U, 1000)));
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 6, 2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        var plan = result.plan();
        assertEquals(9L, plan.divider());
        assertEquals(
                List.of(new MaterialDecompositionPlanner.FluidInput(
                        MaterialDecompositionRule.Phase.LIQUID, "hexafluorosilicicacid", 9000, true)),
                plan.fluidInputs());
        assertEquals(
                List.of(new MaterialDecompositionPlanner.DustOutput(new MaterialKey("Silicon"), GTValues.U)),
                plan.itemOutputs());
        assertEquals(
                List.of(
                        new MaterialDecompositionPlanner.FluidOutput(
                                new MaterialKey("Hydrogen"),
                                MaterialDecompositionRule.Phase.GAS,
                                "Hydrogen",
                                2000,
                                false),
                        new MaterialDecompositionPlanner.FluidOutput(
                                new MaterialKey("Fluorine"),
                                MaterialDecompositionRule.Phase.GAS,
                                "Fluorine",
                                6000,
                                false)),
                plan.fluidOutputs());
        assertEquals(126L, plan.eut());
        assertEquals(2628L, plan.duration());
        assertTrue(plan.electrolyserCatalyst());
    }

    @Test
    void blackVitriolElectrolysisRestoresSourceLiquidInput() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("BlackVitriol");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("BlackVitriol"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID, "blackvitriol", GTValues.U, 1000)));
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 6, 2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        var plan = result.plan();
        assertEquals(2L, plan.divider());
        assertEquals(
                List.of(new MaterialDecompositionPlanner.FluidInput(
                        MaterialDecompositionRule.Phase.LIQUID, "blackvitriol", 2000, true)),
                plan.fluidInputs());
        assertEquals(
                List.of(
                        new MaterialDecompositionPlanner.DustOutput(new MaterialKey("Iron"), GTValues.U),
                        new MaterialDecompositionPlanner.DustOutput(new MaterialKey("Sulfur"), GTValues.U)),
                plan.itemOutputs());
        assertTrue(plan.fluidOutputs().isEmpty());
        assertEquals(28L, plan.eut());
        assertEquals(584L, plan.duration());
        assertTrue(plan.electrolyserCatalyst());
    }

    @Test
    void absentFluidBindingDoesNotInventAUnitlessInput() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("AluminiumAlloy");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("AluminiumAlloy"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.CENTRIFUGE, 6, 2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        assertTrue(result.plan().fluidInputs().isEmpty());
        assertFalse(result.plan().itemOutputs().isEmpty());
    }

    @Test
    void glowstoneRetainsSolidFallbackAndDeclaredGasScale() {
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Glowstone"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        assertTrue(rule.keepSolidInput());
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID, "molten.glowstone", GTValues.U, 144)));
        assertTrue(rule.fluids()
                .contains(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.GAS, "glowstone", GTValues.U, 250)));
        var result = MaterialDecompositionPlanner.plan(
                gregtech.engine.material.GTMaterialRegistry.get("Glowstone"),
                rule,
                MaterialDecompositionRule.Route.CENTRIFUGE,
                6,
                2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        assertEquals(
                java.util.List.of(
                        new MaterialDecompositionPlanner.FluidInput(
                                MaterialDecompositionRule.Phase.LIQUID, "molten.glowstone", 1440, true),
                        new MaterialDecompositionPlanner.FluidInput(
                                MaterialDecompositionRule.Phase.GAS, "glowstone", 2500, true)),
                result.plan().fluidInputs());
    }

    @Test
    void undeclaredAmbientComponentUsesNativeFluidFormBeforePowder() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("Datolite");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Datolite"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 6, 2);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        assertFalse(result.plan().itemOutputs().stream()
                .anyMatch(output -> output.material().equals(new MaterialKey("Hydrogen"))));
        assertTrue(result.plan()
                .fluidOutputs()
                .contains(new MaterialDecompositionPlanner.FluidOutput(
                        new MaterialKey("Hydrogen"), MaterialDecompositionRule.Phase.GAS, "Hydrogen", 2000, false)));
    }

    @Test
    void outputCapsPreserveOrderAndReportDroppedTail() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("Powellite");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Powellite"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        var result =
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 1, 0);
        assertTrue(result.planned(), result.status() + ": " + result.reason());
        assertEquals(1, result.plan().itemOutputs().size());
        assertTrue(result.plan().fluidOutputs().isEmpty());
        assertEquals(1, result.plan().droppedItemOutputs());
        assertEquals(1, result.plan().droppedFluidOutputs());
    }

    @Test
    void permissionAndQuantityFailuresStayDistinct() {
        var material = gregtech.engine.material.GTMaterialRegistry.get("Powellite");
        var rule = MaterialInfoRegistry.processes(new MaterialKey("Powellite"))
                .findSingle(MaterialProcessKeys.DECOMPOSITION)
                .orElseThrow()
                .value();
        assertEquals(
                MaterialDecompositionPlanner.Status.NO_PERMISSION,
                MaterialDecompositionPlanner.plan(material, rule, MaterialDecompositionRule.Route.CENTRIFUGE, 2, 2)
                        .status());
        var iron = gregtech.engine.material.GTMaterialRegistry.get("Iron");
        assertEquals(
                MaterialDecompositionPlanner.Status.NO_COMPOSITION,
                MaterialDecompositionPlanner.plan(iron, rule, MaterialDecompositionRule.Route.ELECTROLYSER, 2, 2)
                        .status());
        assertEquals(-1, UnitConversion.units(Long.MAX_VALUE, 1, Long.MAX_VALUE, true));
    }
}

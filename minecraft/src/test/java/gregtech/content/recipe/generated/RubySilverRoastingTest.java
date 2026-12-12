package gregtech.content.recipe.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import gregtech.api.material.GTValues;
import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.MaterialRecoveryRules;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.UnitConversion;
import gregtech.engine.recipe.chem.ChemFluid;
import gregtech.engine.recipe.chem.ChemIngredient;
import gregtech.engine.recipe.chem.ChemRecipe;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RubySilverRoastingTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void pyrargyriteAndProustiteRoastingFollowExactGt6Stoichiometry() {
        List<ChemRecipe> rows = GTChemRecipes.roastingDefinitions();

        verifyPair(rows, "Pyrargyrite", "Sb");
        verifyPair(rows, "Proustite", "As");
    }

    private static void verifyPair(List<ChemRecipe> rows, String ore, String secondaryMetal) {
        ChemRecipe oxygen = find(rows, "gt6ce/ruby_silver:" + ore + "/Oxygen");
        assertNotNull(oxygen, () -> "Missing Oxygen roasting row for " + ore);
        assertEquals(858, ((ChemFluid.NativeFluid) oxygen.fluidInputs().get(0).fluid()).millibuckets());
        assertOutputs(oxygen, secondaryMetal, 10000);

        for (String air : List.of("Air", "Air_End", "Air_Nether")) {
            ChemRecipe airRow = find(rows, "gt6ce/ruby_silver:" + ore + "/" + air);
            assertNotNull(airRow, () -> "Missing " + air + " roasting row for " + ore);
            assertEquals(4000, ((ChemFluid.NativeFluid) airRow.fluidInputs().get(0).fluid()).millibuckets());
            assertOutputs(airRow, secondaryMetal, 8000);
        }
    }

    private static void assertOutputs(ChemRecipe row, String secondaryMetal, int expectedChance) {
        ChemFluid.MaterialFluid so2 = (ChemFluid.MaterialFluid) row.fluidOutputs().get(0).fluid();
        assertEquals("SO2", so2.material());
        assertEquals(1285, UnitConversion.fluidAmount(GTValues.U, 1000, so2.units().units(), false));

        assertEquals(2, row.outputs().size());
        var silver = (ChemIngredient.DustUnits) row.outputs().get(0).ingredient();
        assertEquals("Ag", silver.material());
        assertEquals(expectedChance, row.outputs().get(0).chance());
        var silverPlan = MaterialRecoveryRules.dustSlotPlan(silver.units().units());
        assertEquals(MaterialPrefix.dustDiv72, silverPlan.piles().get(0).prefix());
        assertEquals(30, silverPlan.piles().get(0).count());

        var secondary = (ChemIngredient.DustUnits) row.outputs().get(1).ingredient();
        assertEquals(secondaryMetal, secondary.material());
        assertEquals(expectedChance, row.outputs().get(1).chance());
        var secondaryPlan = MaterialRecoveryRules.dustSlotPlan(secondary.units().units());
        assertEquals(MaterialPrefix.dustDiv72, secondaryPlan.piles().get(0).prefix());
        assertEquals(10, secondaryPlan.piles().get(0).count());
    }

    private static ChemRecipe find(List<ChemRecipe> rows, String source) {
        return rows.stream()
                .filter(row -> "Roasting".equals(row.map()) && source.equals(row.source()))
                .findFirst()
                .orElse(null);
    }
}

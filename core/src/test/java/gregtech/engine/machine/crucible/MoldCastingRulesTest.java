package gregtech.engine.machine.crucible;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class MoldCastingRulesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void rejectsAmbientLiquidsGasesIceAndHiddenMaterials() {
        assertFalse(MoldCastingRules.canCast(null));
        assertFalse(MoldCastingRules.canCast(Materials.Invalid));
        assertEquals(0L, MoldCastingRules.acceptedAmount(Materials.Water, GTValues.U, GTValues.U, true, false));

        for (String name : List.of(
                "Water",
                "FreshWater",
                "SeaWater",
                "WaterDistilled",
                "HolyWater",
                "Saltwater",
                "Oil",
                "Diesel",
                "Ethanol",
                "Lubricant",
                "Glue",
                "Latex",
                "SulfuricAcid",
                "NitricAcid",
                "Steam",
                "Air",
                "Iodine",
                "Bromine",
                "ConstructionFoam",
                "Ice",
                "Snow",
                "Magic")) {
            GTMaterial material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MoldCastingRules.canCast(material), name + " must not be castable");
            assertEquals(0L, MoldCastingRules.acceptedAmount(material, GTValues.U, GTValues.U, true, false), name);
        }
    }

    @Test
    void acceptsValidMoltenMaterialsAndEnforcesAcidProtection() {
        for (String name : List.of(
                "Bronze",
                "Iron",
                "Copper",
                "Lava",
                "Obsidian",
                "Glass",
                "Plastic",
                "PVC",
                "Rubber",
                "Redstone",
                "Glowstone",
                "Cheese",
                "Chocolate",
                "Wax",
                "Gallium",
                "Caesium",
                "Mercury",
                "LithiumChloride",
                "LithiumChlorate",
                "Ceramic",
                "Blaze")) {
            GTMaterial material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MoldCastingRules.canCast(material), name + " should be castable");
            assertEquals(
                    GTValues.U, MoldCastingRules.acceptedAmount(material, GTValues.U, GTValues.U, false, false), name);
        }

        for (String acidSalt : List.of("Cryolite", "AluminiumFluoride")) {
            GTMaterial material = GTMaterialRegistry.get(acidSalt);
            assertTrue(MoldCastingRules.canCast(material), acidSalt);
            assertEquals(0L, MoldCastingRules.acceptedAmount(material, GTValues.U, GTValues.U, false, false), acidSalt);
            assertEquals(
                    GTValues.U,
                    MoldCastingRules.acceptedAmount(material, GTValues.U, GTValues.U, true, false),
                    acidSalt);
        }

        assertEquals(0L, MoldCastingRules.acceptedAmount(Materials.Bronze, GTValues.U, GTValues.U, false, true));
        assertEquals(0L, MoldCastingRules.acceptedAmount(Materials.Bronze, GTValues.U / 2, GTValues.U, false, false));
    }

    @Test
    void vaporizesStrictlyAbovePositiveBoilingPoint() {
        assertFalse(MoldCastingRules.shouldVaporize(Materials.Water, GTValues.U, 373));
        assertTrue(MoldCastingRules.shouldVaporize(Materials.Water, GTValues.U, 374));
        assertFalse(MoldCastingRules.shouldVaporize(Materials.Mercury, GTValues.U, 629));
        assertTrue(MoldCastingRules.shouldVaporize(Materials.Mercury, GTValues.U, 630));
        assertFalse(MoldCastingRules.shouldVaporize(Materials.Bronze, GTValues.U, 1500));
        assertTrue(MoldCastingRules.shouldVaporize(Materials.Bronze, GTValues.U, 2836));

        assertFalse(MoldCastingRules.shouldVaporize(null, GTValues.U, 1000));
        assertFalse(MoldCastingRules.shouldVaporize(Materials.Water, 0, 500));

        GTMaterial unsetBoiling = new GTMaterial(9991, "ZeroBoilingProbe", "ZeroBoilingProbe", 0xFFFFFF)
                .setStats(100, 0, 1.0F)
                .put(MaterialProperty.MELTING);
        assertFalse(MoldCastingRules.shouldVaporize(unsetBoiling, GTValues.U, 500));
    }

    @Test
    void dropEligibilityRequiresSolidifiedAndBelowMeltingPoint() {
        assertFalse(MoldCastingRules.isSolidified(Materials.Bronze, GTValues.U, 1400));
        assertFalse(MoldCastingRules.isSolidified(Materials.Bronze, GTValues.U, Materials.Bronze.getMeltingPoint()));
        assertTrue(MoldCastingRules.isSolidified(Materials.Bronze, GTValues.U, Materials.Bronze.getMeltingPoint() - 1));
        assertFalse(MoldCastingRules.isSolidified(Materials.Mercury, GTValues.U, 295));
        assertTrue(MoldCastingRules.isSolidified(Materials.Mercury, GTValues.U, 233));
        assertFalse(MoldCastingRules.isSolidified(Materials.Water, GTValues.U, 277));

        assertFalse(MoldCastingRules.canDropSolidContent(Materials.Bronze, GTValues.U, GTValues.U, 1400, false));
        assertFalse(MoldCastingRules.canDropSolidContent(Materials.Mercury, GTValues.U, GTValues.U, 250, true));
        assertFalse(MoldCastingRules.canDropSolidContent(Materials.Bronze, GTValues.U, GTValues.U, 1000, false));
        assertFalse(MoldCastingRules.canDropSolidContent(Materials.Bronze, GTValues.U / 2, GTValues.U, 1000, true));
        assertTrue(MoldCastingRules.canDropSolidContent(Materials.Bronze, GTValues.U, GTValues.U, 1000, true));
    }
}

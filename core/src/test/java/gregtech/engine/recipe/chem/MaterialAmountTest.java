package gregtech.engine.recipe.chem;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTValues;
import gregtech.engine.recipe.UnitConversion;
import org.junit.jupiter.api.Test;

/** Material units are exact and only material fluids cross a reviewed millibucket boundary. */
final class MaterialAmountTest {
    @Test
    void ninthOfAUnitStaysExact() {
        assertEquals(72_072_000L, MaterialAmount.fraction(1, 9).units());
        assertNotEquals(MaterialAmount.fraction(1, 9), MaterialAmount.fraction(111, 1000));
    }

    @Test
    void thousandthIsOnlyItsOwnValue() {
        assertEquals(71_999_928L, MaterialAmount.fraction(111, 1000).units());
    }

    @Test
    void nonIntegralFractionsAreRejectedInsteadOfTruncated() {
        assertThrows(IllegalArgumentException.class, () -> MaterialAmount.fraction(1, 17));
    }

    @Test
    void fractionConstantU50IsOneFiftiethOfAUnit() {
        assertEquals(GTValues.U / 50, MaterialAmount.fraction(1, 50).units());
        assertEquals(20, UnitConversion.fluidAmount(GTValues.U, 1000, GTValues.U / 50, false));
    }

    @Test
    void cryoliteTwentyUnitsUseTheMoltenBinding() {
        int millibuckets = UnitConversion.fluidAmount(GTValues.U, 144, 20 * GTValues.U, false);
        assertEquals(2880, millibuckets);
    }

    @Test
    void aluminiumFluorideProductionAndElectrolysisShareOneRule() {
        assertEquals(576, UnitConversion.fluidAmount(GTValues.U, 144, 4 * GTValues.U, false));
        assertEquals(1152, UnitConversion.fluidAmount(GTValues.U, 144, 8 * GTValues.U, false));
        assertEquals(1728, UnitConversion.fluidAmount(GTValues.U, 144, 12 * GTValues.U, false));
    }
}

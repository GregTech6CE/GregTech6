package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialComponent;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.ImportedMaterialData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.GT6Materials;
import gregtech.engine.machine.MaterialFuelRules;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies registered solid-fuel invariants and {@link MaterialFuelRules} calculations. */
class FuelParityTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void everyRegisteredFuelHasPositiveBurnTimeAndValidAshResidue() {
        int fuelCount = 0;
        int ashBearingCount = 0;
        for (GTMaterial material : GTMaterialRegistry.allMaterials()) {
            var optionalRule = MaterialBridge.currentFuel(material);
            if (optionalRule.isEmpty()) {
                continue;
            }
            fuelCount++;
            var rule = optionalRule.orElseThrow();
            assertTrue(rule.burnTime() > 0, "Fuel burnTime must be positive: " + material.getName());
            assertTrue(
                    MaterialFuelRules.heatUnits(rule.burnTime(), 10000) > 0,
                    "Fuel heatUnits must be positive: " + material.getName());
            if (rule.residue().isPresent()) {
                ashBearingCount++;
                var target = rule.residue().orElseThrow();
                assertTrue(target.amount() > 0, "Ash residue amount must be positive: " + material.getName());
                GTMaterial ash = GTMaterialRegistry.get(target.material().name());
                assertTrue(
                        ash.isValid(),
                        material.getName() + " references unknown ash "
                                + target.material().name());
                assertTrue(
                        MaterialPrefix.dustTiny.isValidFor(ash),
                        material.getName() + " ash must provide dustTiny: " + ash.getName());
                int tinyCount = MaterialFuelRules.ashTinyCount(material, GregTechConstants.U);
                assertTrue(
                        tinyCount >= 1 && tinyCount <= 64,
                        material.getName() + " unit ash tinyDust count out of range: " + tinyCount);
            }
        }
        assertTrue(fuelCount > 0, "Expected registered solid fuels");
        assertTrue(ashBearingCount > 0, "Expected solid fuels declaring ash residues");
        assertTrue(MaterialBridge.currentFuel(ImportedMaterialData.Charcoal).isPresent());
        assertTrue(MaterialBridge.currentFuel(ImportedMaterialData.Lignite).isPresent());
        assertTrue(MaterialBridge.currentFuel(GT6Materials.Woods.Bamboo).isPresent());
        assertTrue(MaterialBridge.currentFuel(ImportedMaterialData.Fe).isEmpty());
    }

    @Test
    void halfAUnitOfCrudeOilFuelsThirtySmeltsWithoutAsh() {
        var oil = ImportedMaterialData.CrudeOil;
        assertEquals(
                30 * GregTechConstants.TICKS_PER_SMELT,
                MaterialFuelRules.getBurnValue(oil, MaterialPrefix.dust, GregTechConstants.U2));
        assertEquals(0, MaterialFuelRules.ashTinyCount(oil, GregTechConstants.U2));
    }

    @Test
    void onlyWoodenRodsReceiveTheWoodFuelMinimum() {
        var nonWood = GTMaterialRegistry.get("Steeleaf");
        assertEquals(0, MaterialFuelRules.getBurnValue(nonWood, MaterialPrefix.stick, GregTechConstants.U2));
        assertEquals(0, MaterialFuelRules.getBurnValue(nonWood, MaterialPrefix.stickLong, GregTechConstants.U));

        var bamboo = GT6Materials.Woods.Bamboo;
        assertEquals(100, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.stick, GregTechConstants.U2));
        assertEquals(200, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.stickLong, GregTechConstants.U));
        assertEquals(50, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.dust, GregTechConstants.U2));

        assertEquals(
                0,
                MaterialFuelRules.getBurnValue(
                        ImportedMaterialData.Charcoal, MaterialPrefix.unit, GregTechConstants.U));
        assertEquals(0, MaterialFuelRules.clampFuelValue(-100));
        assertEquals(32000L, MaterialFuelRules.clampFuelValue(100_000L));
    }

    @Test
    void blockFuelUsesEffectiveComponentsAndKeepsSpecialPrefixRules() {
        var charcoal = ImportedMaterialData.Charcoal;
        var parts = List.of(
                MaterialComponent.of(charcoal, GregTechConstants.U2),
                MaterialComponent.of(ImportedMaterialData.Peat, GregTechConstants.U));
        assertEquals(2800, MaterialFuelRules.blockBurnValue(charcoal, BlockMaterialPrefix.blockDust, parts));
        assertEquals(0, MaterialFuelRules.blockBurnValue(charcoal, BlockMaterialPrefix.ore, parts));
        assertEquals(0, MaterialFuelRules.blockBurnValue(charcoal, BlockMaterialPrefix.blockRaw, List.of()));
        assertEquals(
                16000,
                MaterialFuelRules.blockBurnValue(
                        charcoal,
                        BlockMaterialPrefix.blockRaw,
                        List.of(MaterialComponent.of(charcoal, BlockMaterialPrefix.blockRaw.getMaterialWeight()))));
        var bamboo = GT6Materials.Woods.Bamboo;
        assertEquals(
                2700,
                MaterialFuelRules.blockBurnValue(
                        bamboo,
                        BlockMaterialPrefix.blockPlate,
                        List.of(MaterialComponent.of(bamboo, BlockMaterialPrefix.blockPlate.getMaterialWeight()))));
    }

    @Test
    void multiComponentAshUsesTheSameComponentCollectionAndRejectsSplitResidues() {
        var sharedAsh = MaterialFuelRules.ashResidues(List.of(
                        new MaterialComponent(ImportedMaterialData.Charcoal, GregTechConstants.U),
                        new MaterialComponent(ImportedMaterialData.Peat, GregTechConstants.U)))
                .orElseThrow();
        assertEquals(1, sharedAsh.size());
        assertSame(ImportedMaterialData.Ash, sharedAsh.get(0).material());
        assertEquals(6, sharedAsh.get(0).tinyDust());
        assertTrue(MaterialFuelRules.ashResidues(List.of(
                        new MaterialComponent(ImportedMaterialData.Charcoal, GregTechConstants.U),
                        new MaterialComponent(ImportedMaterialData.Lignite, GregTechConstants.U)))
                .isEmpty());
        assertTrue(MaterialFuelRules.ashResidues(List.of(
                        new MaterialComponent(ImportedMaterialData.Peat, GregTechConstants.U * 10),
                        new MaterialComponent(ImportedMaterialData.Peat, GregTechConstants.U * 10)))
                .isEmpty());
    }
}

package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialProperty;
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

/** Regression guard for the solid-fuel rows restored from GT6 {@code MT.java}. */
class FuelParityTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void ligniteMatchesTheOriginalFuelRow() {
        assertFuel(ImportedMaterialData.Lignite, 800, ImportedMaterialData.DarkAsh, GregTechConstants.U4, true, false);
    }

    @Test
    void charcoalUsesTheOriginalAsh() {
        assertFuel(ImportedMaterialData.Charcoal, 1600, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
    }

    @Test
    void otherMissingFuelRowsMatchTheOriginal() {
        assertFuel(ImportedMaterialData.Peat, 2000, ImportedMaterialData.Ash, GregTechConstants.U2, true, false);
        assertFuel(ImportedMaterialData.Blaze, 4800, null, 0, false, true);
        assertFuel(ImportedMaterialData.PetrifiedWood, 50, null, 0, true, false);
        assertFuel(GT6Materials.Ores.Oilsands, 6000, null, 0, false, false);
        assertFuel(ImportedMaterialData.CrudeOil, 12000, null, 0, false, false);
        assertFuel(
                GT6Materials.Ores.Oilshale, 400, ImportedMaterialData.STONES.Stone, GregTechConstants.U2, true, false);
    }

    @Test
    void elementalFuelRowsMatchTheOriginal() {
        assertFuel(ImportedMaterialData.Li, 2000, null, 0, false, true);
        assertFuel(ImportedMaterialData.Li_6, 2000, null, 0, false, true);
        assertFuel(ImportedMaterialData.C, 800, null, 0, true, true);
        assertFuel(ImportedMaterialData.C_13, 800, null, 0, true, true);
        assertFuel(ImportedMaterialData.C_14, 800, null, 0, true, true);
        assertFuel(ImportedMaterialData.Na, 4000, null, 0, false, true);
        assertFuel(ImportedMaterialData.Mg, 800, null, 0, true, true);
        assertFuel(ImportedMaterialData.P, 1000, null, 0, true, false);
        assertFuel(ImportedMaterialData.S, 1000, null, 0, true, true);
    }

    @Test
    void reviewedWoodFuelsUseTheirExactSourceBurnAndAshRows() {
        assertFuel(ImportedMaterialData.Bark, 100, ImportedMaterialData.Ash, GregTechConstants.U9, true, true);
        assertFuel(GT6Materials.Woods.WoodRubber, 50, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
        assertFuel(GT6Materials.Woods.Bamboo, 100, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
        assertFuel(GT6Materials.Woods.Livingwood, 200, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
        assertFuel(GT6Materials.Woods.Dreamwood, 400, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
        assertFuel(GT6Materials.Woods.Greatwood, 400, ImportedMaterialData.Ash, GregTechConstants.U4, true, true);
        assertFuel(GT6Materials.Woods.Silverwood, 800, null, 0, true, false);
    }

    @Test
    void onlyWoodenRodsReceiveTheWoodFuelMinimum() {
        for (String name : List.of("Fireleaf", "Steeleaf")) {
            var material = GTMaterialRegistry.get(name);
            assertEquals(0, MaterialFuelRules.getBurnValue(material, MaterialPrefix.stick, GregTechConstants.U2), name);
            assertEquals(
                    0, MaterialFuelRules.getBurnValue(material, MaterialPrefix.stickLong, GregTechConstants.U), name);
        }
        var bamboo = GT6Materials.Woods.Bamboo;
        assertEquals(100, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.stick, GregTechConstants.U2));
        assertEquals(200, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.stickLong, GregTechConstants.U));
        assertEquals(50, MaterialFuelRules.getBurnValue(bamboo, MaterialPrefix.dust, GregTechConstants.U2));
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
    }

    private static void assertFuel(
            GTMaterial material, long burnTime, GTMaterial ash, long ashAmount, boolean flammable, boolean melting) {
        assertTrue(material.isValid(), material.getName());
        var rule = MaterialBridge.currentFuel(material).orElseThrow();
        assertEquals(burnTime, rule.burnTime(), material.getName() + " typed burn time");
        assertEquals(
                ash == null ? 0 : ashAmount,
                rule.residue().map(target -> target.amount()).orElse(0L));
        if (ash != null)
            assertEquals(ash.getName(), rule.residue().orElseThrow().material().name());
        assertEquals(flammable, material.has(MaterialProperty.FLAMMABLE), material.getName() + " FLAMMABLE");
        assertEquals(melting, material.has(MaterialProperty.MELTING), material.getName() + " MELTING");
    }
}

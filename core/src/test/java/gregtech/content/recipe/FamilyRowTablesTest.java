package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTValues;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.data.generated.RecyclablePrefixes;
import gregtech.content.material.ExternalMaterialForms;
import gregtech.content.material.MaterialDefinitions;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Pins the hand-written family tables to the original {@code Loader_Recipes_Handlers} rows. */
final class FamilyRowTablesTest {
    @BeforeAll
    static void preparePrefixes() {
        MaterialPrefixes.bootstrap();
    }

    @Test
    void autoclaveRowsKeepTheTwelveCrystalLadderSteps() {
        var rows = AutoclaveRecipeRows.ROWS;
        assertEquals(12, rows.size());
        var first = rows.get(0);
        assertEquals(MaterialPrefix.dustSmall, first.input());
        assertEquals(1, first.inCount());
        assertEquals(25600, first.steam());
        assertEquals(120, first.distW());
        assertEquals(800, first.ticks());
        assertEquals(0, first.circuit());
        assertEquals(MaterialPrefix.gemChipped, first.output());
        var last = rows.get(11);
        assertEquals(MaterialPrefix.dust, last.input());
        assertEquals(8, last.inCount());
        assertEquals(819200, last.steam());
        assertEquals(3840, last.distW());
        assertEquals(5, last.circuit());
        assertEquals(MaterialPrefix.gemLegendary, last.output());
    }

    @Test
    void crusherRowsKeepTheGemLadderAndRockRow() {
        var rows = CrusherFamilyRecipeRows.ROWS;
        assertEquals(8, rows.size());
        assertEquals(MaterialPrefix.gemLegendary, rows.get(0).input());
        assertEquals(MaterialPrefix.gemExquisite, rows.get(0).output());
        assertEquals(2, rows.get(0).outCount());
        assertEquals(MaterialPrefix.bouleGt, rows.get(5).input());
        assertEquals(4, rows.get(5).outCount());
        assertEquals(MaterialPrefix.gemChipped, rows.get(6).input());
        assertNull(rows.get(6).output());
        assertEquals(MaterialPrefix.rockGt, rows.get(7).input());
        assertEquals(16, rows.get(7).multiplier());
    }

    @Test
    void welderRowsKeepTheCasingAndMultiIngotSteps() {
        var rows = WelderFamilyRecipeRows.ROWS;
        assertEquals(10, rows.size());
        assertTrue(rows.stream()
                .anyMatch(row -> row.input() == MaterialPrefix.itemCasing
                        && row.inCount() == 2
                        && row.circuit() == 2
                        && row.output() == MaterialPrefix.plate));
        assertNotNull(BlockMaterialPrefix.blockSolid);
        assertTrue(rows.stream()
                .anyMatch(row -> row.input() == MaterialPrefix.ingot
                        && row.inCount() == 9
                        && row.circuit() == 9
                        && row.output() == null
                        && row.blockOutput() == BlockMaterialPrefix.blockSolid));
        var rotor = rows.get(rows.size() - 1);
        assertEquals(MaterialPrefix.plateCurved, rotor.input());
        assertEquals(MaterialPrefix.ring, rotor.second());
        assertEquals(MaterialPrefix.rotor, rotor.output());
    }

    @Test
    void cutterUsesOneWaterCoolantAndLubricant() {
        var coolants = SourceCutterRules.sourceCoolants();
        assertEquals(2, coolants.size());
        assertEquals("minecraft:water", coolants.get(0).field());
        assertEquals(4, coolants.get(0).multiplier());
        assertEquals("Lubricant", coolants.get(1).field());
        assertEquals(1, coolants.get(1).multiplier());
    }

    @Test
    void naturalGasResolvesThroughTheSupplementalAliasTable() {
        assertTrue(OriginalFuelRecipeRows.ROWS.stream().noneMatch(row -> "NaturalGas".equals(row.input())));
    }

    @Test
    void chemicalBathKeepsTheFourReagentShapes() {
        var shapes = SourceOreWashingRules.bathShapes();
        assertEquals(4, shapes.size());
        assertEquals(MaterialPrefix.crushed, shapes.get(0).input());
        assertEquals(1, shapes.get(0).inputCount());
        assertEquals(MaterialPrefix.crushedTiny, shapes.get(1).input());
        assertEquals(9, shapes.get(1).inputCount());
        assertEquals(MaterialPrefix.dustTiny, shapes.get(2).reagent());
        assertEquals(9, shapes.get(2).reagentCount());
        assertEquals(SourceOreWashingRules.Size.TINY, shapes.get(3).outputSize());
    }

    @Test
    void shredderRecyclingUsesTheSourceRecyclablePrefixFilter() {
        assertTrue(RecyclablePrefixes.NAMES.contains("gearGt"));
        assertTrue(RecyclablePrefixes.NAMES.contains("toolHeadSaw"));
        assertTrue(!RecyclablePrefixes.NAMES.contains("dust"));
        assertTrue(!RecyclablePrefixes.NAMES.contains("crushed"));
        assertTrue(!RecyclablePrefixes.NAMES.contains("wireGt01"));
        assertTrue(RecoveryFormCatalog.shredder("gearGt"));
        assertFalse(RecoveryFormCatalog.thermal("crushed"));
        assertTrue(RecoveryFormCatalog.thermal("pipeSmall"));
        assertTrue(RecoveryFormCatalog.container("capcellcon"));
    }

    @Test
    void externalTagFormsCoverVariableCommonMaterialShapes() {
        var names = ExternalMaterialForms.TAGGED_MATERIAL_FORMS.stream()
                .map(MaterialPrefix::getName)
                .toList();
        assertTrue(names.containsAll(List.of("gearGt", "ring", "bolt", "screw", "foil")));
        assertEquals("storage_blocks", ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP);
        assertEquals("cables", ExternalMaterialForms.TAGGED_CABLE_GROUP);
    }

    @Test
    void fluidBedFuelsKeepTheirFormMatrix() {
        assertEquals(7, OriginalFluidBedFuelRows.FUELS.size());
        assertEquals(5, OriginalFluidBedFuelRows.FORMS.size());
        for (String fuelName : OriginalFluidBedFuelRows.FUELS) {
            var fuelRule = MaterialDefinitions.info(fuelName)
                    .processes()
                    .findSingle(MaterialProcessKeys.FUEL)
                    .orElseThrow(() -> new AssertionError("Missing canonical fuel rule for " + fuelName))
                    .value();
            assertTrue(fuelRule.residue().isPresent(), fuelName + " declares ash residue");
            for (var form : OriginalFluidBedFuelRows.FORMS) {
                assertTrue(
                        OriginalFluidBedFuelRows.heatUnits(fuelRule.burnTime(), form) > 0,
                        fuelName + "/" + form.prefix() + " burns");
            }
        }
    }

    @Test
    void fixedFormConversionsKeepTheDustAndBlockPairs() {
        var conversions = OriginalFormConversions.FIXED;
        assertEquals(46, conversions.size());
        for (var conversion : conversions) {
            assertEquals(
                    1,
                    gcd(conversion.inputCount(), conversion.outputCount()),
                    conversion.input() + " " + conversion.inputCount() + " -> " + conversion.output() + " "
                            + conversion.outputCount() + " must be irreducible");
        }
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("dust")
                        && c.output().equals("dustTiny")
                        && c.inputCount() == 1
                        && c.outputCount() == 9));
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("blockDust")
                        && c.output().equals("dust")
                        && c.inputCount() == 1
                        && c.outputCount() == 9));
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("ingot")
                        && c.output().equals("nugget")
                        && c.inputCount() == 1
                        && c.outputCount() == 9));
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("ingot")
                        && c.output().equals("billet")
                        && c.inputCount() == 2
                        && c.outputCount() == 3));
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("billet")
                        && c.output().equals("ingot")
                        && c.inputCount() == 3
                        && c.outputCount() == 2));
        assertTrue(conversions.stream()
                .anyMatch(c -> c.input().equals("dustSmall")
                        && c.output().equals("dust")
                        && c.inputCount() == 4
                        && c.outputCount() == 1));
        assertFalse(conversions.stream()
                .anyMatch(c -> c.input().equals("ingot")
                        && c.inputCount() == 3
                        && c.output().equals("nugget")));
        assertFalse(conversions.stream()
                .anyMatch(c -> c.input().equals("ingot")
                        && c.inputCount() == 6
                        && c.output().equals("billet")));
        assertFalse(conversions.stream()
                .anyMatch(c -> c.input().equals("billet")
                        && c.inputCount() == 2
                        && c.output().equals("nugget")));
        assertFalse(conversions.stream()
                .anyMatch(c -> c.input().equals("dustSmall")
                        && c.inputCount() == 8
                        && c.output().equals("dust")));
        assertTrue(ExternalMaterialForms.isCompositionForm(ExternalMaterialForms.TAGGED_ORE_FORM));
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    @Test
    void generifierKeepsItsSourceFormFilterAndCost() {
        assertTrue(GenerifyingRules.simplifiable("dust"));
        assertTrue(GenerifyingRules.simplifiable("ingot"));
        assertFalse(GenerifyingRules.simplifiable("oreRaw"));
        assertFalse(GenerifyingRules.simplifiable("crushed"));
        assertEquals(1, GenerifyingRules.duration(GTValues.U));
        assertEquals(2, GenerifyingRules.duration(2 * GTValues.U));
    }

    @Test
    void polymerRowsKeepTheirTwelveSourceForms() {
        assertEquals(12, PolymerFormingRecipeRows.forms().length);
    }

    @Test
    void pipeWeldingRowsKeepTheFiveWeldableSizes() {
        var rows = PipeWeldingRules.ROWS;
        assertEquals(5, rows.size());
        assertNotNull(rows.stream()
                .filter(row -> row.size() == PipeSpec.PipeSize.HUGE)
                .findFirst()
                .orElse(null));
        assertEquals(
                12,
                rows.stream()
                        .filter(row -> row.size() == PipeSpec.PipeSize.HUGE)
                        .findFirst()
                        .orElseThrow()
                        .curved());
    }
}

package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.RecyclablePrefixes;
import gregtech.content.material.ExternalMaterialForms;
import gregtech.content.material.MaterialDefinitions;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Structural and behavioral invariants for the core recipe-family tables. */
final class FamilyRowTablesTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void autoclaveRowsConserveMassAndScaleCostsProportionally() {
        var rows = AutoclaveRecipeRows.ROWS;
        assertFalse(rows.isEmpty(), "AutoclaveRecipeRows must not be empty");
        Set<String> seenKeys = new HashSet<>();
        for (var row : rows) {
            assertNotNull(row.input(), "Autoclave row missing input prefix");
            assertNotNull(row.output(), "Autoclave row missing output prefix");
            assertTrue(row.inCount() > 0, "inCount must be positive: " + row);
            assertTrue(row.outCount() > 0, "outCount must be positive: " + row);
            assertTrue(row.steam() > 0, "steam must be positive: " + row);
            assertTrue(row.distW() > 0, "distW must be positive: " + row);
            assertTrue(row.ticks() > 0, "ticks must be positive: " + row);
            assertTrue(row.circuit() >= 0, "circuit must be non-negative: " + row);
            String key = row.input().getName() + "#" + row.circuit();
            assertTrue(seenKeys.add(key), "Duplicate autoclave (input, circuit) key: " + key);
            assertEquals(
                    row.input().getMaterialWeight() * row.inCount(),
                    row.output().getMaterialWeight() * row.outCount(),
                    "Autoclave row must conserve material mass: " + row);
            assertEquals(row.ticks() * 32L, row.steam(), "Autoclave steam/tick ratio mismatch: " + row);
            assertEquals(row.ticks() * 3L, row.distW() * 20L, "Autoclave distilled-water/tick ratio mismatch: " + row);
        }
    }

    @Test
    void crusherRowsHaveUniqueInputsAndConserveMassOnGemSteps() {
        var rows = CrusherFamilyRecipeRows.ROWS;
        assertFalse(rows.isEmpty(), "CrusherFamilyRecipeRows must not be empty");
        Set<MaterialPrefix> seenInputs = new HashSet<>();
        boolean hasStepDown = false;
        boolean hasTerminal = false;
        for (var row : rows) {
            assertNotNull(row.input(), "Crusher row missing input prefix");
            assertTrue(seenInputs.add(row.input()), "Duplicate crusher input prefix: " + row.input());
            assertTrue(row.multiplier() > 0, "Crusher multiplier must be positive: " + row);
            if (row.output() != null) {
                hasStepDown = true;
                assertTrue(row.outCount() > 0, "Non-terminal crusher row needs positive outCount: " + row);
                assertEquals(
                        row.input().getMaterialWeight(),
                        row.output().getMaterialWeight() * row.outCount(),
                        "Crusher step must conserve material mass: " + row);
            } else {
                hasTerminal = true;
                assertEquals(0, row.outCount(), "Terminal crusher row must have outCount 0: " + row);
            }
        }
        assertTrue(hasStepDown, "Expected gem step-down crusher rows");
        assertTrue(hasTerminal, "Expected terminal dust-producing crusher rows");
    }

    @Test
    void welderRowsAreUniqueConserveMassAndCoverItemAndBlockOutputs() {
        var rows = WelderFamilyRecipeRows.ROWS;
        assertFalse(rows.isEmpty(), "WelderFamilyRecipeRows must not be empty");
        Set<String> seenKeys = new HashSet<>();
        boolean hasItemOutput = false;
        boolean hasBlockOutput = false;
        boolean hasTwoInputRow = false;
        for (var row : rows) {
            assertNotNull(row.input(), "Welder row missing primary input");
            assertTrue(row.inCount() > 0, "Welder inCount must be positive: " + row);
            assertTrue(row.circuit() >= 0, "Welder circuit must be non-negative: " + row);
            assertTrue(
                    (row.output() != null) ^ (row.blockOutput() != null),
                    "Welder row must target exactly one of item or block output: " + row);
            if (row.second() != null) {
                hasTwoInputRow = true;
                assertTrue(row.secondCount() > 0, "Welder secondary count must be positive: " + row);
            } else {
                assertEquals(
                        0, row.secondCount(), "Welder row without secondary input must have secondCount 0: " + row);
            }
            if (row.output() != null) {
                hasItemOutput = true;
            } else {
                hasBlockOutput = true;
            }
            String key = row.input().getName() + "+"
                    + (row.second() == null ? "" : row.second().getName()) + "#" + row.circuit();
            assertTrue(seenKeys.add(key), "Duplicate welder key: " + key);
            assertEquals(row.inUnits(), row.outUnits(), "Welder row must conserve material mass: " + row);
        }
        assertTrue(hasItemOutput, "Expected item-output welder rows");
        assertTrue(hasBlockOutput, "Expected block-output welder rows");
        assertTrue(hasTwoInputRow, "Expected two-input welder rows");
        assertNotNull(BlockMaterialPrefix.blockSolid);
    }

    @Test
    void cutterCoolantsAndRulesAreConsistentAndEvaluateMaterialEligibility() {
        var coolants = SourceCutterRules.sourceCoolants();
        assertFalse(coolants.isEmpty(), "Cutter coolants must not be empty");
        Map<String, SourceCutterRules.Coolant> byField = new HashMap<>();
        for (var coolant : coolants) {
            assertFalse(coolant.field().isBlank(), "Coolant field must not be blank");
            assertTrue(coolant.multiplier() > 0, "Coolant multiplier must be positive: " + coolant);
            assertTrue(byField.putIfAbsent(coolant.field(), coolant) == null, "Duplicate coolant: " + coolant.field());
        }
        var water = byField.get("minecraft:water");
        var lubricant = byField.get("Lubricant");
        assertNotNull(water, "Cutter must accept water coolant");
        assertNotNull(lubricant, "Cutter must accept Lubricant coolant");
        assertTrue(lubricant.multiplier() < water.multiplier(), "Lubricant must cut faster than water");

        var rules = SourceCutterRules.rules();
        assertFalse(rules.isEmpty(), "Cutter rules must not be empty");
        for (var rule : rules) {
            assertTrue(
                    (rule.input() != null) ^ (rule.blockInput() != null),
                    "Cutter rule must specify exactly one input kind: " + rule);
            assertNotNull(rule.output(), "Cutter rule missing output: " + rule);
            assertTrue(rule.outputCount() > 0, "Cutter outputCount must be positive: " + rule);
            assertTrue(rule.baseTicks() > 0, "Cutter baseTicks must be positive: " + rule);
            assertTrue(rule.eut() > 0, "Cutter eut must be positive: " + rule);
            assertTrue(
                    rule.inputUnits() >= rule.output().getMaterialWeight() * rule.outputCount(),
                    "Cutter rule must not create mass: " + rule);
        }

        GTMaterial steel = GTMaterialRegistry.get("Steel");
        var sampleRule = rules.get(0);
        var waterDecision = SourceCutterRules.evaluate(steel, sampleRule, water);
        var lubeDecision = SourceCutterRules.evaluate(steel, sampleRule, lubricant);
        assertTrue(waterDecision.allowed() && lubeDecision.allowed());
        assertEquals((long) sampleRule.baseTicks() * water.multiplier(), waterDecision.ticks());
        assertEquals((long) sampleRule.baseTicks() * lubricant.multiplier(), lubeDecision.ticks());
        assertTrue(waterDecision.fluidAmount() > lubeDecision.fluidAmount());
        assertFalse(SourceCutterRules.evaluate(null, sampleRule, lubricant).allowed());
    }

    @Test
    void fuelTablesHaveValidStructureAndNaturalGasResolvesThroughSupplementalAliases() {
        assertFalse(OriginalFuelRecipeRows.ROWS.isEmpty(), "OriginalFuelRecipeRows must not be empty");
        Set<String> validKinds = Set.of("gas", "burn", "hot");
        for (var row : OriginalFuelRecipeRows.ROWS) {
            assertTrue(validKinds.contains(row.kind()), "Unknown fuel kind: " + row);
            assertTrue(row.eut() > 0 && row.duration() > 0 && row.amount() > 0, "Non-positive fuel row: " + row);
            assertFalse(row.input().isBlank(), "Blank fuel input: " + row);
        }

        assertFalse(OriginalSupplementalFuelRows.ROWS.isEmpty(), "OriginalSupplementalFuelRows must not be empty");
        for (var row : OriginalSupplementalFuelRows.ROWS) {
            assertTrue(validKinds.contains(row.kind()), "Unknown supplemental fuel kind: " + row);
            assertTrue(row.eut() > 0 && row.duration() > 0 && row.amount() > 0, "Non-positive row: " + row);
            assertTrue(
                    !row.registryNames().isEmpty() ^ (row.category() != 0),
                    "Supplemental row must target either registry aliases or a category flag: " + row);
        }

        String naturalGasId = FluidCatalog.Gas_Natural.registryName();
        Set<String> naturalGasKinds = OriginalSupplementalFuelRows.ROWS.stream()
                .filter(row -> row.registryNames().contains(naturalGasId))
                .map(OriginalSupplementalFuelRows.Row::kind)
                .collect(Collectors.toSet());
        assertEquals(Set.of("burn", "gas"), naturalGasKinds, "Natural gas must resolve to both burn and gas fuels");
    }

    @Test
    void chemicalBathShapesAreUniqueAndMatchTargetOutputScale() {
        var shapes = SourceOreWashingRules.bathShapes();
        assertFalse(shapes.isEmpty(), "Chemical bath shapes must not be empty");
        Set<String> seenPairs = new HashSet<>();
        boolean hasWhole = false;
        boolean hasTiny = false;
        for (var shape : shapes) {
            assertNotNull(shape.input(), "Bath shape missing input");
            assertNotNull(shape.reagent(), "Bath shape missing reagent");
            assertNotNull(shape.outputSize(), "Bath shape missing output size");
            assertTrue(shape.inputCount() > 0 && shape.reagentCount() > 0, "Bath counts must be positive: " + shape);
            String pairKey = shape.input().getName() + "+" + shape.reagent().getName();
            assertTrue(seenPairs.add(pairKey), "Duplicate bath shape pair: " + pairKey);
            if (shape.outputSize() == SourceOreWashingRules.Size.WHOLE) {
                hasWhole = true;
                assertEquals(
                        MaterialPrefix.crushed.getMaterialWeight(),
                        shape.input().getMaterialWeight() * shape.inputCount(),
                        "WHOLE bath input mass mismatch: " + shape);
                assertEquals(
                        MaterialPrefix.dust.getMaterialWeight(),
                        shape.reagent().getMaterialWeight() * shape.reagentCount(),
                        "WHOLE bath reagent mass mismatch: " + shape);
            } else {
                hasTiny = true;
                assertEquals(
                        MaterialPrefix.crushedTiny.getMaterialWeight(),
                        shape.input().getMaterialWeight() * shape.inputCount(),
                        "TINY bath input mass mismatch: " + shape);
                assertEquals(
                        MaterialPrefix.dustTiny.getMaterialWeight(),
                        shape.reagent().getMaterialWeight() * shape.reagentCount(),
                        "TINY bath reagent mass mismatch: " + shape);
            }
        }
        assertTrue(hasWhole && hasTiny, "Chemical bath shapes must cover both WHOLE and TINY scales");
    }

    @Test
    void shredderRecyclingUsesTheSourceRecyclablePrefixFilter() {
        assertFalse(RecyclablePrefixes.NAMES.isEmpty(), "RecyclablePrefixes must not be empty");
        assertEquals(RecyclablePrefixes.NAMES, RecoveryFormCatalog.shredderNames());
        for (String name : RecyclablePrefixes.NAMES) {
            assertFalse(name.isBlank(), "Recyclable prefix must not be blank");
            assertTrue(RecoveryFormCatalog.shredder(name), "shredder() must accept " + name);
            assertFalse(
                    name.startsWith("dust")
                            || name.startsWith("crushed")
                            || name.startsWith("cableGt")
                            || name.startsWith("wireGt")
                            || name.startsWith("pipe"),
                    "Excluded prefix family leaked into RecyclablePrefixes: " + name);
        }
        assertTrue(RecyclablePrefixes.NAMES.contains("gearGt"));
        assertTrue(RecyclablePrefixes.NAMES.contains("toolHeadSaw"));
        assertFalse(RecyclablePrefixes.NAMES.contains("dust"));
        assertFalse(RecyclablePrefixes.NAMES.contains("crushed"));
        assertFalse(RecyclablePrefixes.NAMES.contains("wireGt01"));
        assertTrue(RecoveryFormCatalog.shredder("gearGt"));
        assertFalse(RecoveryFormCatalog.thermal("crushed"));
        assertTrue(RecoveryFormCatalog.thermal("pipeSmall"));
        assertTrue(RecoveryFormCatalog.container("capcellcon"));
        assertFalse(RecoveryFormCatalog.container("ingot"));
    }

    @Test
    void externalTagFormsCoverVariableCommonMaterialShapes() {
        assertFalse(ExternalMaterialForms.COMPOSITION_FORMS.isEmpty());
        assertFalse(ExternalMaterialForms.TAGGED_MATERIAL_FORMS.isEmpty());
        for (MaterialPrefix prefix : ExternalMaterialForms.COMPOSITION_FORMS) {
            assertTrue(ExternalMaterialForms.isCompositionForm(prefix.getName()), prefix.getName());
        }
        for (MaterialPrefix prefix : ExternalMaterialForms.TAGGED_MATERIAL_FORMS) {
            assertTrue(ExternalMaterialForms.isCompositionForm(prefix.getName()), prefix.getName());
        }
        var names = ExternalMaterialForms.TAGGED_MATERIAL_FORMS.stream()
                .map(MaterialPrefix::getName)
                .toList();
        assertTrue(names.containsAll(List.of("gearGt", "ring", "bolt", "screw", "foil")));
        assertEquals("storage_blocks", ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP);
        assertFalse(ExternalMaterialForms.isCompositionForm("cableGt01"));
        assertFalse(ExternalMaterialForms.isCompositionForm("ore"));
    }

    @Test
    void fluidBedFuelsResolveCanonicalFuelRulesAcrossAllForms() {
        assertFalse(OriginalFluidBedFuelRows.FUELS.isEmpty(), "Fluid-bed fuels must not be empty");
        assertFalse(OriginalFluidBedFuelRows.FORMS.isEmpty(), "Fluid-bed forms must not be empty");
        Set<String> seenFuels = new HashSet<>();
        Set<String> seenForms = new HashSet<>();
        for (var form : OriginalFluidBedFuelRows.FORMS) {
            assertTrue(seenForms.add(form.prefix()), "Duplicate fluid-bed form: " + form.prefix());
            assertTrue(form.materialAmount() > 0 && form.calcite() > 0, "Non-positive fluid-bed form: " + form);
            assertEquals(
                    form.calcite() * GTValues.U72,
                    form.materialAmount(),
                    "Fluid-bed calcite must scale linearly with U72 mass: " + form);
        }
        for (String fuelName : OriginalFluidBedFuelRows.FUELS) {
            assertTrue(seenFuels.add(fuelName), "Duplicate fluid-bed fuel: " + fuelName);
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
    void fixedFormConversionsAreIrreducibleUniqueAndCoverCorePairs() {
        var conversions = OriginalFormConversions.FIXED;
        assertFalse(conversions.isEmpty(), "OriginalFormConversions.FIXED must not be empty");
        Set<String> seenKeys = new HashSet<>();
        for (var conversion : conversions) {
            assertTrue(
                    conversion.inputCount() > 0 && conversion.outputCount() > 0, "Non-positive counts: " + conversion);
            assertFalse(conversion.input().isBlank() || conversion.output().isBlank(), "Blank prefix: " + conversion);
            String key = conversion.input() + "*" + conversion.inputCount() + "->" + conversion.output();
            assertTrue(seenKeys.add(key), "Duplicate fixed conversion key: " + key);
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
        assertFalse(GenerifyingRules.simplifiable((String) null));
        assertEquals(1, GenerifyingRules.duration(GTValues.U9));
        assertEquals(1, GenerifyingRules.duration(GTValues.U));
        assertEquals(2, GenerifyingRules.duration(GTValues.U + 1));
        assertEquals(2, GenerifyingRules.duration(2 * GTValues.U));
    }

    @Test
    void polymerRowsReturnDefensiveCopyAndConserveMass() {
        var first = PolymerFormingRecipeRows.forms();
        var second = PolymerFormingRecipeRows.forms();
        assertTrue(first.length > 0, "PolymerFormingRecipeRows must not be empty");
        assertNotSame(first, second, "forms() must return a defensive copy");
        first[0] = null;
        assertNotNull(PolymerFormingRecipeRows.forms()[0], "Mutating returned array must not corrupt catalog");

        Set<String> shapes = new HashSet<>();
        Set<MaterialPrefix> prefixes = new HashSet<>();
        for (var form : second) {
            assertFalse(form.shape().isBlank(), "Polymer form missing shape");
            assertNotNull(form.prefix(), "Polymer form missing prefix: " + form.shape());
            assertTrue(shapes.add(form.shape()), "Duplicate polymer shape: " + form.shape());
            assertTrue(prefixes.add(form.prefix()), "Duplicate polymer prefix: " + form.prefix());
            assertTrue(form.count() > 0 && form.units() > 0, "Non-positive polymer form: " + form);
            assertEquals(
                    GTValues.U * form.units(),
                    form.prefix().getMaterialWeight() * form.count(),
                    "Polymer form must conserve material mass: " + form);
        }
    }

    @Test
    void pipeWeldingRowsCoverEverySingleChannelPipeSizeMonotonically() {
        var rows = PipeWeldingRules.ROWS;
        assertFalse(rows.isEmpty(), "PipeWeldingRules must not be empty");

        Set<PipeSpec.PipeSize> expectedSingleChannel = EnumSet.noneOf(PipeSpec.PipeSize.class);
        for (PipeSpec.PipeSize size : PipeSpec.PipeSize.values()) {
            if (size.tankCount() == 1) {
                expectedSingleChannel.add(size);
            }
        }

        Set<PipeSpec.PipeSize> seenSizes = EnumSet.noneOf(PipeSpec.PipeSize.class);
        Set<Integer> seenCircuits = new HashSet<>();
        GTMaterial steel = GTMaterialRegistry.get("Steel");
        int previousCurved = 0;
        long previousTicks = 0;
        for (var row : rows) {
            assertTrue(seenSizes.add(row.size()), "Duplicate pipe welding size: " + row.size());
            assertTrue(row.circuit() > 0 && seenCircuits.add(row.circuit()), "Invalid or duplicate circuit: " + row);
            assertTrue(row.curved() > 0, "Curved plate count must be positive: " + row);
            assertTrue(row.curved() >= previousCurved, "Curved plate count must be non-decreasing: " + row);
            long ticks = PipeWeldingRules.ticks(steel, row);
            assertTrue(
                    ticks > 0 && ticks >= previousTicks, "Welding ticks must be positive and non-decreasing: " + row);
            previousCurved = row.curved();
            previousTicks = ticks;
        }
        assertEquals(expectedSingleChannel, seenSizes, "PipeWeldingRules must cover every single-channel PipeSize");
    }
}

package gregtech.engine.machine.crucible;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class CrucibleReactionsTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void requiredTemperatureCoversSingleMultiAndTiedInputs() {
        GTMaterial outLow = material(9950, "ProbeOutLow", 1500);
        GTMaterial outHigh = material(9951, "ProbeOutHigh", 2500);
        GTMaterial m1000 = material(9952, "Probe1000", 1000);
        GTMaterial m1800 = material(9953, "Probe1800", 1800);
        GTMaterial m2000A = material(9954, "Probe2000A", 2000);
        GTMaterial m2000B = material(9955, "Probe2000B", 2000);
        GTMaterial m3000 = material(9956, "Probe3000", 3000);

        // Single-input reaction preserves output melting point semantics.
        assertEquals(
                1500,
                new CrucibleReactions.Reaction(outLow, 1, List.of(new CrucibleReactions.Part(m3000, 1)))
                        .requiredTemperature());

        // Two inputs below or straddling output melting point.
        assertEquals(
                1500,
                new CrucibleReactions.Reaction(
                                outLow,
                                2,
                                List.of(new CrucibleReactions.Part(m1000, 1), new CrucibleReactions.Part(m3000, 1)))
                        .requiredTemperature());
        assertEquals(
                1800,
                new CrucibleReactions.Reaction(
                                outLow,
                                2,
                                List.of(new CrucibleReactions.Part(m1800, 1), new CrucibleReactions.Part(m3000, 1)))
                        .requiredTemperature());

        // Tied highest melting points require reaching that melting point.
        assertEquals(
                2000,
                new CrucibleReactions.Reaction(
                                outLow,
                                2,
                                List.of(new CrucibleReactions.Part(m2000A, 1), new CrucibleReactions.Part(m2000B, 1)))
                        .requiredTemperature());

        // Output melting point still dominates when higher than the second-highest input.
        assertEquals(
                2500,
                new CrucibleReactions.Reaction(
                                outHigh,
                                3,
                                List.of(
                                        new CrucibleReactions.Part(m1000, 1),
                                        new CrucibleReactions.Part(m1800, 1),
                                        new CrucibleReactions.Part(m3000, 1)))
                        .requiredTemperature());
    }

    @Test
    void representativeBuiltinReactionsReportExpectedRequiredTemperatures() {
        assertEquals(Set.of(3695), requiredTemperaturesFor("TungstenCarbide"));
        assertEquals(Set.of(2180), requiredTemperaturesFor("Ultimet"));
        assertEquals(Set.of(1838), requiredTemperaturesFor("RedSteel"));
        assertEquals(Set.of(1838), requiredTemperaturesFor("BlueSteel"));
        assertEquals(Set.of(2011), requiredTemperaturesFor("StainlessSteel"));
        assertEquals(Set.of(2011), requiredTemperaturesFor("Kanthal"));
        assertEquals(Set.of(1542, 1728), requiredTemperaturesFor("Constantan"));
        assertEquals(Set.of(1357, 1799), requiredTemperaturesFor("YttriumBariumCuprate"));
        assertEquals(Set.of(2046), requiredTemperaturesFor("Steel"));
        assertEquals(Set.of(2011), requiredTemperaturesFor("WroughtIron"));
        assertEquals(Set.of(2800), requiredTemperaturesFor("AnnealedCopper"));
        assertEquals(1542, Materials.Constantan.getMeltingPoint());
    }

    @Test
    void everyRegisteredReactionMatchesReactThreshold() {
        List<CrucibleReactions.Reaction> all = CrucibleReactions.allRecipes();
        assertFalse(all.isEmpty());
        for (CrucibleReactions.Reaction reaction : all) {
            int required = reaction.requiredTemperature();
            GTMaterial expectedOutput = reaction.output().resolve();

            List<CrucibleMaterialStack> below = stoichiometricInput(reaction);
            CrucibleReactions.react(below, required - 1L);
            assertFalse(
                    containsMaterial(below, expectedOutput),
                    "Reaction for " + expectedOutput.getName() + " should not produce output at " + (required - 1L)
                            + " K");

            List<CrucibleMaterialStack> atThreshold = stoichiometricInput(reaction);
            assertTrue(
                    CrucibleReactions.react(atThreshold, required),
                    "Reaction for " + expectedOutput.getName() + " should react at " + required + " K");
            assertTrue(
                    containsMaterial(atThreshold, expectedOutput),
                    "Reaction for " + expectedOutput.getName() + " should produce output at " + required + " K");
        }
    }

    @Test
    void winningReactionDeficitComputesOnlyMissingQueuedReactants() {
        int constantanTemp = Materials.Constantan.getMeltingPoint();
        assertTrue(constantanTemp < Materials.Nickel.getMeltingPoint(), "constantan melts below nickel");

        List<CrucibleMaterialStack> copperContent = List.of(CrucibleMaterialStack.of(Materials.Copper, GTValues.U));
        List<CrucibleMaterialStack> excessNickelQueued =
                List.of(CrucibleMaterialStack.of(Materials.Nickel, 4L * GTValues.U));
        assertTrue(
                CrucibleReactions.winningReactionDeficit(copperContent, excessNickelQueued, constantanTemp - 1L)
                        .isEmpty(),
                "no deficit below reaction temperature");
        var constantanDeficit =
                CrucibleReactions.winningReactionDeficit(copperContent, excessNickelQueued, constantanTemp);
        assertEquals(GTValues.U, constantanDeficit.get(Materials.Nickel.resolve()));
        assertEquals(1, constantanDeficit.size());

        List<CrucibleMaterialStack> satisfiedContent = List.of(
                CrucibleMaterialStack.of(Materials.Copper, GTValues.U),
                CrucibleMaterialStack.of(Materials.Nickel, GTValues.U));
        assertTrue(
                CrucibleReactions.winningReactionDeficit(satisfiedContent, excessNickelQueued, constantanTemp)
                        .isEmpty(),
                "already satisfied content must not unpack extra queued nickel");

        int tungstenSteelTemp = requiredTemperaturesFor("TungstenSteel").stream()
                .mapToInt(Integer::intValue)
                .min()
                .orElseThrow();
        assertTrue(tungstenSteelTemp < Materials.TungstenSintered.getMeltingPoint());
        var tsDeficit = CrucibleReactions.winningReactionDeficit(
                List.of(CrucibleMaterialStack.of(Materials.Steel, GTValues.U)),
                List.of(CrucibleMaterialStack.of(Materials.TungstenSintered, GTValues.U)),
                tungstenSteelTemp);
        assertEquals(GTValues.U, tsDeficit.get(Materials.TungstenSintered.resolve()));
    }

    private static Set<Integer> requiredTemperaturesFor(String outputName) {
        GTMaterial target = GTMaterialRegistry.get(outputName).resolve();
        assertTrue(target.isValid(), outputName);
        return CrucibleReactions.allRecipes().stream()
                .filter(reaction -> reaction.output().resolve() == target)
                .map(CrucibleReactions.Reaction::requiredTemperature)
                .collect(Collectors.toSet());
    }

    private static List<CrucibleMaterialStack> stoichiometricInput(CrucibleReactions.Reaction reaction) {
        List<CrucibleMaterialStack> content = new ArrayList<>();
        for (CrucibleReactions.Part part : reaction.parts()) {
            CrucibleMaterialStack.of(part.material().resolve(), Math.multiplyExact(part.ratio(), GTValues.U))
                    .addToList(content);
        }
        return content;
    }

    private static boolean containsMaterial(List<CrucibleMaterialStack> content, GTMaterial target) {
        for (CrucibleMaterialStack stack : content) {
            if (stack.material == target && stack.amount > 0) return true;
        }
        return false;
    }

    private static GTMaterial material(int id, String name, int meltingPoint) {
        return new GTMaterial(id, name, name, 0xFFFFFF).setStats(meltingPoint, meltingPoint + 500, 1.0F);
    }
}

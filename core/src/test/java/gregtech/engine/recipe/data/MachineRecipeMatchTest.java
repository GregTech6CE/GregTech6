package gregtech.engine.recipe.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.addon.recipe.MachineRecipeFields;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
import gregtech.engine.recipe.data.MachineRecipeMatch.Input;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Removal conditions are a set assignment; listing order must not decide the outcome. */
final class MachineRecipeMatchTest {
    private static final MachineRecipeMatch.TagQuery TAGS = new MachineRecipeMatch.TagQuery() {
        @Override
        public boolean itemInTag(String itemId, String tagId) {
            return tagId.equals("test:any");
        }
    };

    @Test
    void aBroadConditionDoesNotConsumeTheSpecificInputsOnlySlot() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"tag":"test:any"},{"item":"minecraft:dirt"}]}
                """);
        // Greedy first-match would give the tag the dirt slot and then fail on the specific need.
        assertTrue(MachineRecipeMatch.matches(spec, view(List.of("minecraft:dirt", "minecraft:stone")), TAGS));
    }

    @Test
    void conditionOrderIsIrrelevant() {
        var first = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"tag":"test:any"},{"item":"minecraft:dirt"}]}
                """);
        var second = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"item":"minecraft:dirt"},{"tag":"test:any"}]}
                """);
        var recipe = view(List.of("minecraft:dirt", "minecraft:stone"));
        assertTrue(MachineRecipeMatch.matches(first, recipe, TAGS));
        assertTrue(MachineRecipeMatch.matches(second, recipe, TAGS));
    }

    @Test
    void repeatedConditionsNeedDistinctInputs() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"item":"minecraft:dirt"},{"item":"minecraft:dirt"}]}
                """);
        assertFalse(MachineRecipeMatch.matches(spec, view(List.of("minecraft:dirt")), TAGS));
        assertTrue(MachineRecipeMatch.matches(spec, view(List.of("minecraft:dirt", "minecraft:dirt")), TAGS));
    }

    @Test
    void unmatchedConditionStillRejectsTheRecipe() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"item":"minecraft:stone"}]}
                """);
        assertFalse(MachineRecipeMatch.matches(spec, view(List.of("minecraft:dirt")), TAGS));
    }

    @Test
    void aRejectedConditionDoesNotEnumerateEveryPermutation() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_inputs":[{"tag":"test:any"},{"tag":"test:any"},{"tag":"test:any"},{"tag":"test:any"},
                                {"tag":"test:any"},{"tag":"test:any"},{"tag":"test:any"},{"tag":"test:any"},
                                {"tag":"test:any"},{"tag":"test:any"},{"tag":"test:any"},
                                {"item":"minecraft:bedrock"}]}
                """);
        var items = new java.util.ArrayList<String>();
        for (int i = 0; i < 12; i++) items.add("minecraft:item_" + i);
        int[] queries = {0};
        var tags = new MachineRecipeMatch.TagQuery() {
            @Override
            public boolean itemInTag(String itemId, String tagId) {
                queries[0]++;
                return tagId.equals("test:any");
            }
        };
        assertFalse(MachineRecipeMatch.matches(spec, view(items), tags));
        // Every condition is compared against every entry once; enumerating permutations would
        // reach hundreds of millions of lookups for this shape.
        assertTrue(queries[0] <= 12 * 12, "unexpected query count " + queries[0]);
    }

    @Test
    void aTagOutputMatchesAnyMemberOfThatTag() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_outputs":[{"tag":"test:any","count":1}]}
                """);
        assertTrue(MachineRecipeMatch.matches(spec, outputs("minecraft:stone"), TAGS));
    }

    @Test
    void aMaterialFormMatchesItsResolvedItem() {
        var spec = removal("""
                {"map":"gt.recipe.crusher",
                 "item_outputs":[{"material":"steel","form":"ingot"}]}
                """);
        var tags = new MachineRecipeMatch.TagQuery() {
            @Override
            public boolean itemInTag(String itemId, String tagId) {
                return false;
            }

            @Override
            public String materialItem(String material, String form) {
                return "gt6ce:" + form + "/" + material;
            }
        };
        assertTrue(MachineRecipeMatch.matches(spec, outputs("gt6ce:ingot/steel"), tags));
        assertFalse(MachineRecipeMatch.matches(spec, outputs("gt6ce:plate/steel"), tags));
    }

    @Test
    void materialFormMatchesTaggedInputSameAsItemId() {
        var tags = new MachineRecipeMatch.TagQuery() {
            @Override
            public boolean itemInTag(String itemId, String tagId) {
                return tagId.equals("gt6ce:bath_reagents/persulfate/dust")
                        && (itemId.equals("gt6ce:dust_sodiumpersulfate")
                                || itemId.equals("gt6ce:dust_potassiumpersulfate"));
            }

            @Override
            public String materialItem(String material, String form) {
                if (!form.equals("dust")) return null;
                return switch (material) {
                    case "SodiumPersulfate" -> "gt6ce:dust_sodiumpersulfate";
                    case "PotassiumPersulfate" -> "gt6ce:dust_potassiumpersulfate";
                    case "Copper" -> "gt6ce:dust_copper";
                    default -> null;
                };
            }
        };
        var taggedRow =
                new Row(List.of(new Input(List.of(), "gt6ce:bath_reagents/persulfate/dust", 1)), List.of(), null);

        // Representative member matches identically via item ID and material+form.
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"gt6ce:dust_sodiumpersulfate"}]}
                        """), taggedRow, tags));
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"material":"SodiumPersulfate","form":"dust"}]}
                        """), taggedRow, tags));

        // Non-representative member matches identically via item ID and material+form.
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"gt6ce:dust_potassiumpersulfate"}]}
                        """), taggedRow, tags));
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"material":"PotassiumPersulfate","form":"dust"}]}
                        """), taggedRow, tags));

        // Non-member and unknown material do not match.
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"gt6ce:dust_copper"}]}
                        """), taggedRow, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"material":"Copper","form":"dust"}]}
                        """), taggedRow, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"material":"Unknown","form":"dust"}]}
                        """), taggedRow, tags));
    }

    @Test
    void privateCandidatesMatchByAnyMemberOrOverlappingTagButStillUseOneSlot() {
        var row = new Row(
                List.of(new Input(List.of("test:oak", "test:birch"), null, 2)),
                List.of(new Input(List.of("test:water", "test:juice"), null, 125)),
                null);
        var tags = new MachineRecipeMatch.TagQuery() {
            @Override
            public boolean itemInTag(String itemId, String tagId) {
                return tagId.equals("test:paper") && itemId.equals("test:birch");
            }

            @Override
            public boolean fluidInTag(String fluidId, String tagId) {
                return tagId.equals("test:dye") && fluidId.equals("test:juice");
            }

            @Override
            public String materialItem(String material, String form) {
                return material.equals("Birch") && form.equals("dust") ? "test:birch" : null;
            }
        };
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"test:birch","count":2}],
                         "fluid_inputs":[{"fluid":"test:juice","amount":125}]}
                        """), row, tags));
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"material":"Birch","form":"dust"}]}
                        """), row, tags));
        assertTrue(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"tag":"test:paper"}],
                         "fluid_inputs":[{"tag":"test:dye"}]}
                        """), row, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"test:oak"},{"item":"test:birch"}]}
                        """), row, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","fluid_inputs":[{"tag":"test:dye"},{"fluid":"test:water"}]}
                        """), row, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","item_inputs":[{"item":"test:birch","count":1}]}
                        """), row, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","fluid_inputs":[{"tag":"test:dye","amount":144}]}
                        """), row, tags));
        assertFalse(MachineRecipeMatch.matches(removal("""
                        {"map":"gt.recipe.bath","fluid_inputs":[{"tag":"test:oil"}]}
                        """), row, tags));
    }

    private static MachineRecipeRemovalDocument removal(String json) {
        return MachineRecipeDocuments.removal(JsonMaps.object(json));
    }

    private static Row outputs(String output) {
        return new Row(List.of(), List.of(), output);
    }

    private static Row view(List<String> inputItems) {
        return new Row(
                inputItems.stream().map(id -> new Input(List.of(id), null, 1)).toList(), List.of(), null);
    }

    private record Row(List<Input> items, List<Input> fluids, String output) implements MachineRecipeMatch.RecipeView {
        public int inputItems() {
            return items.size();
        }

        public Input inputItem(int index) {
            return items.get(index);
        }

        public int inputFluids() {
            return fluids.size();
        }

        public Input inputFluid(int index) {
            return fluids.get(index);
        }

        public int outputItems() {
            return output == null ? 0 : 1;
        }

        public String outputItem(int index) {
            return output;
        }

        public int outputItemCount(int index) {
            return 1;
        }

        public int outputItemChance(int index) {
            return MachineRecipeFields.CHANCE_CERTAIN;
        }

        public int outputFluids() {
            return 0;
        }

        public String outputFluid(int index) {
            return "";
        }

        public long outputFluidAmount(int index) {
            return 0;
        }
    }
}

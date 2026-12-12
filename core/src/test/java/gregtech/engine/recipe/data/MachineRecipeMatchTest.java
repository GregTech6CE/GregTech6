package gregtech.engine.recipe.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.addon.recipe.MachineRecipeFields;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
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
        var taggedRow = taggedInput("gt6ce:dust_sodiumpersulfate", "gt6ce:bath_reagents/persulfate/dust");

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

    private static MachineRecipeMatch.RecipeView taggedInput(String representativeItem, String tag) {
        return new MachineRecipeMatch.RecipeView() {
            public int inputItems() {
                return 1;
            }

            public String inputItem(int index) {
                return representativeItem;
            }

            @Override
            public String inputItemTag(int index) {
                return tag;
            }

            public int inputItemCount(int index) {
                return 1;
            }

            public int inputFluids() {
                return 0;
            }

            public String inputFluid(int index) {
                return "";
            }

            public long inputFluidAmount(int index) {
                return 0;
            }

            public int outputItems() {
                return 0;
            }

            public String outputItem(int index) {
                return "";
            }

            public int outputItemCount(int index) {
                return 0;
            }

            public int outputItemChance(int index) {
                return 0;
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
        };
    }

    private static MachineRecipeRemovalDocument removal(String json) {
        return MachineRecipeDocuments.removal(JsonMaps.object(json));
    }

    private static MachineRecipeMatch.RecipeView outputs(String output) {
        return new MachineRecipeMatch.RecipeView() {
            public int inputItems() {
                return 0;
            }

            public String inputItem(int index) {
                return "";
            }

            public int inputItemCount(int index) {
                return 0;
            }

            public int inputFluids() {
                return 0;
            }

            public String inputFluid(int index) {
                return "";
            }

            public long inputFluidAmount(int index) {
                return 0;
            }

            public int outputItems() {
                return 1;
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
        };
    }

    private static MachineRecipeMatch.RecipeView view(List<String> inputItems) {
        return new MachineRecipeMatch.RecipeView() {
            public int inputItems() {
                return inputItems.size();
            }

            public String inputItem(int index) {
                return inputItems.get(index);
            }

            public int inputItemCount(int index) {
                return 1;
            }

            public int inputFluids() {
                return 0;
            }

            public String inputFluid(int index) {
                return "";
            }

            public long inputFluidAmount(int index) {
                return 0;
            }

            public int outputItems() {
                return 0;
            }

            public String outputItem(int index) {
                return "";
            }

            public int outputItemCount(int index) {
                return 0;
            }

            public int outputItemChance(int index) {
                return 0;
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
        };
    }
}

package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.content.recipe.AutocraftingRules.Amount;
import gregtech.content.recipe.AutocraftingRules.Input;
import java.util.List;
import org.junit.jupiter.api.Test;

class AutocraftingRulesTest {
    @Test
    void aLargerProductKeepsItsFullIngredientAndAnySeparateReturns() {
        var inputs = List.of(new Input<>("seed", 2, false));
        var outputs = List.of(new Amount<>("seed", 3), new Amount<>("seed", 1));
        var plan = AutocraftingRules.optimize(inputs, outputs, String::equals);
        assertEquals(inputs, plan.inputs());
        assertEquals(outputs, plan.outputs());
        assertEquals(AutocraftingRules.DURATION, plan.duration());
    }

    @Test
    void anExactReturnStillRetainsTheInputAlongsideInfiniteTools() {
        var inputs = List.of(new Input<>("mold", 1, false), new Input<>("tool", 1, true));
        var outputs = List.of(new Amount<>("part", 2), new Amount<>("mold", 1));
        var plan = AutocraftingRules.optimize(inputs, outputs, String::equals);
        assertEquals(List.of(new Input<>("mold", 0, true), new Input<>("tool", 0, true)), plan.inputs());
        assertEquals(List.of(new Amount<>("part", 2)), plan.outputs());
    }

    @Test
    void aDivisibleBatchScalesTheWholeRecipeAndItsDurationTogether() {
        var plan = AutocraftingRules.optimize(
                List.of(new Input<>("seed", 2, false)), List.of(new Amount<>("seed", 4)), String::equals);
        assertEquals(List.of(new Input<>("seed", 1, false)), plan.inputs());
        assertEquals(List.of(new Amount<>("seed", 2)), plan.outputs());
        assertEquals(AutocraftingRules.DURATION / 2, plan.duration());
    }
}

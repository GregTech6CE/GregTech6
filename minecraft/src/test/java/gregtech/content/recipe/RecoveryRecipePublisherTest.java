package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link RecoveryRecipePublisher} conflict resolution and family-aware matching. */
class RecoveryRecipePublisherTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void genericRecoveryConflictsAreExplicitAndSpecificWins() {
        String name = "gt.test.recovery.publisher";
        assertNull(RecipeMap.RECIPE_MAPS.get(name), "scratch map name is free: " + name);
        var map = new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(1, 9, 0)
                .build());
        var input = new ItemStack(Items.DRAGON_EGG);
        Recipe generic = generic(row(input, new ItemStack(Items.ARROW), "test:fallback"));
        Recipe specific = explicit(row(input, new ItemStack(Items.SPECTRAL_ARROW), "test:owner"));
        try {
            assertNotNull(RecoveryRecipePublisher.publish(map, generic), "first generic row publishes");
            assertNull(RecoveryRecipePublisher.publish(map, copy(generic)), "equivalent generic row deduplicates");

            var conflict = assertThrows(
                    RecoveryRecipePublisher.RecoveryConflictException.class,
                    () -> RecoveryRecipePublisher.publish(
                            map, generic(row(input, new ItemStack(Items.DRAGON_BREATH), "test:other-fallback"))));
            assertTrue(
                    conflict.getMessage().contains("Conflicting recovery rows"),
                    "different generic outputs fail with a conflict");
            assertNull(
                    RecoveryRecipePublisher.publishIsolated(
                            map, generic(row(input, new ItemStack(Items.DRAGON_BREATH), "test:isolated-conflict"))),
                    "an external row conflict is isolated instead of aborting the generation");
            assertTrue(
                    map.recipeRows.stream().anyMatch(row -> "test:fallback".equals(row.source)),
                    "the existing row survives an isolated candidate conflict");

            assertNotNull(RecoveryRecipePublisher.publish(map, specific), "specific owner replaces a generic row");
            assertTrue(
                    map.recipeRows.stream().anyMatch(row -> "test:owner".equals(row.source)),
                    "specific row is published");
            assertFalse(
                    map.recipeRows.stream().anyMatch(row -> "test:fallback".equals(row.source)),
                    "generic row is withdrawn");

            assertNull(
                    RecoveryRecipePublisher.publish(
                            map, generic(row(input, new ItemStack(Items.ARROW), "test:late-fallback"))),
                    "a later generic row yields to an explicit owner");
            assertEquals(
                    RecoveryRecipePublisher.Action.EXPLICIT_OWNER,
                    RecoveryRecipePublisher.inspect(
                                    map, generic(row(input, new ItemStack(Items.ARROW), "test:late-fallback")))
                            .action());

            map.removeAll(List.of(generic, specific));
            assertEquals(
                    RecoveryRecipePublisher.Action.PUBLISH,
                    RecoveryRecipePublisher.inspect(
                                    map, generic(row(input, new ItemStack(Items.ARROW), "test:fallback")))
                            .action(),
                    "source text does not participate in recovery ownership");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void matchingInputsPrefersTheSameRecoveryFamily() {
        var input = new ItemStack(Items.DRAGON_EGG);
        Recipe first = RecoveryRecipePublisher.generic(
                row(input, new ItemStack(Items.ARROW), "test:first-family"), "first-family");
        Recipe second = RecoveryRecipePublisher.generic(
                row(input, new ItemStack(Items.ARROW), "test:second-family"), "second-family");
        assertSame(
                second,
                RecoveryRecipePublisher.matchingInputs(second, List.of(first, second)),
                "family-aware owner lookup does not select a different family first");
    }

    private static Recipe row(ItemStack input, ItemStack output, String source) {
        return new Recipe(new ItemStack[] {input.copy()}, new ItemStack[] {output.copy()}, null, null, null, 16, 16, 0)
                .withMaterialRecovery()
                .withItemInputGuard(0, stack -> true)
                .withSource(source);
    }

    private static Recipe copy(Recipe source) {
        return generic(row(new ItemStack(Items.DRAGON_EGG), new ItemStack(Items.ARROW), "test:copy"));
    }

    private static Recipe generic(Recipe recipe) {
        return RecoveryRecipePublisher.generic(recipe, "test-generic");
    }

    private static Recipe explicit(Recipe recipe) {
        return RecoveryRecipePublisher.explicit(recipe, "test-explicit");
    }
}

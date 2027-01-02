package gregtech.content.recipe;

import static gregtech.content.recipe.SharedOreCrushingRows.coveredByIndependent;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.bridge.stack.BlockStateData;
import gregtech.engine.recipe.Recipe;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OreRecipeCoverageTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void exactStackOnlyClaimsItsOwnHost() {
        var basalt = ore("basalt");
        var rows = List.of(row(basalt));

        assertTrue(coveredByIndependent(rows, basalt.copy()));
        assertFalse(coveredByIndependent(rows, ore("tuff")));
        assertFalse(coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void predicateAndGuardDetermineCoverageInsteadOfTheDisplayedStack() {
        var row = row(ore("basalt"))
                .withSameItemInputPredicate(0, stack -> BlockStateData.getProperty(stack, "stone") != null)
                .withItemInputGuard(0, stack -> !"tuff".equals(BlockStateData.getProperty(stack, "stone")));
        var rows = List.of(row);

        assertTrue(coveredByIndependent(rows, ore("deepslate")));
        assertFalse(coveredByIndependent(rows, ore("tuff")));
        assertFalse(coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void unrestrictedInputCoversAllHostsButInactiveRowsCoverNone() {
        var row = row(new ItemStack(Items.IRON_ORE));
        var rows = List.of(row);

        assertTrue(coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
        assertTrue(coveredByIndependent(rows, ore("basalt")));
        row.enabled = false;
        assertFalse(coveredByIndependent(rows, ore("basalt")));
        row.enabled = true;
        row.fakeRecipe = true;
        assertFalse(coveredByIndependent(rows, ore("basalt")));
    }

    @Test
    void guardedChoiceIncludesNonRepresentativeItemsOnlyForTheMatchingHost() {
        var group = row(new ItemStack(Items.GOLD_ORE))
                .withItemChoices(0, new InputChoices<>(Set.of(Items.GOLD_ORE, Items.IRON_ORE), Set.of()))
                .withItemInputGuard(0, stack -> "basalt".equals(BlockStateData.getProperty(stack, "stone")));
        assertTrue(coveredByIndependent(List.of(group), ore("basalt")));
        assertFalse(coveredByIndependent(List.of(group), ore("tuff")));
    }

    private static Recipe row(ItemStack input) {
        return new Recipe(new ItemStack[] {input}, null, null, null, null, 20, 16, 0);
    }

    private static ItemStack ore(String host) {
        var stack = new ItemStack(Items.IRON_ORE);
        BlockStateData.with(stack, "stone", host);
        return stack;
    }
}

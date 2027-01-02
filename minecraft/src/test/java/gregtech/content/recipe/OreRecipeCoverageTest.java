package gregtech.content.recipe;

import static gregtech.content.recipe.SharedOreCrushingRows.coveredByIndependent;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.bridge.stack.BlockStateData;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OreRecipeCoverageTest {
    private RecipeMap map;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @BeforeEach
    void createMap() {
        map = new RecipeMap(RecipeMapSpec.builder("test.ore.coverage", "Crusher", "textures/gui/test")
                .items(1, 1, 1)
                .build());
    }

    @AfterEach
    void unregister() {
        RecipeMap.unregister(map);
    }

    @Test
    void exactStackOnlyClaimsItsOwnHost() {
        var basalt = ore("basalt");
        map.addRecipe(row(basalt));

        assertTrue(coveredByIndependent(map, basalt.copy()));
        assertFalse(coveredByIndependent(map, ore("tuff")));
        assertFalse(coveredByIndependent(map, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void twoOreBatchLeavesTheSingleOreDefaultAvailable() {
        var single = ore("basalt");
        var pair = single.copyWithCount(2);
        var batch = row(pair);
        assertSame(batch, map.addRecipe(batch));

        assertSame(batch, map.findRecipe(List.of(pair), List.of(), false, 1, 1));
        assertTrue(coveredByIndependent(map, pair));
        assertNull(map.findRecipe(List.of(single), List.of(), false, 1, 1));
        assertFalse(coveredByIndependent(map, single));
    }

    @Test
    void predicateAndGuardDetermineCoverageInsteadOfTheDisplayedStack() {
        var row = row(ore("basalt"))
                .withSameItemInputPredicate(0, stack -> BlockStateData.getProperty(stack, "stone") != null)
                .withItemInputGuard(0, stack -> !"tuff".equals(BlockStateData.getProperty(stack, "stone")));
        map.addRecipe(row);

        assertTrue(coveredByIndependent(map, ore("deepslate")));
        assertFalse(coveredByIndependent(map, ore("tuff")));
        assertFalse(coveredByIndependent(map, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void unrestrictedInputCoversAllHostsButInactiveRowsCoverNone() {
        var row = row(new ItemStack(Items.IRON_ORE));
        map.addRecipe(row);

        assertTrue(coveredByIndependent(map, new ItemStack(Items.IRON_ORE)));
        assertTrue(coveredByIndependent(map, ore("basalt")));
        row.enabled = false;
        assertFalse(coveredByIndependent(map, ore("basalt")));
        row.enabled = true;
        row.fakeRecipe = true;
        assertFalse(coveredByIndependent(map, ore("basalt")));
    }

    @Test
    void guardedChoiceIncludesNonRepresentativeItemsOnlyForTheMatchingHost() {
        var group = row(new ItemStack(Items.GOLD_ORE))
                .withItemChoices(0, new InputChoices<>(Set.of(Items.GOLD_ORE, Items.IRON_ORE), Set.of()))
                .withItemInputGuard(0, stack -> "basalt".equals(BlockStateData.getProperty(stack, "stone")));
        map.addRecipe(group);
        assertTrue(coveredByIndependent(map, ore("basalt")));
        assertFalse(coveredByIndependent(map, ore("tuff")));
    }

    private static Recipe row(ItemStack input) {
        return new Recipe(
                new ItemStack[] {input}, new ItemStack[] {new ItemStack(Items.GRAVEL)}, null, null, null, 20, 16, 0);
    }

    private static ItemStack ore(String host) {
        var stack = new ItemStack(Items.IRON_ORE);
        BlockStateData.with(stack, "stone", host);
        return stack;
    }
}

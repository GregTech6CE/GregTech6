package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.stack.BlockStateData;
import gregtech.engine.recipe.Recipe;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SharedOilSandRowsTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void exactStackOnlyClaimsItsOwnHost() {
        var basalt = ore("basalt");
        var rows = List.of(row(basalt));

        assertTrue(SharedOilSandRows.coveredByIndependent(rows, basalt.copy()));
        assertFalse(SharedOilSandRows.coveredByIndependent(rows, ore("tuff")));
        assertFalse(SharedOilSandRows.coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void predicateAndGuardDetermineCoverageInsteadOfTheDisplayedStack() {
        var row = row(ore("basalt"))
                .withSameItemInputPredicate(0, stack -> BlockStateData.getProperty(stack, "stone") != null)
                .withItemInputGuard(0, stack -> !"tuff".equals(BlockStateData.getProperty(stack, "stone")));
        var rows = List.of(row);

        assertTrue(SharedOilSandRows.coveredByIndependent(rows, ore("deepslate")));
        assertFalse(SharedOilSandRows.coveredByIndependent(rows, ore("tuff")));
        assertFalse(SharedOilSandRows.coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
    }

    @Test
    void unrestrictedInputCoversAllHostsButViewerRowsCoverNone() {
        var row = row(new ItemStack(Items.IRON_ORE));
        var rows = List.of(row);

        assertTrue(SharedOilSandRows.coveredByIndependent(rows, new ItemStack(Items.IRON_ORE)));
        assertTrue(SharedOilSandRows.coveredByIndependent(rows, ore("basalt")));
        row.fakeRecipe = true;
        assertFalse(SharedOilSandRows.coveredByIndependent(rows, ore("basalt")));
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

package gregtech.gametest;

import gregtech.bootstrap.BootPhase;
import gregtech.bootstrap.BootTimeline;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.MachineRecipeBootstrap;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The built-in centrifuge fallback rows run in the recipe phase and lose to default-priority rows. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class BuiltinCentrifugeFallbackTests {
    private static final String BATCH = "boot_centrifuge";

    private BuiltinCentrifugeFallbackTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void fallbackStepRunsInRecipesBeforeAddons(GameTestHelper helper) {
        List<String> steps = MachineRecipeBootstrap.executedSteps();
        helper.assertTrue(
                steps.contains("RECIPES/BuiltinEventCentrifugeRecipes"),
                "centrifuge fallback step is missing from the RECIPES phase: " + steps);
        helper.assertTrue(
                BootTimeline.instance().current().ordinal() >= BootPhase.ADDONS.ordinal(),
                "the boot timeline never reached ADDONS: " + BootTimeline.instance().current());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void fallbackRowsLoseToDefaultPriority(GameTestHelper helper) {
        Recipe fallback = findEggRecipe();
        helper.assertTrue(fallback != null, "no centrifuge row matches minecraft:egg");
        helper.assertTrue(fallback.priority == -1, "centrifuge fallback priority is " + fallback.priority);

        Recipe probe = RecipeBuilder.of(16, 64)
                .itemInputs(new ItemStack(Items.EGG))
                .itemOutputs(new ItemStack(Items.DIRT))
                .build()
                .withPriority(0);
        helper.assertTrue(MachineRecipeMaps.Centrifuge.addRecipe(probe) == probe, "the priority 0 probe row was rejected");
        try {
            Recipe found = findEggRecipe();
            helper.assertTrue(found == probe, "a default-priority row did not win over the fallback");
        } finally {
            MachineRecipeMaps.Centrifuge.unlink(probe);
        }
        helper.succeed();
    }

    private static Recipe findEggRecipe() {
        return MachineRecipeMaps.Centrifuge.findRecipe(
                List.of(new ItemStack(Items.EGG)), List.of(), false, 1, 3);
    }
}

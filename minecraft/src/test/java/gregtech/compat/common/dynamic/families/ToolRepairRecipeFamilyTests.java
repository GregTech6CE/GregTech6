package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.GTToolRepairRecipe;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link ToolRepairRecipeFamily} under the live item and recipe registries. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolRepairRecipeFamilyTests {
    private static final String BATCH = "tool_repair_recipe_family";

    private ToolRepairRecipeFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void toolRepairFamilyFollowsConfigAndComputesExactDurabilityBonus(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var access = helper.getLevel().registryAccess();
        var enabledFlag = new boolean[] {false};
        var family = new ToolRepairRecipeFamily(() -> enabledFlag[0]);
        var pickaxe = GTToolItem.create(GTToolType.PICKAXE, Materials.Bronze, GTMaterialRegistry.get("Wood"));
        helper.assertTrue(!pickaxe.isEmpty() && pickaxe.isDamageableItem(), "bronze pickaxe is damageable");

        helper.assertTrue(
                family.hidesNativeRecipe(GTToolRepairRecipe.RECIPE_ID, manager),
                "ToolRepairRecipeFamily hides native gt6ce:tools/repair custom recipe");

        // Disabled -> zero static specs and zero focus matches.
        helper.assertTrue(
                family.staticEmiSpecs(manager).isEmpty()
                        && family.lookup(FocusQuery.outputItem(pickaxe), manager).isEmpty()
                        && family.lookup(FocusQuery.inputItem(pickaxe), manager).isEmpty(),
                "disabled TOOL_MERGING suppresses tool repair viewer specs");

        // Enabled -> 1 static summary + exact DISPLAY_ONLY repair spec on both R and U.
        enabledFlag[0] = true;
        var statics = family.staticEmiSpecs(manager);
        helper.assertTrue(statics.size() == 1, "enabled TOOL_MERGING registers 1 compact repair summary");
        helper.assertTrue(
                statics.get(0).transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && !statics.get(0).effectiveSupportsRecipeTree(),
                "tool repair summary is DISPLAY_ONLY without BoM");

        var outputLookup = family.lookup(FocusQuery.outputItem(pickaxe), manager);
        var inputLookup = family.lookup(FocusQuery.inputItem(pickaxe), manager);
        helper.assertTrue(
                outputLookup.replaceStaticSummaries()
                        && outputLookup.specs().size() == 1
                        && inputLookup.specs().size() == 1,
                "bronze pickaxe R and U both resolve exact tool repair spec");

        var spec = outputLookup.specs().get(0);
        helper.assertTrue(
                spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && !spec.effectiveSupportsRecipeTree()
                        && SyntheticRecipeFactory.create(spec) == null
                        && spec.inputs().size() == 2,
                "tool repair exact spec is DISPLAY_ONLY with 2 damaged inputs");
        int max = pickaxe.getMaxDamage();
        int expectedInputDamage = Math.min(max - 1, Math.max(1, (int) ((long) max * 3L / 4L)));
        long expectedRemaining = (long) (max - expectedInputDamage) * 2L + (long) max * 5L / 100L;
        int expectedOutputDamage = (int) Math.max(0L, max - expectedRemaining);
        var in0 = ((SlotSpec.Exact) spec.inputs().get(0)).stack();
        helper.assertTrue(
                in0.getDamageValue() == expectedInputDamage
                        && spec.output().getDamageValue() == expectedOutputDamage,
                "repair preview matches GTToolRepairRecipe +5% durability formula");

        // Bare/uninitialized tools and electric tools are never matched.
        var barePickaxe = new ItemStack(GTToolItems.get(GTToolType.PICKAXE));
        var electricDrill = GTElectricItems.get(ElectricToolAssembly.DRILL.id)
                .assembledCharged(Materials.Steel, ElectricToolAssembly.DRILL.defaultBattery());
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(barePickaxe), manager).isEmpty()
                        && family.lookup(FocusQuery.outputItem(electricDrill), manager)
                                .isEmpty(),
                "bare tools and electric tools do not produce manual tool repair specs");

        // Multi-material tool candidate queries must not falsely pin to the first material.
        var steelPickaxe = GTToolItem.create(GTToolType.PICKAXE, Materials.Steel, GTMaterialRegistry.get("Wood"));
        var multiMaterialQuery = FocusQuery.inputItems(List.of(pickaxe, steelPickaxe));
        helper.assertTrue(
                family.lookup(multiMaterialQuery, manager).isEmpty(),
                "multi-material tool candidate query does not pin to first material");

        // Empty RecipeManager disables repair lookup even when config is enabled.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager).isEmpty()
                        && family.lookup(FocusQuery.outputItem(pickaxe), emptyManager)
                                .isEmpty(),
                "empty RecipeManager suppresses tool repair family");

        helper.succeed();
    }
}

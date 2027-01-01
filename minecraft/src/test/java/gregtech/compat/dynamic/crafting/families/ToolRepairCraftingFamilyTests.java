package gregtech.compat.dynamic.crafting.families;


import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.GregTechConfig;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PocketToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.GTToolRepairRecipe;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeManager;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link ToolRepairCraftingFamily} verified directly against {@link GTToolRepairRecipe}. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolRepairCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private ToolRepairCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void toolRepairFamilyMatchesRealBackendForStandardAndPocketTools(GameTestHelper helper) {
        var level = helper.getLevel();
        var liveManager = level.getRecipeManager();
        var access = level.registryAccess();
        var wood = GTMaterialRegistry.get("Wood");
        var family = new ToolRepairCraftingFamily();
        var pickaxe = GTToolItem.create(GTToolType.PICKAXE, Materials.Bronze, wood);
        helper.assertTrue(!pickaxe.isEmpty() && pickaxe.isDamageableItem(), "bronze pickaxe is damageable");

        // Under default recipes.allow_tool_merging = false, ConfiguredRecipeRules omits gt6ce:tools/repair from
        // the server RecipeManager so client viewers stay silent without relying on local COMMON config.
        helper.assertTrue(
                RecipeLookupCompat.byKey(liveManager, GTToolRepairRecipe.RECIPE_ID) == null
                        && !family.hidesNativeRecipe(GTToolRepairRecipe.RECIPE_ID, liveManager)
                        && family.staticEmiSpecs(liveManager, access).isEmpty()
                        && family.lookup(FocusQuery.outputItem(pickaxe), liveManager, access)
                                .isEmpty(),
                "default disabled TOOL_MERGING omits gt6ce:tools/repair from RecipeManager and suppresses viewer specs");

        // Build a scratch RecipeManager with GTToolRepairRecipe enabled, mirroring a server with allow_tool_merging=true.
        var repairRecipe = new GTToolRepairRecipe(GTToolRepairRecipe.RECIPE_ID, CraftingBookCategory.EQUIPMENT);
        RecipeManager enabledManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        RecipeLookupCompat.replaceUnique(
                enabledManager, List.of(RecipeLookupCompat.entry(GTToolRepairRecipe.RECIPE_ID, repairRecipe)));

        GregTechConfig.overrideToolMergingForTesting(true);
        try {
            helper.assertTrue(
                    family.hidesNativeRecipe(GTToolRepairRecipe.RECIPE_ID, enabledManager),
                    "ToolRepairCraftingFamily hides native gt6ce:tools/repair when active in synced RecipeManager");

            var statics = family.staticEmiSpecs(enabledManager, access);
            helper.assertTrue(statics.size() == 1, "active repair recipe registers 1 compact summary");
            helper.assertTrue(
                    statics.get(0).transferPolicy() == TransferPolicy.DISPLAY_ONLY
                            && !statics.get(0).effectiveSupportsRecipeTree(),
                    "tool repair summary is DISPLAY_ONLY without BoM");

            // Standard tool: R and U both resolve and match real GTToolRepairRecipe matches/assemble.
            var outputLookup = family.lookup(FocusQuery.outputItem(pickaxe), enabledManager, access);
            var inputLookup = family.lookup(FocusQuery.inputItem(pickaxe), enabledManager, access);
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
            assertMatchesRealBackend(helper, enabledManager, spec, pickaxe.getItem());

            // Pocket tool modes: all 7 unfolded modes produce ordinary tools in backend GTToolRepairRecipe.
            // U must preserve the real pocket tool inputs and match backend output; R must stay empty when output differs.
            for (GTToolType pocketMode : PocketToolItem.MODES) {
                var pocket = GTToolItem.create(pocketMode, Materials.Steel, wood);
                helper.assertTrue(!pocket.isEmpty(), "pocket tool created for " + pocketMode.id());
                var pocketU = family.lookup(FocusQuery.inputItem(pocket), enabledManager, access);
                helper.assertTrue(
                        pocketU.specs().size() == 1,
                        "pocket tool U resolves 1 repair spec for " + pocketMode.id());
                var uSpec = pocketU.specs().get(0);
                assertMatchesRealBackend(helper, enabledManager, uSpec, pocket.getItem());

                var pocketR = family.lookup(FocusQuery.outputItem(pocket), enabledManager, access);
                if (pocketMode == GTToolType.POCKET_MULTITOOL) {
                    helper.assertTrue(
                            pocketR.specs().size() == 1,
                            "POCKET_MULTITOOL R resolves because backend produces POCKET_MULTITOOL");
                    assertMatchesRealBackend(helper, enabledManager, pocketR.specs().get(0), pocket.getItem());
                } else {
                    helper.assertTrue(
                            pocketR.isEmpty(),
                            "unfolded pocket tool R must be empty when backend produces ordinary tool: "
                                    + pocketMode.id());
                    helper.assertTrue(
                            statics.get(0).indexOutputs().stream().noneMatch(s -> s.is(pocket.getItem())),
                            "static summary output index omits unfolded pocket tool: " + pocketMode.id());
                }
            }

            // Bare/uninitialized tools and electric tools are never matched.
            var barePickaxe = new ItemStack(GTToolItems.get(GTToolType.PICKAXE));
            var electricDrill = GTElectricItems.get(ElectricToolAssembly.DRILL.id)
                    .assembledCharged(Materials.Steel, ElectricToolAssembly.DRILL.defaultBattery());
            helper.assertTrue(
                    family.lookup(FocusQuery.outputItem(barePickaxe), enabledManager, access)
                                    .isEmpty()
                            && family.lookup(FocusQuery.outputItem(electricDrill), enabledManager, access)
                                    .isEmpty(),
                    "bare tools and electric tools do not produce manual tool repair specs");

            // Multi-material tool candidate queries must not falsely pin to the first material.
            var steelPickaxe = GTToolItem.create(GTToolType.PICKAXE, Materials.Steel, wood);
            var multiMaterialQuery = FocusQuery.inputItems(List.of(pickaxe, steelPickaxe));
            helper.assertTrue(
                    family.lookup(multiMaterialQuery, enabledManager, access).isEmpty(),
                    "multi-material tool candidate query does not pin to first material");
        } finally {
            GregTechConfig.overrideToolMergingForTesting(null);
        }

        helper.succeed();
    }

    private static void assertMatchesRealBackend(
            GameTestHelper helper,
            RecipeManager enabledManager,
            gregtech.compat.dynamic.crafting.CraftingDisplaySpec spec,
            net.minecraft.world.item.Item expectedInputItem) {
        var in0 = ((SlotSpec.Exact) spec.inputs().get(0)).stack();
        var in1 = ((SlotSpec.Exact) spec.inputs().get(1)).stack();
        helper.assertTrue(
                in0.is(expectedInputItem) && in1.is(expectedInputItem),
                "repair preview inputs must keep exact queried item " + expectedInputItem + ", got " + in0 + " / " + in1);

        var grid = new TransientCraftingContainer(
                new AbstractContainerMenu(null, -1) {
                    @Override
                    public ItemStack quickMoveStack(Player player, int index) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean stillValid(Player player) {
                        return true;
                    }
                },
                2,
                2);
        grid.setItem(0, in0.copy());
        grid.setItem(1, in1.copy());
        var query = RecipeLookupCompat.craftingQuery(grid);
        var match = query.find(enabledManager, helper.getLevel());
        helper.assertTrue(match != null && match.recipe() instanceof GTToolRepairRecipe, "real GTToolRepairRecipe matches displayed inputs");
        ItemStack realOut = query.assemble(match, helper.getLevel().registryAccess());
        helper.assertTrue(
                realOut.is(spec.output().getItem())
                        && realOut.getDamageValue() == spec.output().getDamageValue()
                        && GTToolHelper.getHead(realOut) == GTToolHelper.getHead(spec.output())
                        && GTToolHelper.getHandle(realOut) == GTToolHelper.getHandle(spec.output()),
                "displayed repair output must exactly match real backend assemble: expected "
                        + realOut
                        + " dmg="
                        + realOut.getDamageValue()
                        + ", got "
                        + spec.output()
                        + " dmg="
                        + spec.output().getDamageValue());
    }
}

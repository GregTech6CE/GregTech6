package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.recipe.WireSizeRules;
import java.util.HashSet;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link WireSizeCraftingFamily} under the live item and recipe registries. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WireSizeCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private WireSizeCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void wireSizeFamilyCoversDeterministicAndCycledLookupsAndCompactSummaries(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var access = helper.getLevel().registryAccess();
        var family = new WireSizeCraftingFamily();

        helper.assertTrue(
                family.hidesNativeRecipe(WireSizeRules.MERGE_RECIPE_ID, manager)
                        && family.hidesNativeRecipe(WireSizeRules.SPLIT_RECIPE_ID, manager),
                "WireSizeCraftingFamily hides native merge/split custom recipes when active");

        // Static EMI summaries stay compact (2 summaries total: split + merge).
        var statics = family.staticEmiSpecs(manager);
        helper.assertTrue(statics.size() == 2, "expected 2 static wire summaries, got " + statics.size());
        for (CraftingDisplaySpec spec : statics) {
            helper.assertTrue(
                    spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                            && !spec.effectiveSupportsRecipeTree()
                            && spec.cycle() instanceof CycleSpec.CorrelatedFrames frames
                            && frames.frameCount() >= 2,
                    "static wire summary must be DISPLAY_ONLY with correlated cycling: " + spec.id());
        }

        Item copper1x = WireSizeRules.wireItem("copper", 1);
        Item copper2x = WireSizeRules.wireItem("copper", 2);
        Item copper4x = WireSizeRules.wireItem("copper", 4);
        Item copper8x = WireSizeRules.wireItem("copper", 8);
        Item copper15x = WireSizeRules.wireItem("copper", 15);
        Item copper16x = WireSizeRules.wireItem("copper", 16);
        helper.assertTrue(
                copper1x != null
                        && copper2x != null
                        && copper4x != null
                        && copper8x != null
                        && copper15x != null
                        && copper16x != null,
                "copper bare wires exist");

        // 2x R -> deterministic 1x + 1x -> 2x supporting + transfer and AE2 pattern encoding.
        var twoXR = family.lookup(FocusQuery.outputItem(new ItemStack(copper2x)), manager);
        helper.assertTrue(twoXR.replaceStaticSummaries() && twoXR.specs().size() == 1, "2x R resolves 1 exact spec");
        var twoXSpec = twoXR.specs().get(0);
        helper.assertTrue(
                twoXSpec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && !twoXSpec.effectiveSupportsRecipeTree()
                        && twoXSpec.exposeInOutputIndex(),
                "2x R is deterministic FULL_CRAFTING_AND_PATTERN without BoM");
        var twoXBacking = SyntheticRecipeFactory.create(twoXSpec);
        helper.assertTrue(
                twoXBacking instanceof ShapelessRecipe && twoXBacking.getIngredients().size() == 2,
                "2x R synthesizes 2-input ShapelessRecipe");

        // 4x R -> DISPLAY_ONLY correlated multi-partition cycle.
        var fourXR = family.lookup(FocusQuery.outputItem(new ItemStack(copper4x)), manager);
        helper.assertTrue(fourXR.specs().size() == 1, "4x R resolves 1 cycled merge spec");
        helper.assertTrue(
                fourXR.specs().get(0).transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && fourXR.specs().get(0).cycle() instanceof CycleSpec.CorrelatedFrames f
                        && f.frameCount() >= 4,
                "4x R cycles all valid partitions in lockstep");

        // 1x R -> DISPLAY_ONLY sequential 2x..16x split cycle (15 frames).
        var oneXR = family.lookup(FocusQuery.outputItem(new ItemStack(copper1x)), manager);
        helper.assertTrue(oneXR.specs().size() == 1, "1x R resolves 1 split summary");
        helper.assertTrue(
                oneXR.specs().get(0).transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && oneXR.specs().get(0).cycle() instanceof CycleSpec.CorrelatedFrames splitFrames
                        && splitFrames.frameCount() == 15,
                "1x R cycles all 15 larger wire sizes 2x..16x");

        // 8x U -> deterministic split (exposeInOutputIndex == false) + merge cycle with fixed slot 0 = 8x.
        var eightXU = family.lookup(FocusQuery.inputItem(new ItemStack(copper8x)), manager);
        helper.assertTrue(
                eightXU.specs().size() == 2, "8x U resolves split + merge specs, got " + eightXU.specs().size());
        var splitSpec = eightXU.specs().get(0);
        helper.assertTrue(
                splitSpec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && !splitSpec.exposeInOutputIndex()
                        && WireSizeCraftingFamily.SPLIT_SUMMARY_ID.equals(splitSpec.requiredStaticSummaryId())
                        && splitSpec.output().is(copper1x)
                        && splitSpec.output().getCount() == 8
                        && SyntheticRecipeFactory.create(splitSpec) instanceof ShapelessRecipe,
                "8x U split is transferable, bound to split summary, hidden from output index, and yields 8x 1x copper");
        var mergeFrom8 = eightXU.specs().get(1);
        helper.assertTrue(
                mergeFrom8.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && !mergeFrom8.exposeInOutputIndex()
                        && WireSizeCraftingFamily.MERGE_SUMMARY_ID.equals(mergeFrom8.requiredStaticSummaryId())
                        && mergeFrom8.inputs().get(0) instanceof SlotSpec.Exact exact
                        && exact.stack().is(copper8x),
                "8x U merge pins slot 0 to 8x copper, binds to merge summary, and hides from output index");

        // 1x U -> balanced merge frames keep cycle compact and showcase every target size 2x..16x in the first 15 frames.
        var oneXU = family.lookup(FocusQuery.inputItem(new ItemStack(copper1x)), manager);
        helper.assertTrue(oneXU.specs().size() == 1, "1x U resolves 1 balanced merge spec");
        var oneXCycle = (CycleSpec.CorrelatedFrames) oneXU.specs().get(0).cycle();
        helper.assertTrue(
                oneXCycle != null && oneXCycle.frameCount() <= 80 && oneXCycle.frameCount() >= 15,
                "1x U cycle stays compact instead of 600+ frames, got "
                        + (oneXCycle == null ? -1 : oneXCycle.frameCount()));
        var openingTargets = new HashSet<Integer>();
        for (int i = 0; i < 15; i++) {
            var outWire = WireSizeRules.bareWireSpec(oneXCycle.frames().get(i).output());
            helper.assertTrue(outWire != null, "1x U frame " + i + " outputs a valid bare wire");
            openingTargets.add(outWire.size());
        }
        helper.assertTrue(
                openingTargets.size() == 15,
                "first 15 frames of 1x U must showcase all 15 target sizes 2x..16x, got " + openingTargets);

        // 15x U -> unique merge sample (15x + 1x -> 16x) is also deterministic FULL_CRAFTING_AND_PATTERN.
        var fifteenXU = family.lookup(FocusQuery.inputItem(new ItemStack(copper15x)), manager);
        helper.assertTrue(fifteenXU.specs().size() == 2, "15x U resolves split + unique 15x+1x->16x merge");
        var uniqueMerge = fifteenXU.specs().get(1);
        helper.assertTrue(
                uniqueMerge.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && !uniqueMerge.exposeInOutputIndex()
                        && uniqueMerge.output().is(copper16x)
                        && SyntheticRecipeFactory.create(uniqueMerge) instanceof ShapelessRecipe,
                "15x U unique merge is deterministic FULL_CRAFTING_AND_PATTERN");

        // Empty RecipeManager disables wire lookups and static summaries.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager).isEmpty()
                        && family.lookup(FocusQuery.outputItem(new ItemStack(copper2x)), emptyManager)
                                .isEmpty()
                        && !family.hidesNativeRecipe(WireSizeRules.MERGE_RECIPE_ID, emptyManager),
                "inactive RecipeManager suppresses wire family");

        helper.succeed();
    }
}

package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.item.WoodenBucketItem;
import gregtech.content.tool.WoodenBucketCatalog;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link WoodenBucketLookupFamily} under the live item and recipe registries. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WoodenBucketLookupFamilyTests {
    private static final String BATCH = "wooden_bucket_lookup_family";

    private WoodenBucketLookupFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void woodenBucketLookupFamilyResolvesFilledBucketsToEmptyBucketCrafting(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var access = helper.getLevel().registryAccess();
        var family = new WoodenBucketLookupFamily();

        var band = WoodenBucketCatalog.BANDS.get(0);
        Item emptyItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", WoodenBucketCatalog.itemId(band, WoodenBucketCatalog.empty())));
        Item waterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", WoodenBucketCatalog.itemId(band, WoodenBucketCatalog.water())));
        helper.assertTrue(
                emptyItem instanceof WoodenBucketItem && waterItem instanceof WoodenBucketItem,
                "wooden bucket empty and water variants exist for band " + band.id());

        // Static EMI fallback is 1 compact DISPLAY_ONLY summary indexing filled variants.
        var statics = family.staticEmiSpecs(manager);
        helper.assertTrue(statics.size() == 1, "expected 1 static wooden bucket summary, got " + statics.size());
        var summary = statics.get(0);
        helper.assertTrue(
                summary.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && !summary.effectiveSupportsRecipeTree()
                        && summary.indexOutputs().stream().anyMatch(s -> s.is(waterItem))
                        && summary.indexOutputs().stream().noneMatch(s -> s.is(emptyItem)),
                "wooden bucket summary indexes filled variants without duplicating empty buckets");

        // Filled bucket R -> exact empty bucket crafting recipe with remainder and backing recipe, no BoM.
        var waterR = family.lookup(FocusQuery.outputItem(new ItemStack(waterItem)), manager);
        helper.assertTrue(
                waterR.replaceStaticSummaries() && !waterR.specs().isEmpty(), "filled bucket R resolves empty recipe");
        var spec = waterR.specs().get(0);
        helper.assertTrue(
                spec.output().is(emptyItem)
                        && spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && !spec.effectiveSupportsRecipeTree()
                        && spec.hasRemainderSlots()
                        && spec.remainder() != null,
                "filled bucket lookup yields exact empty-bucket crafting spec with tool remainder and no BoM");
        var backing = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(
                backing instanceof ShapedRecipe && backing.getResultItem(access).is(emptyItem),
                "filled bucket lookup synthesizes valid ShapedRecipe producing empty bucket");

        // Empty bucket R and filled bucket U do not duplicate native crafting recipes.
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(new ItemStack(emptyItem)), manager)
                        .isEmpty(),
                "empty wooden bucket R does not duplicate native recipe");
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(new ItemStack(waterItem)), manager)
                        .isEmpty(),
                "filled wooden bucket U is not handled by bucket lookup family");

        // Cache invalidation + empty RecipeManager yields zero entries.
        family.invalidateCache();
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager).isEmpty()
                        && family.lookup(FocusQuery.outputItem(new ItemStack(waterItem)), emptyManager)
                                .isEmpty(),
                "empty RecipeManager yields no wooden bucket lookup specs");

        helper.succeed();
    }
}

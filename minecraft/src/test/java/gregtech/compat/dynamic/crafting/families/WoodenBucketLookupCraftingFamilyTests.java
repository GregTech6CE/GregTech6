package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.item.WoodenBucketItem;
import gregtech.content.tool.WoodenBucketCatalog;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.core.RegistryAccess;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for {@link WoodenBucketLookupCraftingFamily} under the live item and recipe registries. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WoodenBucketLookupCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private WoodenBucketLookupCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void woodenBucketLookupFamilyResolvesFilledBucketsToEmptyBucketCrafting(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var access = helper.getLevel().registryAccess();
        var family = new WoodenBucketLookupCraftingFamily();

        var band = WoodenBucketCatalog.BANDS.get(0);
        Item emptyItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", WoodenBucketCatalog.itemId(band, WoodenBucketCatalog.empty())));
        Item waterItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce", WoodenBucketCatalog.itemId(band, WoodenBucketCatalog.water())));
        helper.assertTrue(
                emptyItem instanceof WoodenBucketItem && waterItem instanceof WoodenBucketItem,
                "wooden bucket empty and water variants exist for band " + band.id());

        // Static EMI fallback is 1 compact DISPLAY_ONLY summary indexing filled variants.
        var statics = family.staticEmiSpecs(manager, access);
        helper.assertTrue(statics.size() == 1, "expected 1 static wooden bucket summary, got " + statics.size());
        var summary = statics.get(0);
        helper.assertTrue(
                summary.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && !summary.effectiveSupportsRecipeTree()
                        && summary.indexOutputs().stream().anyMatch(s -> s.is(waterItem))
                        && summary.indexOutputs().stream().noneMatch(s -> s.is(emptyItem)),
                "wooden bucket summary indexes filled variants without duplicating empty buckets");

        // Filled bucket R -> exact empty bucket crafting recipe with remainder and backing recipe, no BoM.
        var waterR = family.lookup(FocusQuery.outputItem(new ItemStack(waterItem)), manager, access);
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
                family.lookup(FocusQuery.outputItem(new ItemStack(emptyItem)), manager, access)
                        .isEmpty(),
                "empty wooden bucket R does not duplicate native recipe");
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(new ItemStack(waterItem)), manager, access)
                        .isEmpty(),
                "filled wooden bucket U is not handled by bucket lookup family");

        // Addon recipe whose getResultItem requires a live HolderLookup.Provider (lookupOrThrow) must survive,
        // and unknown custom CraftingRecipe subclasses must downgrade to DISPLAY_ONLY (or drop when > 9 inputs).
        var customManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        var registryDependentId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test_bucket_registry_dependent");
        var plainShapelessId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test_bucket_plain_shapeless");
        var oversizedCustomId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test_bucket_oversized_custom");
        var registryDependent = new RegistryDependentBucketRecipe(
                registryDependentId,
                emptyItem,
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.OAK_PLANKS), Ingredient.of(Items.COPPER_INGOT)));
        var plainShapeless = RecipeLookupCompat.shapeless(
                plainShapelessId,
                "",
                CraftingBookCategory.MISC,
                new ItemStack(emptyItem),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.OAK_PLANKS), Ingredient.of(Items.COPPER_INGOT)));
        var oversizedInputs = NonNullList.withSize(10, Ingredient.of(Items.OAK_PLANKS));
        var oversizedCustom = new RegistryDependentBucketRecipe(oversizedCustomId, emptyItem, oversizedInputs);
        RecipeLookupCompat.replaceUnique(
                customManager,
                List.of(
                        RecipeLookupCompat.entry(plainShapelessId, plainShapeless),
                        RecipeLookupCompat.entry(registryDependentId, registryDependent),
                        RecipeLookupCompat.entry(oversizedCustomId, oversizedCustom)));

        var customStatics = family.staticEmiSpecs(customManager, access);
        helper.assertTrue(
                customStatics.size() == 1,
                "registry-dependent addon bucket recipe produces static summary with active RegistryAccess");
        var customLookup = family.lookup(FocusQuery.outputItem(new ItemStack(waterItem)), customManager, access);
        helper.assertTrue(
                customLookup.specs().size() == 2,
                "expected 2 specs (plain shapeless + 2-slot custom, skipping 10-slot oversized), got "
                        + customLookup.specs().size());
        long fullTransferCount = customLookup.specs().stream()
                .filter(s -> s.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN)
                .count();
        long displayOnlyCount = customLookup.specs().stream()
                .filter(s -> s.transferPolicy() == TransferPolicy.DISPLAY_ONLY)
                .count();
        helper.assertTrue(
                fullTransferCount == 1 && displayOnlyCount == 1,
                "only provable Shaped/Shapeless bucket recipes claim FULL_CRAFTING_AND_PATTERN; unknown custom recipe downgrades to DISPLAY_ONLY");

        // Cache invalidation + empty RecipeManager yields zero entries.
        family.invalidateCache();
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager, access).isEmpty()
                        && family.lookup(FocusQuery.outputItem(new ItemStack(waterItem)), emptyManager, access)
                                .isEmpty(),
                "empty RecipeManager yields no wooden bucket lookup specs");

        helper.succeed();
    }

    private static final class RegistryDependentBucketRecipe extends GTCustomCraftingRecipe {
        private final Item emptyBucket;
        private final NonNullList<Ingredient> ingredients;

        RegistryDependentBucketRecipe(ResourceLocation id, Item emptyBucket, NonNullList<Ingredient> ingredients) {
            super(id, CraftingBookCategory.MISC);
            this.emptyBucket = emptyBucket;
            this.ingredients = ingredients;
        }

        @Override
        public NonNullList<Ingredient> getIngredients() {
            return ingredients;
        }

        @Override
        protected boolean onMatches(CraftingGridView grid, Level level) {
            return false;
        }

        @Override
        protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider lookup) {
            lookup.lookupOrThrow(Registries.ITEM);
            return new ItemStack(emptyBucket);
        }

//? if >=1.21.1 {
        /*@Override
        public ItemStack getResultItem(HolderLookup.Provider lookup) {
            lookup.lookupOrThrow(Registries.ITEM);
            return new ItemStack(emptyBucket);
        }
*///?} else {
        @Override
        public ItemStack getResultItem(RegistryAccess access) {
            access.lookupOrThrow(Registries.ITEM);
            return new ItemStack(emptyBucket);
        }
//?}

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= ingredients.size();
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return RecipeSerializer.SHAPELESS_RECIPE;
        }
    }
}

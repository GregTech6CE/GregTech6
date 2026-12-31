package gregtech.compat.jei;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.families.FormConversionRecipeFamily;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemFormTags;
import gregtech.engine.material.ItemMaterialForms;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** GameTests for lazy JEI lookup and static EMI BoM specs of {@link FormConversionRecipeFamily}. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FormConversionJeiTests {
    private static final String BATCH = "form_conversion_dynamic";

    private FormConversionJeiTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void formLookupTracksAliasPublicationAndRollback(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var registry = new DynamicLookupRegistry();
        registry.registerFamily(new FormConversionRecipeFamily());
        var focus = new ItemStack(Items.IRON_SWORD);
        BooleanSupplier hasUses = LoaderHooks.isModLoaded("jei")
                ? JeiLookupChecks.reusedInput(registry, manager, helper.getLevel().registryAccess(), focus)
                : () -> !lookupInput(registry, manager, focus).isEmpty();

        helper.assertFalse(hasUses.getAsBoolean(), "an ordinary sword has no form conversions");
        long published;
        var checkpoint = ItemMaterialForms.beginTagGeneration();
        try {
            long before = registry.lookupStateVersion();
            ItemMaterialForms.publishTags(new ItemFormTags.Import(
                    Map.of(Items.IRON_SWORD, FormIdentity.item(MaterialPrefix.dust, Materials.Iron)), Map.of()));
            published = registry.lookupStateVersion();
            helper.assertTrue(published != before && hasUses.getAsBoolean(),
                    "the same focus must pick up a newly published iron dust alias");
        } finally {
            ItemMaterialForms.restoreTagGeneration(checkpoint);
        }
        helper.assertTrue(registry.lookupStateVersion() != published && !hasUses.getAsBoolean(),
                "rollback must remove the temporary alias from the same lookup");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void jeiLookupMaterializesDeterministicShapedAndShapelessRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        var family = new FormConversionRecipeFamily();
        var registry = new DynamicLookupRegistry();
        registry.registerFamily(family);

        helper.assertTrue(
                family.staticSpecsAreComplete(),
                "FormConversionRecipeFamily declares staticSpecsAreComplete for EMI BoM preservation");
        helper.assertTrue(
                family.hidesNativeRecipe(FormConversionRules.RECIPE_ID, manager),
                "FormConversionRecipeFamily hides native gt6ce:form_conversion custom recipe");
        helper.assertTrue(
                registry.lookupCrafting(FocusQuery.outputItem(new ItemStack(Items.IRON_INGOT)), manager, true)
                        .isEmpty(),
                "EMI focus dispatch skips complete static form conversion family");

        // Iron dust: 2 positioned 1ToY (slot 0 -> dustTiny, slot 1 -> dustSmall) + 1 XToY (9 -> blockDust).
        var ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        var ironTiny = GTItems.getStack(MaterialPrefix.dustTiny, Materials.Iron, 1);
        var ironSmall = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1);
        var byInput = lookupInput(registry, manager, ironDust);
        helper.assertTrue(byInput.size() >= 3, "iron dust has 1ToY and XToY JEI entries, got " + byInput.size());

        boolean sawTinyAtSlot0 = false;
        boolean sawSmallAtSlot1 = false;
        boolean sawNineToBlock = false;
        for (CraftingRecipe recipe : byInput) {
            assertValidIngredients(helper, recipe);
            var out = recipe.getResultItem(access);
            if (out.is(ironTiny.getItem()) && out.getCount() == 9) {
                helper.assertTrue(
                        recipe instanceof ShapedRecipe shaped
                                && shaped.getWidth() == 3
                                && shaped.getHeight() == 3
                                && !shaped.getIngredients().get(0).isEmpty()
                                && shaped.getIngredients().get(1).isEmpty(),
                        "dust -> dustTiny is 3x3 shaped pinned to slot 0");
                sawTinyAtSlot0 = true;
            } else if (out.is(ironSmall.getItem()) && out.getCount() == 4) {
                helper.assertTrue(
                        recipe instanceof ShapedRecipe shaped
                                && shaped.getWidth() == 3
                                && shaped.getHeight() == 3
                                && shaped.getIngredients().get(0).isEmpty()
                                && !shaped.getIngredients().get(1).isEmpty(),
                        "dust -> dustSmall is 3x3 shaped pinned to slot 1");
                sawSmallAtSlot1 = true;
            } else if (recipe instanceof ShapelessRecipe && recipe.getIngredients().size() == 9) {
                sawNineToBlock = true;
            }
        }
        helper.assertTrue(
                sawTinyAtSlot0 && sawSmallAtSlot1 && sawNineToBlock,
                "iron dust JEI input lookup covers dustTiny@0, dustSmall@1, and 9x -> blockDust");

        // Output lookup for iron ingot finds 9 nuggets, 4 chunks, 3 billets, and 1 iron block.
        var byOutput = lookupOutput(registry, manager, new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(
                byOutput.stream().anyMatch(r -> r instanceof ShapelessRecipe && r.getIngredients().size() == 9),
                "iron ingot output lookup includes 9x nugget shapeless conversion");
        helper.assertTrue(
                byOutput.stream()
                        .anyMatch(r -> r instanceof ShapedRecipe shaped
                                && shaped.getWidth() == 3
                                && shaped.getHeight() == 3
                                && !shaped.getIngredients().get(0).isEmpty()
                                && r.getResultItem(access).getCount() == 9),
                "iron ingot output lookup includes iron_block@0 -> 9x iron_ingot shaped conversion");

        // Static EMI specs preserve BoM support for deterministic conversions.
        var ironOutputSpecs = family.lookup(FocusQuery.outputItem(new ItemStack(Items.IRON_INGOT)), manager).specs();
        helper.assertTrue(!ironOutputSpecs.isEmpty(), "iron ingot has form conversion display specs");
        for (CraftingDisplaySpec spec : ironOutputSpecs) {
            helper.assertTrue(
                    spec.effectiveSupportsRecipeTree(),
                    "form conversion spec must preserve BoM recipe-tree support: " + spec.id());
        }

        // Prefix alias lookup: GT6 casingSmall is registered as itemCasing in the port.
        var ironCasing = GTItems.getStack(MaterialPrefix.itemCasing, Materials.Iron, 1);
        var casingRecipes = lookupOutput(registry, manager, ironCasing);
        helper.assertTrue(
                casingRecipes.stream()
                        .anyMatch(r -> r instanceof ShapelessRecipe
                                && r.getIngredients().size() == 5
                                && r.getResultItem(access).getCount() == 1),
                "itemCasing output lookup includes 5x plateTiny -> 1x itemCasing conversion");
        helper.assertTrue(
                casingRecipes.stream()
                        .anyMatch(r -> r instanceof ShapelessRecipe
                                && r.getIngredients().size() == 9
                                && r.getResultItem(access).getCount() == 2),
                "itemCasing output lookup includes 9x plateTiny -> 2x itemCasing conversion");

        // Clay dust output/input candidates stay isolated from ClayBrown.
        var clayDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Clay"), 1);
        var clayBrownDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("ClayBrown"), 1);
        var clayTiny = GTItems.getStack(MaterialPrefix.dustTiny, GTMaterialRegistry.get("Clay"), 1);
        var clayRecipes = lookupOutput(registry, manager, clayTiny);
        var clayUnpack = clayRecipes.stream()
                .filter(r -> r instanceof ShapedRecipe && r.getResultItem(access).getCount() == 9)
                .findFirst()
                .orElseThrow();
        var claySlot = clayUnpack.getIngredients().get(0);
        helper.assertTrue(claySlot.test(clayDust) && !claySlot.test(clayBrownDust), "clay JEI slot excludes ClayBrown");

        // Inactive RecipeManager (e.g. gt6ce:form_conversion disabled) yields zero JEI and EMI pages.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                lookupInput(registry, emptyManager, ironDust).isEmpty()
                        && lookupOutput(registry, emptyManager, ironTiny).isEmpty()
                        && family.staticEmiSpecs(emptyManager).isEmpty(),
                "inactive RecipeManager suppresses form conversion pages");

        // Rule filter removes matching JEI pages immediately and restores them on close.
        try (var ignored = FormConversionRules.addFilter(
                (in, out, mat, count) -> !(in.equals("dust") && out.equals("dustSmall") && mat.equals("Iron")))) {
            helper.assertTrue(
                    lookupOutput(registry, manager, ironSmall).stream()
                            .noneMatch(r -> r.getResultItem(access).getCount() == 4),
                    "filtered dust -> dustSmall disappears from JEI output lookup");
        } catch (Exception failure) {
            throw new AssertionError("filter close failed", failure);
        }

        // Positioned ToolShapelessRecipe (minecraft:white_dye: bone meal -> white dye) stays visible in JEI
        // through native ToolCraftingDisplay (not hidden+re-emitted under the same RecipeHolder ID).
        ResourceLocation whiteDyeId = ResourceLocation.fromNamespaceAndPath("minecraft", "white_dye");
        CraftingRecipe nativeWhiteDye = (CraftingRecipe) RecipeLookupCompat.byKey(manager, whiteDyeId);
        helper.assertTrue(nativeWhiteDye != null, "minecraft:white_dye crafting recipe exists");
        helper.assertTrue(
                family.hidesNativeRecipe(whiteDyeId, manager)
                        && !family.hidesNativeRecipeInJei(whiteDyeId, manager),
                "positioned minecraft:white_dye is replaced in EMI but preserved natively in JEI");
        helper.assertTrue(
                family.staticEmiSpecs(manager, access).stream().anyMatch(s -> whiteDyeId.equals(s.id())),
                "EMI static specs still provide 3x3 positioned replacement for minecraft:white_dye");

        // Simulate JEI's distinct() + hidden-set filtering order across native + dynamic plugins for both U and R.
        assertWhiteDyeSurvivesJeiDistinctAndHide(
                helper, registry, manager, access, whiteDyeId, nativeWhiteDye, FocusQuery.inputItem(new ItemStack(Items.BONE_MEAL)), "bone_meal U");
        assertWhiteDyeSurvivesJeiDistinctAndHide(
                helper, registry, manager, access, whiteDyeId, nativeWhiteDye, FocusQuery.outputItem(new ItemStack(Items.WHITE_DYE)), "white_dye R");

        if (LoaderHooks.isModLoaded("jei")) {
            JeiLookupChecks.verifyFilterInvalidatesLookupHotCache(helper, registry, manager, access, ironSmall);
        }

        helper.succeed();
    }

    private static void assertWhiteDyeSurvivesJeiDistinctAndHide(
            GameTestHelper helper,
            DynamicLookupRegistry registry,
            RecipeManager manager,
            HolderLookup.Provider access,
            ResourceLocation whiteDyeId,
            CraftingRecipe nativeWhiteDye,
            FocusQuery query,
            String label) {
        var dynamicEntries = UnifiedDynamicJeiPlugin.lookup(registry, query, manager, access);
        Object nativeWrapped = wrapRecipe(whiteDyeId, nativeWhiteDye);
        var combined = new ArrayList<Object>(1 + dynamicEntries.size());
        combined.add(nativeWrapped);
        for (var entry : dynamicEntries) {
            combined.add(wrapRecipe(entry.id(), entry.recipe()));
        }
        var hidden = new HashSet<Object>();
        if (registry.hidesNativeRecipeInJei(whiteDyeId, manager)) {
            hidden.add(nativeWrapped);
        }
        long whiteDyeCount = combined.stream()
                .distinct()
                .filter(entry -> !hidden.contains(entry))
                .filter(entry -> whiteDyeId.equals(RecipeLookupCompat.rawEntryId(entry)))
                .count();
        helper.assertTrue(
                whiteDyeCount == 1,
                "JEI distinct + hide order must preserve exactly 1 minecraft:white_dye for "
                        + label
                        + ", got "
                        + whiteDyeCount);
    }

    private static Object wrapRecipe(ResourceLocation id, CraftingRecipe recipe) {
//? if >=1.21.1 {
        /*return new RecipeHolder<>(id, recipe);
*///?} else {
        return recipe;
//?}
    }

    /** Isolated behind {@link LoaderHooks#isModLoaded} so JEI API classes only load when JEI is present. */
    private static final class JeiLookupChecks {
        private JeiLookupChecks() {}

        static BooleanSupplier reusedInput(
                DynamicLookupRegistry registry, RecipeManager manager, HolderLookup.Provider access, ItemStack focus) {
            var lookup = new UnifiedDynamicJeiPlugin.Lookup(registry, () -> manager, () -> access);
            var ingredient = new ItemStackTypedIngredient(focus);
            return () -> !lookup.getRecipesForInput(ingredient).isEmpty();
        }

        static void verifyFilterInvalidatesLookupHotCache(
                GameTestHelper helper,
                DynamicLookupRegistry registry,
                RecipeManager manager,
                HolderLookup.Provider access,
                ItemStack ironSmall) {
            var lookup = new UnifiedDynamicJeiPlugin.Lookup(registry, () -> manager, () -> access);
            ITypedIngredient<ItemStack> reusedFocus = new ItemStackTypedIngredient(ironSmall);

            long before = countFourOutput(lookup.getRecipesForOutput(reusedFocus), access);
            helper.assertTrue(before == 1, "Lookup initially returns 1 dust -> 4x dustSmall recipe, got " + before);

            try (var ignored = FormConversionRules.addFilter(
                    (in, out, mat, count) -> !(in.equals("dust") && out.equals("dustSmall") && mat.equals("Iron")))) {
                long whileFiltered = countFourOutput(lookup.getRecipesForOutput(reusedFocus), access);
                helper.assertTrue(
                        whileFiltered == 0,
                        "reusing identical ITypedIngredient through Lookup reflects addFilter immediately, got "
                                + whileFiltered);
            } catch (Exception failure) {
                throw new AssertionError("filter close failed", failure);
            }

            long afterClose = countFourOutput(lookup.getRecipesForOutput(reusedFocus), access);
            helper.assertTrue(
                    afterClose == 1,
                    "reusing identical ITypedIngredient through Lookup restores recipe after filter close, got "
                            + afterClose);
        }

        private static long countFourOutput(
                List<RecipeLookupCompat.CraftingEntry> entries, HolderLookup.Provider access) {
            return entries.stream()
                    .filter(e -> RecipeLookupCompat.resultItem(e.recipe(), access).getCount() == 4)
                    .count();
        }

        private record ItemStackTypedIngredient(ItemStack stack) implements ITypedIngredient<ItemStack> {
            @Override
            public IIngredientType<ItemStack> getType() {
                return VanillaTypes.ITEM_STACK;
            }

            @Override
            public ItemStack getIngredient() {
                return stack;
            }

            @Override
            public ITypedIngredient<ItemStack> normalize(IIngredientHelper<ItemStack> ingredientHelper) {
                return this;
            }

            @Override
            @SuppressWarnings("unchecked")
            public <V> Optional<V> getIngredient(IIngredientType<V> ingredientType) {
                return ingredientType == VanillaTypes.ITEM_STACK ? Optional.of((V) stack) : Optional.empty();
            }
        }
    }

    private static List<CraftingRecipe> lookupInput(
            DynamicLookupRegistry registry, RecipeManager manager, ItemStack stack) {
        return UnifiedDynamicJeiPlugin.lookup(registry, FocusQuery.inputItem(stack), manager).stream()
                .map(RecipeLookupCompat.CraftingEntry::recipe)
                .toList();
    }

    private static List<CraftingRecipe> lookupOutput(
            DynamicLookupRegistry registry, RecipeManager manager, ItemStack stack) {
        return UnifiedDynamicJeiPlugin.lookup(registry, FocusQuery.outputItem(stack), manager).stream()
                .map(RecipeLookupCompat.CraftingEntry::recipe)
                .toList();
    }

    private static void assertValidIngredients(GameTestHelper helper, CraftingRecipe recipe) {
        boolean anyNonEmpty = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) continue;
            anyNonEmpty = true;
            ItemStack[] items = ingredient.getItems();
            helper.assertTrue(items.length > 0, "JEI conversion slot has bound candidates");
            var seen = new HashSet<Item>();
            for (ItemStack candidate : items) {
                helper.assertFalse(candidate.is(Items.BARRIER), "JEI conversion slot must not contain barrier");
                helper.assertTrue(seen.add(candidate.getItem()), "JEI conversion slot must not duplicate items");
            }
        }
        helper.assertTrue(anyNonEmpty, "JEI conversion recipe must expose real non-empty input slots");
    }
}

package gregtech.compat.jei;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.compat.common.dynamic.families.ManualToolRecipeFamily;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * End-to-end GameTests validating final JEI crafting lookup entries ({@link UnifiedDynamicJeiPlugin.Lookup}
 * when JEI is loaded, and {@link UnifiedDynamicJeiPlugin#lookup}) across both sides of manual tool
 * recipes, covering concrete vanilla/GT ingredients and shared generic ingredients without explosion.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class UnifiedDynamicJeiLookupTests {
    private static final String BATCH = "material_baseline";

    private UnifiedDynamicJeiLookupTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bothSidesInputLookupsExposeExactAndSummaryManualToolRecipesInJei(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        var registry = new DynamicLookupRegistry();
        registry.registerFamily(new ManualToolRecipeFamily());
        registry.registerFamily(new ElectricToolRecipeFamily());

        // Exercise the live UnifiedDynamicJeiPlugin.Lookup entry point (isHandledInput + getRecipesForInput)
        // when JEI is loaded, and fall back to UnifiedDynamicJeiPlugin.lookup when running without JEI.
        Function<ItemStack, List<RecipeLookupCompat.CraftingEntry>> lookupInput = LoaderHooks.isModLoaded("jei")
                ? JeiPluginRunner.inputLookup(helper, registry, manager)
                : stack -> UnifiedDynamicJeiPlugin.lookup(registry, FocusQuery.inputItem(stack), manager);

        var gold = GTMaterialRegistry.get("Gold");
        var iron = GTMaterialRegistry.get("Iron");
        var steel = GTMaterialRegistry.get("Steel");
        var bronze = GTMaterialRegistry.get("Bronze");

        // 1. Gold Flint & Tinder: gold_nugget (exact) + flint (summary)
        var goldNugget = new ItemStack(Items.GOLD_NUGGET);
        var flint = new ItemStack(Items.FLINT);
        var goldNuggetEntries = lookupInput.apply(goldNugget);
        var flintEntries = lookupInput.apply(flint);

        helper.assertTrue(
                hasExactToolEntry(
                        goldNuggetEntries,
                        access,
                        ShapedRecipe.class,
                        GTToolType.FLINT_AND_TINDER,
                        gold,
                        List.of(goldNugget, flint)),
                "JEI gold_nugget U must expose exact craftable gold flint-and-tinder recipe");
        helper.assertTrue(
                flintEntries.size() < 20, "JEI flint U must stay compact, got " + flintEntries.size());
        helper.assertTrue(
                hasSummaryFrame(flintEntries, Items.FLINT, Items.GOLD_NUGGET, GTToolType.FLINT_AND_TINDER, gold),
                "JEI flint U must expose flint-and-tinder summary containing gold_nugget -> gold flint-and-tinder");

        // 2. Iron Flint & Tinder: iron_nugget (exact) + flint (summary)
        var ironNugget = new ItemStack(Items.IRON_NUGGET);
        var ironNuggetEntries = lookupInput.apply(ironNugget);
        helper.assertTrue(
                hasExactToolEntry(
                        ironNuggetEntries,
                        access,
                        ShapedRecipe.class,
                        GTToolType.FLINT_AND_TINDER,
                        iron,
                        List.of(ironNugget, flint)),
                "JEI iron_nugget U must expose exact craftable iron flint-and-tinder recipe");
        helper.assertTrue(
                hasSummaryFrame(flintEntries, Items.FLINT, Items.IRON_NUGGET, GTToolType.FLINT_AND_TINDER, iron),
                "JEI flint U must expose flint-and-tinder summary containing iron_nugget -> iron flint-and-tinder");

        // 3. Steel Crowbar: stick_steel (exact) + blue_dye (summary)
        var steelStick = GTItems.getStack(MaterialPrefix.stick, steel, 1);
        var blueDye = new ItemStack(Items.BLUE_DYE);
        var steelStickEntries = lookupInput.apply(steelStick);
        var blueDyeEntries = lookupInput.apply(blueDye);

        helper.assertTrue(
                hasExactToolEntry(
                        steelStickEntries,
                        access,
                        ShapedRecipe.class,
                        GTToolType.CROWBAR,
                        steel,
                        List.of(steelStick, blueDye)),
                "JEI steel rod U must expose exact craftable steel crowbar recipe");
        helper.assertTrue(
                blueDyeEntries.size() == 1, "JEI blue_dye U must stay compact (1 crowbar summary), got " + blueDyeEntries.size());
        helper.assertTrue(
                hasSummaryFrame(blueDyeEntries, Items.BLUE_DYE, steelStick.getItem(), GTToolType.CROWBAR, steel),
                "JEI blue_dye U must expose crowbar summary containing steel rod -> steel crowbar");

        // 4. Bronze Sword: bronze sword blade (exact) + stick (summary)
        var bronzeBlade = GTItems.getStack(MaterialPrefix.toolHeadSword, bronze, 1);
        var stick = new ItemStack(Items.STICK);
        var bronzeBladeEntries = lookupInput.apply(bronzeBlade);
        var stickEntries = lookupInput.apply(stick);

        helper.assertTrue(
                hasExactToolEntry(
                        bronzeBladeEntries,
                        access,
                        ShapelessRecipe.class,
                        GTToolType.SWORD,
                        bronze,
                        List.of(bronzeBlade, stick)),
                "JEI bronze sword blade U must expose exact craftable bronze sword assembly");
        helper.assertTrue(
                stickEntries.size() < 100, "JEI stick U must stay compact (summaries, not thousands), got " + stickEntries.size());
        helper.assertTrue(
                hasSummaryFrame(stickEntries, Items.STICK, bronzeBlade.getItem(), GTToolType.SWORD, bronze),
                "JEI stick U must expose sword assembly summary containing bronze blade -> bronze sword");

        // 5. Iron Pickaxe Head: both iron_ingot (vanilla unified) and plate_iron (GT form) resolve exact shaped recipe.
        var ironIngot = new ItemStack(Items.IRON_INGOT);
        var ironPlate = GTItems.getStack(MaterialPrefix.plate, iron, 1);
        var ironPickHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxe, iron, 1);
        var ironIngotEntries = lookupInput.apply(ironIngot);
        var ironPlateEntries = lookupInput.apply(ironPlate);

        helper.assertTrue(
                hasExactItemEntry(
                        ironIngotEntries, access, ShapedRecipe.class, ironPickHead.getItem(), List.of(ironIngot, ironPlate)),
                "JEI iron_ingot U must expose exact iron pickaxe head recipe");
        helper.assertTrue(
                hasExactItemEntry(
                        ironPlateEntries, access, ShapedRecipe.class, ironPickHead.getItem(), List.of(ironIngot, ironPlate)),
                "JEI iron plate U must expose exact iron pickaxe head recipe");

        // All DynamicSummaryJeiRecipe rows stay non-craftable so JEI + transfer rejects them cleanly.
        for (var list : List.of(flintEntries, blueDyeEntries, stickEntries)) {
            for (var entry : list) {
                if (entry.recipe() instanceof DynamicSummaryJeiRecipe summary) {
                    helper.assertFalse(
                            summary.canCraftInDimensions(3, 3),
                            "summary JEI recipe must reject crafting transfer: " + entry.id());
                }
            }
        }
        helper.succeed();
    }

    private static boolean hasExactToolEntry(
            List<RecipeLookupCompat.CraftingEntry> entries,
            net.minecraft.core.RegistryAccess access,
            Class<? extends CraftingRecipe> recipeClass,
            GTToolType toolType,
            GTMaterial headMaterial,
            List<ItemStack> requiredInputs) {
        for (var entry : entries) {
            if (!recipeClass.isInstance(entry.recipe())) continue;
            ItemStack out = entry.recipe().getResultItem(access);
            if (!(out.getItem() instanceof GTToolItem tool) || tool.toolType() != toolType) continue;
            if (GTToolHelper.getHead(out) != headMaterial.resolve()) continue;
            if (matchesAllInputs(entry.recipe(), requiredInputs)) return true;
        }
        return false;
    }

    private static boolean hasExactItemEntry(
            List<RecipeLookupCompat.CraftingEntry> entries,
            net.minecraft.core.RegistryAccess access,
            Class<? extends CraftingRecipe> recipeClass,
            Item expectedOutput,
            List<ItemStack> requiredInputs) {
        for (var entry : entries) {
            if (!recipeClass.isInstance(entry.recipe())) continue;
            if (!entry.recipe().getResultItem(access).is(expectedOutput)) continue;
            if (matchesAllInputs(entry.recipe(), requiredInputs)) return true;
        }
        return false;
    }

    private static boolean matchesAllInputs(CraftingRecipe recipe, List<ItemStack> requiredInputs) {
        for (ItemStack required : requiredInputs) {
            boolean matched = false;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (!ingredient.isEmpty() && ingredient.test(required)) {
                    matched = true;
                    break;
                }
            }
            if (!matched) return false;
        }
        return true;
    }

    private static boolean hasSummaryFrame(
            List<RecipeLookupCompat.CraftingEntry> entries,
            Item fixedSlotItem,
            Item cycledInputItem,
            GTToolType expectedToolType,
            GTMaterial expectedHeadMaterial) {
        for (var entry : entries) {
            if (!(entry.recipe() instanceof DynamicSummaryJeiRecipe summary)) continue;
            var spec = summary.spec();
            if (!specHasFixedItem(spec.inputs(), fixedSlotItem)) continue;
            if (!(spec.cycle() instanceof CycleSpec.CorrelatedFrames correlated)) continue;
            for (var frame : correlated.frames()) {
                ItemStack out = frame.output();
                if (!(out.getItem() instanceof GTToolItem tool) || tool.toolType() != expectedToolType) continue;
                if (GTToolHelper.getHead(out) != expectedHeadMaterial.resolve()) continue;
                for (ItemStack input : frame.inputs()) {
                    if (input.is(cycledInputItem)) return true;
                }
            }
        }
        return false;
    }

    private static boolean specHasFixedItem(List<SlotSpec> slots, Item item) {
        for (SlotSpec slot : slots) {
            if (slot instanceof SlotSpec.Exact exact && exact.stack().is(item)) return true;
        }
        return false;
    }

    /** Isolated helper so JEI API types only initialize when JEI is loaded at runtime. */
    private static final class JeiPluginRunner {
        private JeiPluginRunner() {}

        static Function<ItemStack, List<RecipeLookupCompat.CraftingEntry>> inputLookup(
                GameTestHelper helper,
                DynamicLookupRegistry registry,
                net.minecraft.world.item.crafting.RecipeManager manager) {
            var pluginLookup = new UnifiedDynamicJeiPlugin.Lookup(registry, () -> manager);
            return stack -> {
                ITypedIngredient<ItemStack> typed = typedItemStack(stack);
                boolean handled = pluginLookup.isHandledInput(typed);
                List<RecipeLookupCompat.CraftingEntry> entries = pluginLookup.getRecipesForInput(typed);
                helper.assertTrue(
                        handled == !entries.isEmpty(),
                        "JEI isHandledInput must match getRecipesForInput emptiness for " + stack);
                return entries;
            };
        }

        @SuppressWarnings("unchecked")
        private static ITypedIngredient<ItemStack> typedItemStack(ItemStack stack) {
            return (ITypedIngredient<ItemStack>) Proxy.newProxyInstance(
                    ITypedIngredient.class.getClassLoader(),
                    new Class<?>[] {ITypedIngredient.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getType" -> VanillaTypes.ITEM_STACK;
                        case "getIngredient" ->
                            args != null && args.length == 1
                                    ? (VanillaTypes.ITEM_STACK.equals(args[0])
                                            ? Optional.of(stack)
                                            : Optional.empty())
                                    : stack;
                        case "getItemStack" -> Optional.of(stack);
                        case "toString" -> "TypedItemStack[" + stack + "]";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> args != null && args.length == 1 && proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}

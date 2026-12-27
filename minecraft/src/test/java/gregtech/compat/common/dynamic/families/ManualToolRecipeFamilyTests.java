package gregtech.compat.common.dynamic.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.ToolAssemblyCatalog;
import gregtech.content.recipe.ToolCraftingRecipeInjector;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestRecipeCompat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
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
 * Registry-backed checks for {@link ManualToolRecipeFamily}. They need the real GT item and recipe
 * registries, so they run as GameTests rather than plain JUnit tests.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ManualToolRecipeFamilyTests {
    private static final String BATCH = "material_baseline";

    private ManualToolRecipeFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bronzeAxeHeadResolvesExactShapedHeadRows(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var bronze = GTMaterialRegistry.get("Bronze");
        var head = GTItems.getStack(MaterialPrefix.toolHeadAxe, bronze, 1);
        helper.assertFalse(head.isEmpty(), "bronze axe head must be registered");

        var result = new ManualToolRecipeFamily().lookup(FocusQuery.outputItem(head), manager);
        helper.assertTrue(result.replaceStaticSummaries(), "exact head rows replace the static summaries");
        helper.assertFalse(result.specs().isEmpty(), "bronze axe head must resolve a crafting row");
        for (var spec : result.specs()) {
            assertExact(helper, spec);
            helper.assertTrue(spec.shape() instanceof GridShape.Shaped, "heads are shaped rows: " + spec.id());
            helper.assertTrue(spec.output().getItem() == head.getItem(), "row must output the focused head");
            helper.assertTrue(
                    spec.id().getPath().startsWith("/tool_head/axe/"), "head rows keep their atlas id: " + spec.id());
            helper.assertTrue(
                    !spec.hasRemainderSlots() || spec.remainder() != null,
                    "tool catalysts must bind the real recipe's remainder: " + spec.id());
        }
        helper.assertTrue(
                result.specs().stream().anyMatch(spec -> spec.hasRemainderSlots()),
                "the axe head rows use file/hammer catalysts");
        for (var spec : result.specs()) {
            for (var slot : spec.inputs()) {
                if (slot.returnsRemainder()) {
                    helper.assertTrue(
                            slot instanceof SlotSpec.Candidates candidates && candidates.stacks().size() > 1,
                            "crafting-tool catalysts must expand beyond a single display tool: " + spec.id());
                    if (slot instanceof SlotSpec.Candidates candidates) {
                        for (var stack : candidates.stacks()) {
                            if (stack.getItem() instanceof GTToolItem) {
                                helper.assertTrue(
                                        GTToolHelper.isUsable(stack),
                                        "expanded GT tool display stack must carry valid GT.ToolStats: " + stack);
                            }
                        }
                    }
                }
            }
        }
        assertCraftsLikeNative(helper, "bronze axe head", result.specs(), "tool_heads/axe", 2);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bronzeSwordBladeAndSteelAxeHeadResolve(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var family = new ManualToolRecipeFamily();
        for (var entry : List.of(
                new Object[] {MaterialPrefix.toolHeadSword, "Bronze"},
                new Object[] {MaterialPrefix.toolHeadAxe, "Steel"})) {
            var head = GTItems.getStack((MaterialPrefix) entry[0], GTMaterialRegistry.get((String) entry[1]), 1);
            helper.assertFalse(head.isEmpty(), entry[1] + " " + entry[0] + " must be registered");
            var result = family.lookup(FocusQuery.outputItem(head), manager);
            helper.assertFalse(result.specs().isEmpty(), entry[1] + " " + entry[0] + " must resolve");
            for (var spec : result.specs()) assertExact(helper, spec);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bronzeSwordResolvesHeadAndHandleAssembly(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var bronze = GTMaterialRegistry.get("Bronze");
        var sword = GTToolItem.create(GTToolType.SWORD, bronze, GTMaterialRegistry.get("Wood"));
        helper.assertFalse(sword.isEmpty(), "bronze sword must be creatable");

        var result = new ManualToolRecipeFamily().lookup(FocusQuery.outputItem(sword), manager);
        helper.assertTrue(result.replaceStaticSummaries(), "exact tool rows replace the static summaries");
        var assembly = result.specs().stream()
                .filter(spec -> spec.shape() instanceof GridShape.Shapeless)
                .findFirst()
                .orElse(null);
        helper.assertTrue(assembly != null, "bronze sword must resolve its head + handle assembly");
        assertExact(helper, assembly);
        helper.assertTrue(assembly.inputs().size() == 2, "assembly is head + handle");
        helper.assertTrue(assembly.inputs().get(0) instanceof SlotSpec.Exact, "the head is exact");
        helper.assertTrue(
                assembly.inputs().get(1) instanceof SlotSpec.Candidates handles && handles.stacks().size() > 1,
                "the handle slot lists every legal handle");
        helper.assertTrue(
                GTToolHelper.getHead(assembly.output()) == GTToolHelper.getHead(sword),
                "assembly builds the focused head material");
        assertCraftsLikeNative(helper, "bronze sword assembly", List.of(assembly), "tools/sword_assembly", 1);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void oneAndTwoMaterialToolRowsKeepToolRemainders(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var steel = GTMaterialRegistry.get("Steel");
        var wrench = GTToolItem.create(GTToolType.WRENCH, steel, steel);
        helper.assertFalse(wrench.isEmpty(), "steel wrench must be creatable");

        var family = new ManualToolRecipeFamily();
        var result = family.lookup(FocusQuery.outputItem(wrench), manager);
        helper.assertFalse(result.specs().isEmpty(), "steel wrench must resolve a one-piece row");
        for (var spec : result.specs()) assertExact(helper, spec);
        helper.assertTrue(
                result.specs().stream()
                        .anyMatch(spec -> spec.shape() instanceof GridShape.Shaped
                                && spec.hasRemainderSlots()
                                && spec.remainder() != null),
                "the one-piece wrench row binds the real recipe remainder");

        var flint = ToolAssemblyCatalog.build().stream()
                .filter(row -> row.type() == GTToolType.FLINT_AND_TINDER)
                .findFirst()
                .orElse(null);
        helper.assertTrue(flint != null, "flint and tinder rows must exist");
        var flintResult = family.lookup(FocusQuery.outputItem(flint.output()), manager);
        helper.assertFalse(flintResult.specs().isEmpty(), "flint and tinder must resolve");
        for (var spec : flintResult.specs()) assertExact(helper, spec);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void inputFocusResolvesAssembliesAndMaterialRowsButNotGenericCatalysts(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var family = new ManualToolRecipeFamily();
        var bronze = GTMaterialRegistry.get("Bronze");

        var blade = GTItems.getStack(MaterialPrefix.toolHeadSword, bronze, 1);
        var blades = family.lookup(FocusQuery.inputItem(blade), manager);
        helper.assertTrue(blades.replaceStaticSummaries(), "a specific head replaces the summaries");
        helper.assertTrue(
                blades.specs().stream().anyMatch(spec -> spec.shape() instanceof GridShape.Shapeless),
                "a sword blade resolves its head + handle assembly");
        for (var spec : blades.specs()) assertExact(helper, spec);

        var plate = GTItems.getStack(MaterialPrefix.plate, bronze, 1);
        var plates = family.lookup(FocusQuery.inputItem(plate), manager);
        helper.assertFalse(plates.specs().isEmpty(), "bronze plates feed head and tool rows");
        helper.assertTrue(plates.specs().size() < 200, "a material form must not explode: " + plates.specs().size());
        for (var spec : plates.specs()) assertExact(helper, spec);

        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        helper.assertTrue(family.lookup(FocusQuery.inputItem(hammer), manager).isEmpty(), "hammers stay generic");
        var vanillaStick = new ItemStack(Items.STICK);
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(vanillaStick), manager).isEmpty(), "plain sticks stay generic");

        // Vanilla flint (not a MaterialFormItem) must resolve GT flint-and-tinder crafting rows (U lookup).
        var flintUses = family.lookup(FocusQuery.inputItem(new ItemStack(Items.FLINT)), manager);
        helper.assertFalse(flintUses.specs().isEmpty(), "flint U lookup must include GT flint-and-tinder rows");
        helper.assertTrue(
                flintUses.specs().stream().anyMatch(spec -> {
                    var recipe = SyntheticRecipeFactory.create(spec);
                    return recipe != null
                            && spec.inputs().stream().anyMatch(slot -> slot instanceof SlotSpec.Exact e
                                    && e.stack().is(Items.FLINT));
                }),
                "flint U lookup resolves craftable flint-and-tinder rows containing flint");
        for (var spec : flintUses.specs()) assertExact(helper, spec);
        assertCraftsLikeNative(helper, "flint uses", List.of(flintUses.specs().get(0)), "tools/flint_and_tinder", 1);

        helper.assertTrue(
                family.lookup(FocusQuery.inputItems(List.of(plate, blade)), manager).isEmpty(),
                "ingredient-wide focuses stay on the summaries");
        helper.assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), manager).isEmpty(), "empty focus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void staticSummariesAreCompactDisplayOnlyAndFallbackBrowseable(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var specs = new ManualToolRecipeFamily().staticEmiSpecs(manager);
        helper.assertFalse(specs.isEmpty(), "summaries must exist");
        helper.assertTrue(specs.size() < 400, "one summary per pattern, not per material: " + specs.size());

        var ids = new HashSet<ResourceLocation>();
        boolean cycling = false;
        for (var spec : specs) {
            helper.assertTrue(ids.add(spec.id()), "duplicate summary id " + spec.id());
            helper.assertTrue(spec.familyId().equals(ManualToolRecipeFamily.FAMILY_ID), "family id " + spec.id());
            helper.assertTrue(spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY, "display only " + spec.id());
            helper.assertFalse(spec.allowBomTree(), "no BoM tree " + spec.id());
            helper.assertFalse(spec.effectiveSupportsRecipeTree(), "no recipe tree " + spec.id());
            helper.assertTrue(SyntheticRecipeFactory.create(spec) == null, "no backing recipe " + spec.id());
            helper.assertTrue(spec.exposeInOutputIndex(), "summaries stay indexable " + spec.id());
            helper.assertFalse(spec.effectiveIndexOutputs().isEmpty(), "summary outputs " + spec.id());
            if (spec.cycle() instanceof CycleSpec.CorrelatedFrames frames) {
                cycling = true;
                helper.assertTrue(frames.frameCount() > 1, "cycles have frames " + spec.id());
                helper.assertTrue(
                        !spec.indexOutputs().isEmpty() && spec.indexOutputs().size() <= frames.frameCount(),
                        "distinct output items are indexed " + spec.id());
                for (var slot : spec.inputs()) {
                    if (slot instanceof SlotSpec.Cycled cycled) {
                        helper.assertFalse(cycled.indexStacks().isEmpty(), "cycled slots stay indexable");
                    }
                }
            }
        }
        helper.assertTrue(cycling, "at least one summary cycles materials");

        var bronze = GTMaterialRegistry.get("Bronze");
        var axeHead = GTItems.getStack(MaterialPrefix.toolHeadAxe, bronze, 1);
        var bronzePlate = GTItems.getStack(MaterialPrefix.plate, bronze, 1);
        helper.assertTrue(
                specs.stream().anyMatch(spec -> spec.effectiveIndexOutputs().stream()
                        .anyMatch(stack -> stack.getItem() == axeHead.getItem())),
                "fallback mode keeps bronze axe heads browseable");
        helper.assertTrue(
                specs.stream().anyMatch(spec -> spec.inputs().stream()
                        .anyMatch(slot -> slot instanceof SlotSpec.Cycled cycled
                                && cycled.indexStacks().stream()
                                        .anyMatch(stack -> stack.getItem() == bronzePlate.getItem()))),
                "fallback mode keeps bronze plates browseable");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void managedNativeRecipesAreHiddenAndDisabledOrReplacedRecipesAreRespected(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var family = new ManualToolRecipeFamily();
        int hidden = 0;
        for (var raw : ToolCraftingRecipeInjector.registeredIds()) {
            var id = ResourceLocation.parse(raw);
            boolean managed = id.getPath().startsWith("tools/") || id.getPath().startsWith("tool_heads/");
            helper.assertTrue(family.hidesNativeRecipe(id, manager) == managed, "native recipe visibility of " + id);
            if (managed) hidden++;
        }
        helper.assertTrue(hidden > 0, "tool recipes must be registered");
        helper.assertFalse(family.hidesNativeRecipe(Mc.gregtechId("electric_tools/modular_assembly"), manager), "electric");
        helper.assertFalse(family.hidesNativeRecipe(ResourceLocation.parse("minecraft:stick"), manager), "vanilla");

        // An empty RecipeManager simulates disabling gt6ce:tools/sword_assembly (or replacing it
        // with a non-GT recipe): the family must neither hide nor emit sword assembly rows.
        var emptyManager = new net.minecraft.world.item.crafting.RecipeManager(
                //? if >=1.21.1 {
                /*level.registryAccess()
                *///?}
                );
        var swordAssemblyId = Mc.gregtechId("tools/sword_assembly");
        helper.assertFalse(
                family.hidesNativeRecipe(swordAssemblyId, emptyManager),
                "disabled native recipe must not be hidden");
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager).isEmpty(),
                "disabled native tool recipes must not appear in static summaries");
        var bronzeSword =
                GTToolItem.create(GTToolType.SWORD, GTMaterialRegistry.get("Bronze"), GTMaterialRegistry.get("Wood"));
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(bronzeSword), emptyManager).isEmpty(),
                "disabled native tool recipes must not resolve in dynamic lookups");

        // Replacing gt6ce:tools/axe_assembly with a non-GT recipe of the exact same ID (datapack
        // override) must neither hide the replacement recipe nor emit stale axe assembly rows.
        var axeAssemblyId = Mc.gregtechId("tools/axe_assembly");
        var replacementIngredients = net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();
        replacementIngredients.add(net.minecraft.world.item.crafting.Ingredient.of(Items.STICK));
        var replacementRecipe = RecipeLookupCompat.shapeless(
                axeAssemblyId,
                "datapack.override",
                net.minecraft.world.item.crafting.CraftingBookCategory.MISC,
                new ItemStack(Items.IRON_AXE),
                replacementIngredients);
        var overrideManager = new net.minecraft.world.item.crafting.RecipeManager(
                //? if >=1.21.1 {
                /*level.registryAccess()
                *///?}
                );
        //? if >=1.21.1 {
        /*overrideManager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(
                axeAssemblyId, replacementRecipe)));
        *///?} else {
        overrideManager.replaceRecipes(List.of(replacementRecipe));
        //?}
        helper.assertFalse(
                family.hidesNativeRecipe(axeAssemblyId, overrideManager),
                "datapack recipe replacing gt6ce:tools/axe_assembly must not be hidden");
        helper.assertTrue(
                family.staticEmiSpecs(overrideManager).isEmpty(),
                "datapack-replaced axe_assembly must not generate stale summary rows");
        var bronzeAxe =
                GTToolItem.create(GTToolType.AXE, GTMaterialRegistry.get("Bronze"), GTMaterialRegistry.get("Wood"));
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(bronzeAxe), overrideManager).isEmpty(),
                "datapack-replaced axe_assembly must not generate stale dynamic rows");

        // Cache invalidation works even when RecipeManager identity stays unchanged (client /reload).
        var beforeInvalidate = family.lookup(FocusQuery.outputItem(bronzeSword), manager);
        helper.assertFalse(beforeInvalidate.isEmpty(), "live manager resolves bronze sword");
        family.invalidateCache();
        var afterInvalidate = family.lookup(FocusQuery.outputItem(bronzeSword), manager);
        helper.assertTrue(
                beforeInvalidate.specs().size() == afterInvalidate.specs().size(), "post-invalidate lookup");
        helper.succeed();
    }

    private static void assertExact(GameTestHelper helper, CraftingDisplaySpec spec) {
        helper.assertTrue(
                spec.familyId().equals(ManualToolRecipeFamily.FAMILY_ID), "family id of " + spec.id());
        helper.assertTrue(
                spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN, "full transfer " + spec.id());
        helper.assertFalse(spec.allowBomTree(), "manual tools never enter the BoM tree " + spec.id());
        helper.assertFalse(spec.effectiveSupportsRecipeTree(), "no recipe tree " + spec.id());
        helper.assertTrue(spec.cycle() == null, "exact rows do not cycle " + spec.id());
        helper.assertTrue(
                spec.inputs().stream().noneMatch(slot -> slot instanceof SlotSpec.Cycled), "no cycled slots");
        CraftingRecipe recipe = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(recipe != null, "synthetic recipe must build for " + spec.id());
        helper.assertFalse(recipe.getIngredients().isEmpty(), "synthetic recipe needs ingredients: " + spec.id());
        helper.assertTrue(
                spec.shape() instanceof GridShape.Shaped ? recipe instanceof ShapedRecipe : recipe instanceof ShapelessRecipe,
                "synthetic recipe kind of " + spec.id());
    }

    /**
     * Places each spec's first candidate per slot into a grid and checks that one of the registered
     * native recipes under {@code nativePath} (and its {@code _N} siblings) crafts the spec's output.
     */
    private static void assertCraftsLikeNative(
            GameTestHelper helper, String label, List<CraftingDisplaySpec> specs, String nativePath, int siblings) {
        var level = helper.getLevel();
        var natives = new ArrayList<CraftingRecipe>();
        for (int i = 0; i < siblings; i++) {
            var registered = RecipeLookupCompat.byKey(
                    level.getRecipeManager(), Mc.gregtechId(i == 0 || nativePath.endsWith("_assembly")
                            ? nativePath
                            : nativePath + "_" + i));
            if (registered instanceof CraftingRecipe recipe) natives.add(recipe);
        }
        helper.assertFalse(natives.isEmpty(), "native recipe " + nativePath + " must be registered");
        for (var spec : specs) {
            var grid = new ArrayList<ItemStack>(Collections.nCopies(9, ItemStack.EMPTY));
            for (int slot = 0; slot < spec.inputs().size(); slot++) grid.set(slot, firstStack(spec.inputs().get(slot)));
            boolean crafted = natives.stream()
                    .anyMatch(recipe -> TestRecipeCompat.matches(recipe, 3, 3, grid, level)
                            && ItemStack.isSameItem(
                                    spec.output(), TestRecipeCompat.assemble(recipe, 3, 3, grid, level.registryAccess())));
            helper.assertTrue(crafted, label + ": native recipes must craft the displayed row " + spec.id());
        }
    }

    private static ItemStack firstStack(SlotSpec slot) {
        if (slot instanceof SlotSpec.Exact exact) return exact.stack().copy();
        if (slot instanceof SlotSpec.Candidates candidates) return candidates.stacks().get(0).copy();
        if (slot instanceof SlotSpec.Tag tag) return tag.previewStacks().get(0).copy();
        return ItemStack.EMPTY;
    }
}

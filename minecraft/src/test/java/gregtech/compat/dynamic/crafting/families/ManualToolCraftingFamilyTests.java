package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.MaterialAtlasTestFixtures;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.ToolCraftingRecipeInjector;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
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
 * Registry-backed checks for {@link ManualToolCraftingFamily}. They need the real GT item and recipe
 * registries, so they run as GameTests rather than plain JUnit tests.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ManualToolCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private ManualToolCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bronzeAxeHeadResolvesExactShapedHeadRows(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var bronze = GTMaterialRegistry.get("Bronze");
        var head = GTItems.getStack(MaterialPrefix.toolHeadAxe, bronze, 1);
        helper.assertFalse(head.isEmpty(), "bronze axe head must be registered");

        var result = new ManualToolCraftingFamily().lookup(FocusQuery.outputItem(head), manager);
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

        // Additional head materials/forms (Bronze sword blade, Steel axe head) resolve cleanly too.
        var family = new ManualToolCraftingFamily();
        for (var entry : List.of(
                new Object[] {MaterialPrefix.toolHeadSword, "Bronze"},
                new Object[] {MaterialPrefix.toolHeadAxe, "Steel"})) {
            var extraHead = GTItems.getStack((MaterialPrefix) entry[0], GTMaterialRegistry.get((String) entry[1]), 1);
            helper.assertFalse(extraHead.isEmpty(), entry[1] + " " + entry[0] + " must be registered");
            var extraResult = family.lookup(FocusQuery.outputItem(extraHead), manager);
            helper.assertFalse(extraResult.specs().isEmpty(), entry[1] + " " + entry[0] + " must resolve");
            for (var spec : extraResult.specs()) assertExact(helper, spec);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void bronzeSwordResolvesHeadAndHandleAssembly(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var bronze = GTMaterialRegistry.get("Bronze");
        var sword = GTToolItem.create(GTToolType.SWORD, bronze, GTMaterialRegistry.get("Wood"));
        helper.assertFalse(sword.isEmpty(), "bronze sword must be creatable");

        var result = new ManualToolCraftingFamily().lookup(FocusQuery.outputItem(sword), manager);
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

        var family = new ManualToolCraftingFamily();
        var result = family.lookup(FocusQuery.outputItem(wrench), manager);
        helper.assertFalse(result.specs().isEmpty(), "steel wrench must resolve a one-piece row");
        for (var spec : result.specs()) assertExact(helper, spec);
        helper.assertTrue(
                result.specs().stream()
                        .anyMatch(spec -> spec.shape() instanceof GridShape.Shaped
                                && spec.hasRemainderSlots()
                                && spec.remainder() != null),
                "the one-piece wrench row binds the real recipe remainder");

        var iron = GTMaterialRegistry.get("Iron");
        var flint = MaterialAtlasTestFixtures.sharedCatalog().stream()
                .filter(row -> row.type() == GTToolType.FLINT_AND_TINDER
                        && GTToolHelper.getHead(row.output()) == iron)
                .findFirst()
                .orElse(null);
        helper.assertTrue(flint != null, "flint and tinder rows must exist");
        var flintResult = family.lookup(FocusQuery.outputItem(flint.output()), manager);
        helper.assertFalse(flintResult.specs().isEmpty(), "flint and tinder must resolve");
        for (var spec : flintResult.specs()) assertExact(helper, spec);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void inputFocusResolvesExactRowsAndCompactSummaries(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var family = new ManualToolCraftingFamily();
        // Seed the input index from the shared catalog snapshot instead of rebuilding ToolAssemblyCatalog.
        family.staticEmiSpecs(manager, MaterialAtlasTestFixtures.sharedCatalog());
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
        var hammerUses = family.lookup(FocusQuery.inputItem(hammer), manager);
        helper.assertFalse(hammerUses.isEmpty(), "hammer catalyst U lookup resolves compact summaries");
        helper.assertTrue(
                hammerUses.specs().size() < 100, "hammer catalyst stays compact: " + hammerUses.specs().size());
        for (var spec : hammerUses.specs()) {
            helper.assertTrue(
                    spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY,
                    "hammer catalyst summaries stay display-only: " + spec.id());
            helper.assertTrue(
                    spec.inputs().stream()
                            .anyMatch(slot -> slot instanceof SlotSpec.Exact e && e.stack().is(hammer.getItem())),
                    "focused hammer catalyst slot is pinned to Exact: " + spec.id());
        }

        // Subsequent lookup on a damaged Bronze hammer must bypass Steel's cache entry and pin Bronze at full durability.
        var bronzeHammer = GTToolItem.create(GTToolType.HARD_HAMMER, bronze, GTMaterialRegistry.get("Wood"));
        helper.assertFalse(bronzeHammer.isEmpty(), "bronze hammer must be creatable");
        bronzeHammer.setDamageValue(Math.min(100, Math.max(1, bronzeHammer.getMaxDamage() - 1)));
        var bronzeHammerUses = family.lookup(FocusQuery.inputItem(bronzeHammer), manager);
        helper.assertTrue(
                bronzeHammerUses.replaceStaticSummaries()
                        && bronzeHammerUses.specs().size() == hammerUses.specs().size(),
                "bronze hammer U resolves the same compact summaries and replaces static steel summaries");
        for (var spec : bronzeHammerUses.specs()) {
            helper.assertTrue(
                    spec.inputs().stream()
                            .anyMatch(slot -> slot instanceof SlotSpec.Exact e
                                    && e.stack().is(bronzeHammer.getItem())
                                    && GTToolHelper.getHead(e.stack()) == bronze
                                    && e.stack().getDamageValue() == 0),
                    "bronze hammer U pins focused Bronze material with reset damage: " + spec.id());
        }

        var copperFile = GTToolItem.create(
                GTToolType.FILE, GTMaterialRegistry.get("Copper"), GTMaterialRegistry.get("Wood"));
        helper.assertFalse(copperFile.isEmpty(), "copper file must be creatable");
        var copperFileUses = family.lookup(FocusQuery.inputItem(copperFile), manager);
        helper.assertTrue(
                copperFileUses.replaceStaticSummaries() && !copperFileUses.isEmpty(),
                "copper file U resolves compact summaries and replaces static steel summaries");
        for (var spec : copperFileUses.specs()) {
            helper.assertTrue(
                    spec.inputs().stream()
                            .anyMatch(slot -> slot instanceof SlotSpec.Exact e
                                    && e.stack().is(copperFile.getItem())
                                    && GTToolHelper.getHead(e.stack()) == GTMaterialRegistry.get("Copper")
                                    && e.stack().getDamageValue() == 0),
                    "copper file U pins focused Copper material: " + spec.id());
        }

        // Empty electric tool chassis must never match manual tool catalyst slots.
        var emptyElectricScrewdriver = ElectricToolAssembly.SCREWDRIVER.canonicalEmptyChassis();
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(emptyElectricScrewdriver), manager).isEmpty(),
                "empty electric tool chassis must not resolve manual tool catalyst uses");

        // Shared generic inputs (stick, blue dye) resolve compact summaries with the focused slot pinned.
        var vanillaStick = new ItemStack(Items.STICK);
        var stickUses = family.lookup(FocusQuery.inputItem(vanillaStick), manager);
        helper.assertFalse(stickUses.isEmpty(), "stick U lookup must include tool assembly summaries");
        helper.assertTrue(stickUses.specs().size() < 100, "stick uses stay compact: " + stickUses.specs().size());
        var swordStickSummary = stickUses.specs().stream()
                .filter(spec -> spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && spec.id().getPath().equals("/tool_summary/sword/assembly/0"))
                .findFirst()
                .orElse(null);
        helper.assertTrue(swordStickSummary != null, "stick U lookup includes sword assembly summary");
        helper.assertTrue(
                swordStickSummary.inputs().stream()
                        .anyMatch(slot -> slot instanceof SlotSpec.Exact e && e.stack().is(Items.STICK)),
                "stick U lookup pins the handle slot to Exact(stick) instead of cycling other rods");

        var blueDyeUses = family.lookup(FocusQuery.inputItem(new ItemStack(Items.BLUE_DYE)), manager);
        helper.assertTrue(blueDyeUses.specs().size() == 1, "blue dye resolves the single crowbar summary");
        var crowbarDyeSpec = blueDyeUses.specs().get(0);
        helper.assertTrue(
                crowbarDyeSpec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                        && crowbarDyeSpec.id().getPath().equals("/tool_summary/crowbar/shaped/0"),
                "blue dye U lookup resolves display-only crowbar summary");
        helper.assertTrue(
                crowbarDyeSpec.inputs().stream()
                                .filter(slot -> slot instanceof SlotSpec.Exact e && e.stack().is(Items.BLUE_DYE))
                                .count()
                        == 4,
                "blue dye U lookup pins all 4 crowbar dye slots to Exact(blue_dye)");

        // Unified vanilla concrete material items resolve exact craftable rows.
        var goldNuggetUses = family.lookup(FocusQuery.inputItem(new ItemStack(Items.GOLD_NUGGET)), manager);
        helper.assertTrue(goldNuggetUses.replaceStaticSummaries(), "gold nugget replaces summaries with exact row");
        helper.assertTrue(
                goldNuggetUses.specs().stream()
                        .anyMatch(spec -> spec.id().getPath().startsWith("/tool_assembly/flint_and_tinder/")),
                "gold nugget U lookup resolves exact gold flint-and-tinder row");
        for (var spec : goldNuggetUses.specs()) assertExact(helper, spec);
        assertCraftsLikeNative(helper, "gold nugget flint and tinder", goldNuggetUses.specs(), "tools/flint_and_tinder", 1);

        var ironIngotUses = family.lookup(FocusQuery.inputItem(new ItemStack(Items.IRON_INGOT)), manager);
        helper.assertFalse(ironIngotUses.isEmpty(), "iron ingot U lookup resolves exact iron tool/head rows");
        for (var spec : ironIngotUses.specs()) assertExact(helper, spec);

        // Vanilla flint resolves exact early flint tools plus compact flint-and-tinder and gun summaries.
        var flintUses = family.lookup(FocusQuery.inputItem(new ItemStack(Items.FLINT)), manager);
        helper.assertFalse(flintUses.isEmpty(), "flint U lookup must resolve flint tools and summaries");
        helper.assertTrue(flintUses.specs().size() < 20, "flint uses stay compact: " + flintUses.specs().size());
        helper.assertTrue(
                flintUses.specs().stream()
                        .anyMatch(spec -> spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                                && spec.id().getPath().equals("/tool_summary/flint_and_tinder/shaped/0")),
                "flint U lookup includes aggregated flint-and-tinder summary");
        helper.assertTrue(
                flintUses.specs().stream()
                        .anyMatch(spec -> spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                                && SyntheticRecipeFactory.create(spec) != null),
                "flint U lookup includes exact early flint tool rows");

        helper.assertTrue(
                family.lookup(FocusQuery.inputItems(List.of(plate, blade)), manager).isEmpty(),
                "ingredient-wide focuses stay on the summaries");
        helper.assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), manager).isEmpty(), "empty focus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void staticSummariesAreCompactDisplayOnlyAndFallbackBrowseable(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var specs = new ManualToolCraftingFamily().staticEmiSpecs(manager, MaterialAtlasTestFixtures.sharedCatalog());
        helper.assertFalse(specs.isEmpty(), "summaries must exist");
        helper.assertTrue(specs.size() < 400, "one summary per pattern, not per material: " + specs.size());

        var ids = new HashSet<ResourceLocation>();
        boolean cycling = false;
        for (var spec : specs) {
            helper.assertTrue(ids.add(spec.id()), "duplicate summary id " + spec.id());
            helper.assertTrue(spec.familyId().equals(ManualToolCraftingFamily.FAMILY_ID), "family id " + spec.id());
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
        var family = new ManualToolCraftingFamily();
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

        var sharedCatalog = MaterialAtlasTestFixtures.sharedCatalog();
        // An empty RecipeManager simulates disabling gt6ce:tools/sword_assembly (or replacing it
        // with a non-GT recipe): the family must neither hide nor emit sword assembly rows.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(level.registryAccess());
        var swordAssemblyId = Mc.gregtechId("tools/sword_assembly");
        helper.assertFalse(
                family.hidesNativeRecipe(swordAssemblyId, emptyManager),
                "disabled native recipe must not be hidden");
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager, sharedCatalog).isEmpty(),
                "disabled native tool recipes must not appear in static summaries");
        var bronzeSword =
                GTToolItem.create(GTToolType.SWORD, GTMaterialRegistry.get("Bronze"), GTMaterialRegistry.get("Wood"));
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(bronzeSword), emptyManager).isEmpty(),
                "disabled native tool recipes must not resolve in dynamic lookups");
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(new ItemStack(Items.GOLD_NUGGET)), emptyManager).isEmpty(),
                "disabled native tool recipes must not resolve in dynamic input lookups");
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(new ItemStack(Items.BLUE_DYE)), emptyManager).isEmpty(),
                "disabled native tool recipes must not resolve summary input lookups");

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
        var overrideManager = CraftingRecipeCompat.newScratchRecipeManager(level.registryAccess());
        RecipeLookupCompat.replaceUnique(
                overrideManager, List.of(RecipeLookupCompat.entry(axeAssemblyId, replacementRecipe)));
        helper.assertFalse(
                family.hidesNativeRecipe(axeAssemblyId, overrideManager),
                "datapack recipe replacing gt6ce:tools/axe_assembly must not be hidden");
        helper.assertTrue(
                family.staticEmiSpecs(overrideManager, sharedCatalog).isEmpty(),
                "datapack-replaced axe_assembly must not generate stale summary rows");
        var bronzeAxe =
                GTToolItem.create(GTToolType.AXE, GTMaterialRegistry.get("Bronze"), GTMaterialRegistry.get("Wood"));
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(bronzeAxe), overrideManager).isEmpty(),
                "datapack-replaced axe_assembly must not generate stale dynamic rows");

        // Cache invalidation works even when RecipeManager identity stays unchanged (client /reload).
        family.staticEmiSpecs(manager, sharedCatalog);
        var beforeInvalidate = family.lookup(FocusQuery.outputItem(bronzeSword), manager);
        var beforeInputInvalidate = family.lookup(FocusQuery.inputItem(new ItemStack(Items.GOLD_NUGGET)), manager);
        helper.assertFalse(beforeInvalidate.isEmpty(), "live manager resolves bronze sword");
        helper.assertFalse(beforeInputInvalidate.isEmpty(), "live manager resolves gold nugget input");
        // Seed a stale index so a no-op invalidateCache() cannot satisfy the assertion.
        family.staticEmiSpecs(manager, List.of());
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(new ItemStack(Items.GOLD_NUGGET)), manager).isEmpty(),
                "the empty catalog has no nugget recipes");
        family.invalidateCache();
        var afterInputInvalidate = family.lookup(FocusQuery.inputItem(new ItemStack(Items.GOLD_NUGGET)), manager);
        var afterInvalidate = family.lookup(FocusQuery.outputItem(bronzeSword), manager);
        helper.assertTrue(
                beforeInvalidate.specs().size() == afterInvalidate.specs().size(), "post-invalidate lookup");
        helper.assertTrue(
                beforeInputInvalidate.specs().stream().map(CraftingDisplaySpec::id).toList()
                        .equals(afterInputInvalidate.specs().stream().map(CraftingDisplaySpec::id).toList()),
                "input lookup rebuilds the same gold nugget recipes without an EMI reload");
        helper.succeed();
    }

    private static void assertExact(GameTestHelper helper, CraftingDisplaySpec spec) {
        helper.assertTrue(
                spec.familyId().equals(ManualToolCraftingFamily.FAMILY_ID), "family id of " + spec.id());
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

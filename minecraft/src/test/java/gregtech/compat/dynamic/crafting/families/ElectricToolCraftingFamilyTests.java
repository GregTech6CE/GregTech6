package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.GridShape;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.MaterialItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestRecipeCompat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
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
 * Registry-backed checks for {@link ElectricToolCraftingFamily}. They need the real GT item and recipe
 * registries, so they run as GameTests rather than plain JUnit tests.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ElectricToolCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private ElectricToolCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void assembledToolResolvesExactModularAndDirectRows(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var assembly = ElectricToolAssembly.MINING_DRILL;
        var steel = Materials.Steel;
        helper.assertTrue(assembly.supportsMaterial(steel), "steel must be a valid drill material");
        var tool = assembly.item().assembled(steel, assembly.defaultBattery(), 0L);

        var result = new ElectricToolCraftingFamily().lookup(FocusQuery.outputItem(tool), manager);
        helper.assertTrue(result.replaceStaticSummaries(), "exact rows replace the static summaries");
        helper.assertTrue(result.specs().size() == 2, "one modular and one direct row: " + result.specs().size());

        var modular = find(result.specs(), assembly.modularDisplayRecipeId(steel));
        var direct = find(result.specs(), assembly.directDisplayRecipeId(steel));
        helper.assertTrue(modular != null && direct != null, "rows keep the display recipe ids");
        for (var spec : result.specs()) assertExact(helper, spec);
        helper.assertTrue(modular.shape() instanceof GridShape.Shapeless, "modular assembly is shapeless");
        helper.assertTrue(
                direct.shape() instanceof GridShape.Shaped shaped
                        && shaped.forceFullGrid()
                        && direct.inputs().size() == 9,
                "direct assembly is a pinned 3x3 grid");
        helper.assertTrue(
                SyntheticRecipeFactory.create(modular) instanceof ShapelessRecipe, "modular backing is shapeless");
        helper.assertTrue(
                SyntheticRecipeFactory.create(direct) instanceof ShapedRecipe shapedRecipe
                        && shapedRecipe.getWidth() == 3
                        && shapedRecipe.getHeight() == 3,
                "direct backing keeps the full 3x3 grid");
        helper.assertTrue(
                direct.hasRemainderSlots() && direct.remainder() != null,
                "direct assembly binds the real recipe's tool remainders");
        helper.assertTrue(modular.remainder() == null && !modular.hasRemainderSlots(), "modular has no remainders");

        // The displayed rows must be what the real recipes craft.
        var modularGrid = grid(modular);
        var realModular = RecipeLookupCompat.byKey(manager, ElectricToolAssembly.MODULAR_RECIPE_ID);
        helper.assertTrue(
                realModular instanceof CraftingRecipe recipe
                        && TestRecipeCompat.matches(recipe, 3, 3, modularGrid, level)
                        && assembly.item().headMaterial(TestRecipeCompat.assemble(
                                        recipe, 3, 3, modularGrid, level.registryAccess()))
                                == steel,
                "the real modular recipe crafts the displayed row");
        var directGrid = grid(direct);
        var realDirect = RecipeLookupCompat.byKey(manager, ElectricToolAssembly.DIRECT_RECIPE_ID);
        helper.assertTrue(
                realDirect instanceof CraftingRecipe recipe
                        && TestRecipeCompat.matches(recipe, 3, 3, directGrid, level)
                        && assembly.item().headMaterial(TestRecipeCompat.assemble(
                                        recipe, 3, 3, directGrid, level.registryAccess()))
                                == steel,
                "the real direct recipe crafts the displayed row");

        // Concrete output focused with a non-default battery narrows the battery slot to that battery.
        var lvLiCo = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        var bronzeBuzzsawLiCo = ElectricToolAssembly.BUZZSAW.item().assembled(Materials.Bronze, lvLiCo, 0L);
        var liCoOut = new ElectricToolCraftingFamily().lookup(FocusQuery.outputItem(bronzeBuzzsawLiCo), manager);
        helper.assertTrue(liCoOut.specs().size() == 2, "non-default LiCo buzzsaw resolves 2 exact rows");
        var defaultLvBatteryStack = new ItemStack(ElectricToolAssembly.BUZZSAW.defaultBattery());
        var liCoBatteryStack = new ItemStack(lvLiCo);
        for (var spec : liCoOut.specs()) {
            assertExact(helper, spec);
            var recipe = SyntheticRecipeFactory.create(spec);
            var out = RecipeLookupCompat.resultItem(recipe, level.registryAccess());
            helper.assertTrue(
                    ItemStack.matches(out, spec.output())
                            && out.getItem() instanceof ElectricToolItem outElectric
                            && outElectric.batteryItem(out) == lvLiCo
                            && outElectric.getEnergyCapacity(out, GregTechTags.Energy.EU) == lvLiCo.spec().capacity(),
                    "focused non-default battery preserves battery item and capacity: " + spec.id());
            helper.assertTrue(
                    recipe.getIngredients().stream()
                            .anyMatch(ing -> ing.test(liCoBatteryStack) && !ing.test(defaultLvBatteryStack)),
                    "focused non-default battery narrows battery ingredient: " + spec.id());
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void specificHeadMaterialResolvesExactRowsForEveryMatchingTool(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var assembly = ElectricToolAssembly.MINING_DRILL;
        var steel = Materials.Steel;
        var head = GTItems.getStack(assembly.inputHeadPrefix(), steel, 1);
        helper.assertFalse(head.isEmpty(), "steel drill head must be registered");

        var result = new ElectricToolCraftingFamily().lookup(FocusQuery.inputItem(head), manager);
        helper.assertTrue(result.replaceStaticSummaries(), "a specific head replaces the summaries");
        helper.assertTrue(find(result.specs(), assembly.modularDisplayRecipeId(steel)) != null, "modular row");
        helper.assertTrue(find(result.specs(), assembly.directDisplayRecipeId(steel)) != null, "direct row");
        for (var spec : result.specs()) {
            assertExact(helper, spec);
            helper.assertTrue(
                    spec.output().getItem() instanceof gregtech.content.item.ElectricToolItem electric
                            && electric.headMaterial(spec.output()) == steel,
                    "rows build steel tools: " + spec.id());
        }
        var modular = find(result.specs(), assembly.modularDisplayRecipeId(steel));
        var batteries = assembly.compatibleBatteries();
        helper.assertTrue(
                batteries.size() < 2 || modular.inputs().get(modular.inputs().size() - 1) instanceof SlotSpec.Candidates,
                "an unfocused battery lists every compatible battery");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void componentsResolveLockstepSummaries(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var family = new ElectricToolCraftingFamily();
        var assembly = ElectricToolAssembly.MINING_DRILL;

        var chassis = family.lookup(FocusQuery.inputItem(assembly.canonicalEmptyChassis()), manager);
        helper.assertFalse(chassis.replaceStaticSummaries(), "chassis only adds summaries");
        int targets = ElectricToolAssembly.headTargetsFor(assembly.chassisCarrierItem()).size();
        helper.assertTrue(chassis.specs().size() == targets, "one summary per target tool: " + chassis.specs().size());
        for (var spec : chassis.specs()) assertSummary(helper, spec);

        // Non-canonical headless power-unit chassis (e.g. legacy empty chainsaw) resolves the same modular targets.
        var bareChainsawUses =
                family.lookup(FocusQuery.inputItem(GTElectricItems.ELECTRIC_CHAINSAW.get().emptyChassis()), manager);
        helper.assertTrue(
                bareChainsawUses.specs().size() == targets,
                "headless non-canonical chainsaw resolves one modular summary per target: "
                        + bareChainsawUses.specs().size());
        for (var spec : bareChainsawUses.specs()) {
            assertSummary(helper, spec);
            helper.assertTrue(spec.shape() instanceof GridShape.Shapeless, "headless chainsaw uses modular shapeless");
        }

        var expected = new HashSet<ElectricToolItem>();
        for (var target : ElectricToolAssembly.values()) {
            if (target.definition().tier() == 1 && !target.validMaterials().isEmpty()) expected.add(target.item());
        }
        helper.assertFalse(expected.isEmpty(), "LV tools must be registered");
        var liCo = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        for (var battery : List.of(liCo, assembly.defaultBattery())) {
            var batteries = family.lookup(FocusQuery.inputItem(new ItemStack(battery)), manager);
            helper.assertTrue(batteries.replaceStaticSummaries(), "a specific battery narrows the summaries");
            var modular = new HashSet<ElectricToolItem>();
            var direct = new HashSet<ElectricToolItem>();
            for (var spec : batteries.specs()) {
                assertSummary(helper, spec, true);
                helper.assertTrue(
                        spec.indexOutputs().isEmpty(),
                        "dynamic battery-focused summary must not pack 100+ index outputs into getOutputs(): " + spec.id());
                helper.assertTrue(
                        spec.inputs().stream()
                                .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                                        && exact.stack().getItem() == battery),
                        "focused battery uses an exact static slot without cycling badge: " + spec.id());
                var tool = (ElectricToolItem) spec.output().getItem();
                var path = spec.shape() instanceof GridShape.Shapeless ? modular : direct;
                helper.assertTrue(path.add(tool), "duplicate battery-focused path: " + spec.id());
                var frames = (CycleSpec.CorrelatedFrames) spec.cycle();
                for (var frame : frames.frames()) {
                    helper.assertTrue(
                            frame.inputAt(1).getItem() == battery
                                    && frame.output().is(tool)
                                    && tool.batteryItem(frame.output()) == battery,
                            "input and output must preserve the focused battery in " + spec.id());
                }
            }
            helper.assertTrue(modular.equals(expected), "missing modular paths for " + battery + " on LV tools");
            helper.assertTrue(direct.equals(expected), "missing direct paths for " + battery + " on LV tools");
        }

        ItemStack fixed = ItemStack.EMPTY;
        for (String row : assembly.rows()) {
            for (char symbol : row.toCharArray()) {
                if (!fixed.isEmpty() || symbol == ' ' || "ASV".indexOf(symbol) >= 0) continue;
                var items = assembly.fixedDisplayIngredient(symbol).getItems();
                if (items.length > 0) fixed = items[0].copy();
            }
        }
        helper.assertFalse(fixed.isEmpty(), "the drill has a fixed direct-assembly part");
        var parts = family.lookup(FocusQuery.inputItem(fixed), manager);
        helper.assertFalse(parts.specs().isEmpty(), "fixed parts resolve the direct summary");
        helper.assertTrue(
                find(parts.specs(), Mc.gregtechId("/" + assembly.directSummaryRecipeId().getPath())) != null,
                "the direct summary keeps the static id");
        for (var spec : parts.specs()) assertSummary(helper, spec);

        // Focusing a crafting-tool catalyst (e.g. hard hammer) pins the tool slot on direct summaries
        // to an Exact usable stack instead of cycling tokens/pocket tools.
        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var hammerUses = family.lookup(FocusQuery.inputItem(hammer), manager);
        helper.assertFalse(hammerUses.isEmpty(), "hard hammer resolves electric direct summaries that require it");
        helper.assertTrue(hammerUses.replaceStaticSummaries(), "pinned tool slot replaces unpinned static summaries");
        for (var spec : hammerUses.specs()) {
            assertSummary(helper, spec);
            helper.assertTrue(
                    spec.inputs().stream()
                            .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                                    && exact.stack().is(hammer.getItem())
                                    && GTToolHelper.isUsable(exact.stack())),
                    "focused hard hammer slot must be pinned to an Exact usable stack: " + spec.id());
        }

        helper.assertTrue(
                family.lookup(FocusQuery.inputItems(List.of(fixed, new ItemStack(assembly.defaultBattery()))), manager)
                        .isEmpty(),
                "ingredient-wide focuses stay on the summaries");
        helper.assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), manager).isEmpty(), "empty focus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void staticSummariesAreTwoLockstepSpecsPerTool(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var specs = new ElectricToolCraftingFamily().staticEmiSpecs(manager);
        helper.assertTrue(specs.size() <= 2 * ElectricToolAssembly.values().length, "at most two per tool");

        var ids = new HashSet<ResourceLocation>();
        for (var spec : specs) {
            helper.assertTrue(ids.add(spec.id()), "duplicate summary id " + spec.id());
            assertSummary(helper, spec);
            helper.assertTrue(
                    spec.indexOutputs().size() == 2,
                    "static electric summary indexes only unpowered + powered representative subtypes: " + spec.id());
            var frames = (CycleSpec.CorrelatedFrames) spec.cycle();
            var electric = (gregtech.content.item.ElectricToolItem) spec.output().getItem();
            for (var frame : frames.frames()) {
                helper.assertTrue(
                        electric.batteryItem(frame.output()) == frame.inputAt(1).getItem(),
                        "output battery follows the battery column in " + spec.id());
                helper.assertTrue(
                        electric.headMaterial(frame.output()).resolve()
                                == MaterialItem.getMaterial(frame.inputAt(0)).resolve(),
                        "output head follows the head column in " + spec.id());
            }
        }
        for (var assembly : ElectricToolAssembly.values()) {
            if (assembly.compatibleBatteries().isEmpty() || assembly.validMaterials().isEmpty()) continue;
            var modularId = Mc.gregtechId("/" + assembly.modularSummaryRecipeId().getPath());
            var directId = Mc.gregtechId("/" + assembly.directSummaryRecipeId().getPath());
            helper.assertTrue(ids.contains(modularId), "modular summary of " + assembly.id);
            helper.assertTrue(ids.contains(directId), "direct summary of " + assembly.id);
        }
        var family = new ElectricToolCraftingFamily();
        helper.assertTrue(
                family.staticEmiSpecs(null).size() == specs.size(),
                "a missing manager keeps both assembly paths active");
        helper.assertTrue(family.hidesNativeRecipe(ElectricToolAssembly.MODULAR_RECIPE_ID, manager), "modular sample");
        helper.assertTrue(family.hidesNativeRecipe(ElectricToolAssembly.DIRECT_RECIPE_ID, manager), "direct sample");
        helper.assertFalse(
                family.hidesNativeRecipe(ElectricToolAssembly.MINING_DRILL.chassisRecipeId(), manager),
                "static chassis recipes stay visible");
        helper.succeed();
    }

    private static CraftingDisplaySpec find(List<CraftingDisplaySpec> specs, ResourceLocation id) {
        for (var spec : specs) {
            if (spec.id().equals(id)) return spec;
        }
        return null;
    }

    private static void assertExact(GameTestHelper helper, CraftingDisplaySpec spec) {
        helper.assertTrue(
                spec.familyId().equals(ElectricToolCraftingFamily.FAMILY_ID), "family id of " + spec.id());
        helper.assertTrue(
                spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN, "full transfer " + spec.id());
        helper.assertFalse(spec.allowBomTree(), "electric rows never enter the BoM tree " + spec.id());
        helper.assertTrue(spec.cycle() == null, "exact rows do not cycle " + spec.id());
        var recipe = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(recipe != null, "synthetic recipe must build for " + spec.id());
        helper.assertFalse(recipe.getIngredients().isEmpty(), "synthetic recipe needs ingredients: " + spec.id());
    }

    private static void assertSummary(GameTestHelper helper, CraftingDisplaySpec spec) {
        assertSummary(helper, spec, false);
    }

    private static void assertSummary(GameTestHelper helper, CraftingDisplaySpec spec, boolean fixedBattery) {
        helper.assertTrue(spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY, "display only " + spec.id());
        helper.assertFalse(spec.allowBomTree(), "no BoM tree " + spec.id());
        helper.assertFalse(spec.effectiveSupportsRecipeTree(), "no recipe tree " + spec.id());
        helper.assertTrue(SyntheticRecipeFactory.create(spec) == null, "no backing recipe " + spec.id());
        helper.assertFalse(spec.effectiveIndexOutputs().isEmpty(), "summaries stay indexable " + spec.id());
        helper.assertTrue(spec.cycle() instanceof CycleSpec.CorrelatedFrames, "lockstep cycle " + spec.id());
        var frames = (CycleSpec.CorrelatedFrames) spec.cycle();
        helper.assertTrue(frames.slotCount() == 2, "head and battery columns " + spec.id());
        Set<Integer> columns = new HashSet<>();
        for (var slot : spec.inputs()) {
            if (slot instanceof SlotSpec.Cycled cycled) {
                columns.add(cycled.cycleSlotIndex());
                helper.assertFalse(cycled.indexStacks().isEmpty(), "cycled slots stay indexable " + spec.id());
            }
        }
        Set<Integer> expected = fixedBattery ? Set.of(0) : Set.of(0, 1);
        helper.assertTrue(
                columns.equals(expected),
                "expected cycled columns " + expected + " but got " + columns + " in " + spec.id());
    }

    /** The first candidate of every slot, laid out like the 3x3 crafting grid. */
    private static List<ItemStack> grid(CraftingDisplaySpec spec) {
        var grid = new ArrayList<ItemStack>(Collections.nCopies(9, ItemStack.EMPTY));
        for (int slot = 0; slot < spec.inputs().size(); slot++) {
            var input = spec.inputs().get(slot);
            ItemStack stack = ItemStack.EMPTY;
            if (input instanceof SlotSpec.Exact exact) stack = exact.stack().copy();
            else if (input instanceof SlotSpec.Candidates candidates) stack = candidates.stacks().get(0).copy();
            else if (input instanceof SlotSpec.Tag tag) stack = tag.previewStacks().get(0).copy();
            grid.set(slot, stack);
        }
        return grid;
    }
}

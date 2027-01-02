package gregtech.content.recipe;

import gregtech.bridge.stack.StackCompat;
import gregtech.compat.common.MaterialAtlasTestFixtures;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemFormTags;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialGeneration;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ViewerPreparationCacheTests {
    private ViewerPreparationCacheTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 100)
    public static void electricToolDirectDisplayTemplateSharesFixedSlotsAndInvalidatesOnReload(GameTestHelper helper) {
        var drill = ElectricToolAssembly.MINING_DRILL;
        var steel = drill.directDisplayRecipe(Materials.Steel);
        var bronze = drill.directDisplayRecipe(Materials.Bronze);
        helper.assertTrue(steel != null && bronze != null, "Mining drill direct display recipes must exist");

        // STANDARD_ASSEMBLY ("dAT", "XWX", "XVX"): slot 1 is head ('A'), slot 2 is screw ('T'), slot 7 is battery ('V').
        var steelHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Steel, 1);
        var bronzeHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Bronze, 1);
        helper.assertTrue(
                steel.getIngredients().get(1).test(steelHead)
                        && !steel.getIngredients().get(1).test(bronzeHead)
                        && bronze.getIngredients().get(1).test(bronzeHead)
                        && !bronze.getIngredients().get(1).test(steelHead),
                "Head slot must specialize per tool material");

        int matchingFixedSlots = 0;
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            if (i == 1) continue;
            var steelIng = steel.getIngredients().get(i);
            var bronzeIng = bronze.getIngredients().get(i);
            if (!steelIng.isEmpty()) {
                helper.assertTrue(
                        sameIngredientItems(steelIng, bronzeIng),
                        "Fixed slot " + i + " must expose identical candidates across materials");
                matchingFixedSlots++;
            }
        }
        helper.assertTrue(matchingFixedSlots >= 5, "Expected fixed chassis/tool/battery slots, found " + matchingFixedSlots);

        // 3-arg battery overload must apply the custom battery without mutating the cached default template.
        var batteries = drill.compatibleBatteries();
        var defaultBattery = drill.defaultBattery();
        var altBattery = batteries.stream()
                .filter(candidate -> !candidate.equals(defaultBattery))
                .findFirst()
                .orElseThrow();
        var defaultBatteryStack = new ItemStack(defaultBattery);
        var altBatteryStack = new ItemStack(altBattery);
        var customBatteryIng = Ingredient.of(altBatteryStack);
        var customBatteryRecipe = drill.directDisplayRecipe(Materials.Steel, customBatteryIng, altBattery);
        helper.assertTrue(customBatteryRecipe != null, "3-arg directDisplayRecipe must succeed");

        var customBatterySlot = customBatteryRecipe.getIngredients().get(7);
        helper.assertTrue(
                customBatterySlot.test(altBatteryStack) && !customBatterySlot.test(defaultBatteryStack),
                "3-arg overload must narrow battery slot to caller-supplied battery");
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            if (i == 7) continue;
            helper.assertTrue(
                    sameIngredientItems(steel.getIngredients().get(i), customBatteryRecipe.getIngredients().get(i)),
                    "3-arg overload must preserve all non-battery slots at index " + i);
        }
        var expectedOut = drill.item().assembled(Materials.Steel, altBattery, 0L);
        helper.assertTrue(
                StackCompat.sameItem(customBatteryRecipe.getResultItem(helper.getLevel().registryAccess()), expectedOut),
                "3-arg overload must assemble output with caller-supplied battery");

        var defaultAfterCustom = drill.directDisplayRecipe(Materials.Steel);
        helper.assertTrue(
                defaultAfterCustom != null
                        && defaultAfterCustom.getIngredients().get(7).test(defaultBatteryStack)
                        && defaultAfterCustom.getIngredients().get(7).test(altBatteryStack),
                "3-arg overload must not pollute the cached default battery template");

        // CraftingTools.clearCache() must allow clean reconstruction with intact fixed and expanded tool slots.
        CraftingTools.clearCache();
        var afterClear = drill.directDisplayRecipe(Materials.Steel);
        helper.assertTrue(afterClear != null, "Recipe must rebuild after CraftingTools.clearCache()");
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            helper.assertTrue(
                    sameIngredientItems(steel.getIngredients().get(i), afterClear.getIngredients().get(i)),
                    "Rebuilt recipe after clearCache must preserve slot " + i);
        }

        // Material generation changes must invalidate cached fixed slots and reflect updated form aliases immediately.
        var chassisMat = GTMaterialRegistry.get(drill.definition().chassisMaterial());
        var probeItem = Items.HEART_OF_THE_SEA;
        var probeStack = new ItemStack(probeItem);
        helper.assertFalse(
                afterClear.getIngredients().get(2).test(probeStack),
                "Baseline chassis screw slot must not accept unrelated probe item");

        var overrides = new PackFormOverrides(
                Map.of(probeItem, Optional.of(FormIdentity.item(MaterialPrefix.screw, chassisMat))));
        try (var generation = MaterialGeneration.begin(overrides)) {
            ItemMaterialForms.publishTags(new ItemFormTags.Import(Map.of(), Map.of()));
            var rebuilt = drill.directDisplayRecipe(Materials.Steel);
            helper.assertTrue(rebuilt != null, "Rebuilt recipe must exist after material generation change");
            helper.assertTrue(
                    rebuilt.getIngredients().get(2).test(probeStack),
                    "Material generation change must invalidate cached fixed slots and accept new screw alias");
        }
        var restored = drill.directDisplayRecipe(Materials.Steel);
        helper.assertTrue(
                restored != null && !restored.getIngredients().get(2).test(probeStack),
                "Closing temporary material generation must invalidate cache back to baseline screw slot");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 100)
    public static void finiteCraftingVesselsCacheIsolatesMutatedStacksAndCachesBottles(GameTestHelper helper) {
        FiniteCraftingVessels.clearCache();
        QuarterFluidCraftingIngredient.clearCache();

        // A bucket-only call must not freeze EXAMPLES_CACHE before GT vessels are included.
        List<ItemStack> bucketOnly = FiniteCraftingVessels.examples(1000, List.of(Items.BUCKET), Fluids.WATER);
        helper.assertTrue(bucketOnly.size() == 1, "Bucket-only lookup must return only water bucket");

        List<ItemStack> first = FiniteCraftingVessels.examples(1000, Fluids.WATER);
        helper.assertTrue(
                first.size() > 1,
                "Full vessel lookup must include GT vessels after a bucket-only call, found " + first.size());
        first.get(0).setCount(9);

        List<ItemStack> second = FiniteCraftingVessels.examples(1000, Fluids.WATER);
        helper.assertTrue(second.size() == first.size(), "Cached vessel example count must stay stable");
        helper.assertTrue(
                second.get(0).getCount() == 1,
                "Mutating a returned vessel example must not pollute FiniteCraftingVessels cache");

        var itemsA = new QuarterFluidCraftingIngredient("Oil_Olive").asIngredient().getItems();
        var itemsB = new QuarterFluidCraftingIngredient("Oil_Olive").asIngredient().getItems();
        helper.assertTrue(itemsA.length > 0 && itemsA.length == itemsB.length, "Quarter fluid candidates must match");
        for (int i = 0; i < itemsA.length; i++) {
            helper.assertTrue(
                    StackCompat.sameItem(itemsA[i], itemsB[i]),
                    "Quarter fluid cached bottle + vessel order must remain deterministic at index " + i);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void toolAssemblyCatalogSharesReadOnlyHandleAndToolTemplates(GameTestHelper helper) {
        var rows = MaterialAtlasTestFixtures.sharedCatalog();
        helper.assertTrue(!rows.isEmpty(), "ToolAssemblyCatalog must produce rows");

        // Head-assembly rows for the same body material expose consistent, unmodifiable handle candidate lists.
        var steelHeadRows = rows.stream()
                .filter(row -> row.headAssembly()
                        && Materials.Steel.resolve().equals(GTToolHelper.getHead(row.output()).resolve()))
                .toList();
        helper.assertTrue(steelHeadRows.size() >= 2, "Expected at least 2 Steel head-assembly rows");
        var expectedHandles = steelHeadRows.get(0).inputs().get(1);
        assertUnmodifiableList(helper, expectedHandles, "Steel head-assembly handle list");
        for (var row : steelHeadRows) {
            var handles = row.inputs().get(1);
            assertUnmodifiableList(helper, handles, row.type() + " handle list");
            helper.assertTrue(
                    sameStacks(expectedHandles, handles),
                    "Head-assembly rows for Steel must expose consistent handle candidates for " + row.type());
        }

        // Shaped rows using the same crafting tool kind expose consistent, unmodifiable, deduplicated candidate lists.
        var toolTemplateByKind = new EnumMap<GTToolType, List<ItemStack>>(GTToolType.class);
        int verifiedToolSlots = 0;
        for (var row : rows) {
            var pattern = row.pattern();
            if (row.headAssembly() || pattern == null || pattern.tools().isEmpty()) continue;
            int slotIndex = 0;
            for (String patternRow : pattern.rows()) {
                for (int x = 0; x < patternRow.length(); x++) {
                    char symbol = patternRow.charAt(x);
                    if (symbol == ' ') continue;
                    var toolKind = pattern.tools().get(symbol);
                    if (toolKind != null) {
                        var slotList = row.inputs().get(slotIndex);
                        var first = toolTemplateByKind.putIfAbsent(toolKind, slotList);
                        if (first == null) {
                            assertUnmodifiableList(helper, slotList, "Expanded tool list for " + toolKind);
                            helper.assertTrue(!slotList.isEmpty(), "Tool list for " + toolKind + " must be non-empty");
                        } else {
                            helper.assertTrue(
                                    sameStacks(first, slotList),
                                    "Rows using tool " + toolKind + " must expose consistent expanded tool candidates");
                            verifiedToolSlots++;
                        }
                    }
                    slotIndex++;
                }
            }
        }
        helper.assertTrue(
                !toolTemplateByKind.isEmpty() && verifiedToolSlots > 0,
                "Expected repeated expanded crafting-tool slots across shaped rows, found " + verifiedToolSlots);

        for (var row : rows) {
            helper.assertTrue(!row.output().isEmpty(), "Every ToolAssemblyInfo must have a non-empty output");
            for (var slot : row.inputs()) {
                helper.assertTrue(!slot.isEmpty() && !slot.get(0).isEmpty(), "Every input slot must be non-empty");
            }
        }
        helper.succeed();
    }

    private static boolean sameIngredientItems(Ingredient left, Ingredient right) {
        var leftItems = left.getItems();
        var rightItems = right.getItems();
        if (leftItems.length != rightItems.length) return false;
        for (int i = 0; i < leftItems.length; i++) {
            if (!ItemStack.matches(leftItems[i], rightItems[i])) return false;
        }
        return true;
    }

    private static boolean sameStacks(List<ItemStack> left, List<ItemStack> right) {
        if (left.size() != right.size()) return false;
        var seen = new HashSet<Item>();
        for (int i = 0; i < left.size(); i++) {
            if (!ItemStack.matches(left.get(i), right.get(i))) return false;
            seen.add(left.get(i).getItem());
        }
        return !seen.isEmpty();
    }

    private static void assertUnmodifiableList(GameTestHelper helper, List<ItemStack> list, String label) {
        boolean rejected = false;
        try {
            list.add(ItemStack.EMPTY);
        } catch (UnsupportedOperationException expected) {
            rejected = true;
        }
        helper.assertTrue(rejected, label + " must be unmodifiable");
    }
}

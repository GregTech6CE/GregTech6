package gregtech.content.recipe;

import gregtech.bridge.stack.StackCompat;
import gregtech.content.material.Materials;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.MaterialGeneration;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
        var steel = ElectricToolAssembly.MINING_DRILL.directDisplayRecipe(Materials.Steel);
        var bronze = ElectricToolAssembly.MINING_DRILL.directDisplayRecipe(Materials.Bronze);
        helper.assertTrue(steel != null && bronze != null, "Mining drill direct display recipes must exist");

        // Fixed chassis/tool slots (e.g. motor/screws/crafting tools) share Ingredient instances across materials.
        int sharedFixed = 0;
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            var sIng = steel.getIngredients().get(i);
            var bIng = bronze.getIngredients().get(i);
            if (!sIng.isEmpty() && sIng == bIng) sharedFixed++;
        }
        helper.assertTrue(sharedFixed >= 4, "Fixed slots must share cached Ingredients, found " + sharedFixed);

        // 3-arg battery overload must reuse cached fixed slots while applying the custom battery ingredient and output.
        var batteries = ElectricToolAssembly.MINING_DRILL.compatibleBatteries();
        var defaultBattery = ElectricToolAssembly.MINING_DRILL.defaultBattery();
        var altBattery = batteries.stream()
                .filter(candidate -> candidate != defaultBattery)
                .findFirst()
                .orElse(defaultBattery);
        var customBatteryIng = Ingredient.of(new ItemStack(altBattery));
        var customBatteryRecipe = ElectricToolAssembly.MINING_DRILL.directDisplayRecipe(
                Materials.Steel, customBatteryIng, altBattery);
        helper.assertTrue(customBatteryRecipe != null, "3-arg directDisplayRecipe must succeed");
        int sharedWithCustomBattery = 0;
        boolean hasCustomBatterySlot = false;
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            var baseIng = steel.getIngredients().get(i);
            var customIng = customBatteryRecipe.getIngredients().get(i);
            if (customIng == customBatteryIng) hasCustomBatterySlot = true;
            else if (!baseIng.isEmpty() && baseIng == customIng) sharedWithCustomBattery++;
        }
        helper.assertTrue(hasCustomBatterySlot, "3-arg overload must use caller-supplied battery Ingredient");
        helper.assertTrue(
                sharedWithCustomBattery >= 4,
                "3-arg overload must share cached fixed slots, found " + sharedWithCustomBattery);
        var expectedOut = ElectricToolAssembly.MINING_DRILL.item().assembled(Materials.Steel, altBattery, 0L);
        helper.assertTrue(
                StackCompat.sameItem(customBatteryRecipe.getResultItem(helper.getLevel().registryAccess()), expectedOut),
                "3-arg overload must assemble output with caller-supplied battery");

        // CraftingTools.clearCache() must invalidate ElectricToolAssembly cached fixed display templates.
        CraftingTools.clearCache();
        var afterClear = ElectricToolAssembly.MINING_DRILL.directDisplayRecipe(Materials.Steel);
        helper.assertTrue(afterClear != null, "Recipe must rebuild after CraftingTools.clearCache()");
        int clearedDifferent = 0;
        for (int i = 0; i < steel.getIngredients().size(); i++) {
            var oldIng = steel.getIngredients().get(i);
            var newIng = afterClear.getIngredients().get(i);
            if (!oldIng.isEmpty() && oldIng != newIng) clearedDifferent++;
        }
        helper.assertTrue(
                clearedDifferent >= 4,
                "CraftingTools.clearCache() must invalidate cached fixed display slots");

        try (var generation = MaterialGeneration.begin()) {
            var rebuilt = ElectricToolAssembly.MINING_DRILL.directDisplayRecipe(Materials.Steel);
            helper.assertTrue(rebuilt != null, "Rebuilt recipe must exist after tag generation change");
            int rebuiltDifferent = 0;
            for (int i = 0; i < afterClear.getIngredients().size(); i++) {
                var oldIng = afterClear.getIngredients().get(i);
                var newIng = rebuilt.getIngredients().get(i);
                if (!oldIng.isEmpty() && oldIng != newIng) rebuiltDifferent++;
            }
            helper.assertTrue(
                    rebuiltDifferent >= 4, "Tag generation change must invalidate cached fixed display slots");
        }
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

        var quarter = new QuarterFluidCraftingIngredient("Oil_Olive").asIngredient();
        var itemsA = quarter.getItems();
        var itemsB = quarter.getItems();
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
        var rows = ToolAssemblyCatalog.build(m -> m == Materials.Steel
                || m == Materials.Iron
                || m == Materials.Bronze
                || m == Materials.Copper);
        helper.assertTrue(!rows.isEmpty(), "ToolAssemblyCatalog must produce rows");

        // Head-assembly rows for the same body material (Steel across distinct tool types) share handle lists.
        var steelHeadRows = ToolAssemblyCatalog.build(material -> material == Materials.Steel).stream()
                .filter(ToolAssemblyCatalog.ToolAssemblyInfo::headAssembly)
                .toList();
        helper.assertTrue(steelHeadRows.size() >= 2, "Expected at least 2 Steel head-assembly rows");
        helper.assertTrue(
                steelHeadRows.get(0).inputs().get(1) == steelHeadRows.get(1).inputs().get(1),
                "Head-assembly rows for the same material must share the read-only handle template List");

        // Shaped rows across the build must share the exact same expanded crafting-tool candidate List per tool type.
        var toolTemplateByKind = new java.util.EnumMap<GTToolType, List<ItemStack>>(GTToolType.class);
        int sharedToolSlots = 0;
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
                        if (first != null) {
                            helper.assertTrue(
                                    first == slotList,
                                    "Rows using tool " + toolKind + " must share the same expanded tool List");
                            sharedToolSlots++;
                        }
                    }
                    slotIndex++;
                }
            }
        }
        helper.assertTrue(
                !toolTemplateByKind.isEmpty() && sharedToolSlots >= 10,
                "Expected shared expanded crafting-tool templates across shaped rows, found " + sharedToolSlots);

        for (var row : rows) {
            helper.assertTrue(!row.output().isEmpty(), "Every ToolAssemblyInfo must have a non-empty output");
            for (var slot : row.inputs()) {
                helper.assertTrue(!slot.isEmpty() && !slot.get(0).isEmpty(), "Every input slot must be non-empty");
            }
        }
        helper.succeed();
    }
}

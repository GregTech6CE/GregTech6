package gregtech.content.recipe;

import gregtech.api.addon.material.FormKey;
import gregtech.api.addon.material.MaterialFormBinding;
import gregtech.api.addon.material.MaterialFormKind;
import gregtech.api.addon.material.MaterialFormsView;
import gregtech.api.addon.material.MaterialKey;
import gregtech.api.addon.material.SpecialProcessValue;
import gregtech.api.material.GTValues;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.SpecialProcessMethods;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
public final class SpecialProcessRecipeTests {
    private SpecialProcessRecipeTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void addonOutputAliasesResolvePublishedBindings(GameTestHelper helper) {
        var material = new MaterialKey("Gold");
        var input = new FormKey("crushedPurified");
        var plan = (SpecialProcessValue.Target) MaterialViews.catalog().processes()
                .find(material, RecoveryRecipePublisherTests.ExistingFormAddon.PROCESS).get(0).value();
        var output = plan.itemOutputs().get(0);
        helper.assertTrue(output.material().equals(new MaterialKey("Iron")), "Fe is published as Iron");
        helper.assertTrue(output.forms().equals(List.of(
                new SpecialProcessValue.FormCount(new FormKey("itemCasing"), 1),
                new SpecialProcessValue.FormCount(new FormKey("dust"), 2))), "output alternatives retain order");
        var result = SharedSpecialProcessRows.build(material, input, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(new MaterialKey("Lava"), Set.of(new FormKey("liquid"))),
                new SharedSpecialProcessRows.Resolver());
        var casing = GTItems.getStack(MaterialPrefix.itemCasing, GTMaterialRegistry.get("Iron"), 1);
        helper.assertTrue(!casing.isEmpty() && result.recipe() != null, "aliased output resolves to a recipe: " + result.reason());
        helper.assertTrue(result.recipe().itemOutputs[0].getItem() == casing.getItem(), "first available canonical output wins");
        helper.assertTrue(SharedSpecialProcessRows.owned().stream().anyMatch(row -> sameInputs(row, result.recipe())
                        && row.itemOutputs.length == 1 && row.itemOutputs[0].getItem() == casing.getItem()),
                "the alias-based special process row is published");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void publishedFluidsAndAnyFormReagentsNeedNoUnitFacts(GameTestHelper helper) {
        var custom = new MaterialKey("AddonProcessFluid");
        var liquid = new FormKey("liquid");
        var delegate = MaterialViews.catalog().formBindings();
        // A platform-published addon binding is sufficient; there is no internal unit-table entry.
        MaterialFormsView forms = material -> material.equals(custom)
                ? Set.of(new MaterialFormBinding(custom, liquid, MaterialFormKind.FLUID, "minecraft:lava", 0))
                : delegate.find(material);
        var target = new MaterialKey("Gold");
        var input = new FormKey("crushedPurified");
        var itemOutput = new SpecialProcessValue.ItemOutput(target,
                List.of(new SpecialProcessValue.FormCount(new FormKey("crushedCentrifuged"), 1)), 5000);
        var fluidOutput = new SpecialProcessValue.FluidOutput(custom, 123, List.of(new FormKey("gas"), liquid));
        var plan = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(fluidOutput), 37, 256, 0);
        var result = SharedSpecialProcessRows.build(target, input, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of()), new SharedSpecialProcessRows.Resolver(forms));
        helper.assertTrue(result.recipe() != null, "anyForm fluid reagent resolves: " + result.reason());
        var recipe = result.recipe();
        helper.assertTrue(recipe.fluidInputs[0].getFluid() == Fluids.LAVA && recipe.fluidInputs[0].getAmount() == 37,
                "reagent uses the published identity and exact mB");
        helper.assertTrue(recipe.fluidOutputs[0].getFluid() == Fluids.LAVA && recipe.fluidOutputs[0].getAmount() == 123,
                "output uses the published identity and exact mB");
        helper.assertTrue(recipe.outputChances[0] == 5000, "item chance is preserved");

        var missingOutput = new SpecialProcessValue.FluidOutput(custom,
                List.of(new SpecialProcessValue.FormCount(new FormKey("gas"), 1)), 123);
        var invalid = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(missingOutput), 37, 256, 0);
        result = SharedSpecialProcessRows.build(target, input, 1, invalid,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(liquid)), new SharedSpecialProcessRows.Resolver(forms));
        helper.assertTrue(result.recipe() == null && "fluid-output".equals(result.reason()),
                "missing output rejects the whole row without substituting its phase");

        var itemPlan = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(), 2, 256, 0);
        result = SharedSpecialProcessRows.build(target, input, 1, itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(new MaterialKey("SodiumPersulfate"), Set.of()),
                new SharedSpecialProcessRows.Resolver());
        helper.assertTrue(result.recipe() != null && result.recipe().itemInputs[1].getCount() == 2,
                "anyForm also resolves a registered item reagent");
        var itemForm = new FormKey("dust");
        MaterialFormsView mixed = material -> material.equals(custom)
                ? Set.of(new MaterialFormBinding(custom, liquid, MaterialFormKind.FLUID, "minecraft:lava", 0),
                        new MaterialFormBinding(custom, itemForm, MaterialFormKind.ITEM, "minecraft:diamond", 0))
                : delegate.find(material);
        result = SharedSpecialProcessRows.build(target, input, 1, itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of()), new SharedSpecialProcessRows.Resolver(mixed));
        helper.assertTrue(result.recipe() == null && "reagent".equals(result.reason()),
                "mixed item/fluid anyForm rejects ambiguous units");
        result = SharedSpecialProcessRows.build(target, input, 1, itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(itemForm)), new SharedSpecialProcessRows.Resolver(mixed));
        helper.assertTrue(result.recipe() != null && result.recipe().itemInputs[1].is(Items.DIAMOND),
                "a declared item binding resolves without an internal material or prefix entry");
        var oversized = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(), 65, 256, 0);
        result = SharedSpecialProcessRows.build(target, input, 1, oversized,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(itemForm)), new SharedSpecialProcessRows.Resolver(mixed));
        helper.assertTrue(result.recipe() == null && "reagent".equals(result.reason()),
                "a reagent cannot exceed the item's maximum stack size");
        for (String name : List.of("Water", "Lava", "Mercury")) {
            result = SharedSpecialProcessRows.build(target, input, 1, itemPlan,
                    new SharedSpecialProcessRows.ReagentSelector(new MaterialKey(name), Set.of(liquid)),
                    new SharedSpecialProcessRows.Resolver());
            helper.assertTrue(result.recipe() != null && result.recipe().fluidInputs.length == 1
                            && result.recipe().fluidInputs[0].getAmount() == 2,
                    name + " resolves exact mB through its published native form");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void publishedBlockFormsUseTheirBlockItems(GameTestHelper helper) {
        var gold = new MaterialKey("Gold");
        var copper = new MaterialKey("Copper");
        var iron = new MaterialKey("Iron");
        var ore = new FormKey(BlockMaterialPrefix.ore.getName());
        var bindings = MaterialViews.catalog().formBindings();
        var copperOre = bindings.find(copper, ore).stream()
                .filter(binding -> binding.kind() == MaterialFormKind.BLOCK).findFirst().orElseThrow();
        MaterialFormsView onlyBlockReagent = material -> material.equals(copper) ? Set.of(copperOre) : bindings.find(material);
        var output = new SpecialProcessValue.ItemOutput(
                iron, List.of(new SpecialProcessValue.FormCount(ore, 3)), 10000);
        var plan = new SpecialProcessValue.Target(Map.of(ore, 1), List.of(output), List.of(), 2, 20, 0);
        var result = SharedSpecialProcessRows.build(gold, ore, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()),
                new SharedSpecialProcessRows.Resolver(onlyBlockReagent));
        helper.assertTrue(result.recipe() != null, "native block forms resolve as items: " + result.reason());
        var row = result.recipe();
        helper.assertTrue(row.itemInputs[0].is(GTBlocks.getStack(BlockMaterialPrefix.ore, GTMaterialRegistry.get("Gold")).getItem()),
                "target uses the registered gold ore block item");
        helper.assertTrue(row.itemInputs[1].is(GTBlocks.getStack(BlockMaterialPrefix.ore, GTMaterialRegistry.get("Copper")).getItem())
                && row.itemInputs[1].getCount() == 2, "unrestricted block reagent consumes its item count");
        helper.assertTrue(row.itemOutputs[0].is(GTBlocks.getStack(BlockMaterialPrefix.ore, GTMaterialRegistry.get("Iron")).getItem())
                && row.itemOutputs[0].getCount() == 3, "output uses the registered iron ore block item");

        MaterialFormsView blockAndItem = material -> material.equals(copper)
                ? Set.of(copperOre, new MaterialFormBinding(copper, new FormKey("plate"), MaterialFormKind.ITEM, "minecraft:diamond", 0))
                : bindings.find(material);
        result = SharedSpecialProcessRows.build(gold, ore, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()), new SharedSpecialProcessRows.Resolver(blockAndItem));
        helper.assertTrue(result.recipe() != null && result.recipe().itemInputs[1].is(Items.DIAMOND),
                "the existing item reagent takes priority over a new block alternative");

        MaterialFormsView mixed = material -> material.equals(copper)
                ? Set.of(copperOre, new MaterialFormBinding(copper, new FormKey("liquid"), MaterialFormKind.FLUID, "minecraft:water", 0))
                : bindings.find(material);
        result = SharedSpecialProcessRows.build(gold, ore, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()), new SharedSpecialProcessRows.Resolver(mixed));
        helper.assertTrue(result.recipe() == null && "reagent".equals(result.reason()),
                "unrestricted block and fluid reagent has ambiguous units");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void aquaRegiaRowsHaveOneOwnerAndAllOutputs(GameTestHelper helper) {
        var catalog = MaterialViews.catalog();
        for (String name : List.of("Gold", "Copper", "Tin", "Cassiterite", "Platinum", "Nickel")) {
            var material = new MaterialKey(name);
            var plan = (SpecialProcessValue.Target) catalog.processes().find(material, SpecialProcessMethods.AQUA_REGIA_LEACHING)
                    .stream().map(rule -> rule.value()).filter(SpecialProcessValue.Target.class::isInstance).findFirst().orElseThrow();
            boolean platinum = name.equals("Platinum") || name.equals("Nickel");
            boolean tin = name.equals("Tin") || name.equals("Cassiterite");
            long[] sourceFluidAmounts = platinum ? new long[] {4500, 1500, 4125}
                    : tin ? new long[] {2500, 4000, 3000} : new long[] {3000, 1000, 3000};
            helper.assertTrue(plan.reagentAmount() == (platinum ? 9750 : tin ? 13000 : 6500), "source acid amount");
            helper.assertTrue(plan.inputCounts().equals(Map.of(new FormKey("crushedPurified"), 1,
                    new FormKey("crushedPurifiedTiny"), 9)), "source purified input ratios");
            for (var input : plan.inputCounts().entrySet()) {
                var result = SharedSpecialProcessRows.build(material, input.getKey(), input.getValue(), plan,
                        new SharedSpecialProcessRows.ReagentSelector(new MaterialKey("AquaRegia"), Set.of(new FormKey("liquid"))),
                        new SharedSpecialProcessRows.Resolver());
                helper.assertTrue(result.recipe() != null, name + "/" + input.getKey() + ": " + result.reason());
                var built = result.recipe();
                helper.assertTrue(built.itemOutputs.length == 6 && built.fluidOutputs.length == 3, "all aqua-regia outputs resolve");
                for (int i = 0; i < 6; i++) helper.assertTrue(built.outputChances[i] == (i == 0 ? 10000 : 5000), "source output chances");
                for (int i = 0; i < 3; i++) helper.assertTrue(built.fluidOutputs[i].getAmount() == sourceFluidAmounts[i], "source fluid amounts");
                var published = MachineRecipeMaps.Bath.recipeRows.stream().filter(row -> sameInputs(row, built)).toList();
                helper.assertTrue(published.size() == 1, name + "/" + input.getKey() + " publishes exactly once, got " + published.size());
                helper.assertTrue(SharedSpecialProcessRows.owned().contains(published.get(0)), "declarative producer owns the published row");
                helper.assertTrue(published.get(0).fluidOutputs.length == 3, "published row retains every fluid output");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void persulfateBathKeepsSourceRatiosAndByproducts(GameTestHelper helper) {
        var copper = GTMaterialRegistry.get("Copper");
        var rows = SharedOreWashingRows.definitions(List.of(copper));
        helper.assertTrue(SourceOreWashingRules.bathShapes().stream().map(shape -> shape.input().getName()
                + "/" + shape.inputCount() + "/" + shape.reagent().getName() + "/" + shape.reagentCount()).toList()
                .equals(List.of("crushed/1/dust/1", "crushedTiny/9/dust/1", "crushed/1/dustTiny/9", "crushedTiny/1/dustTiny/1")),
                "all four source input/reagent ratios");
        var water = RecipeInputGroups.waters().tag();
        var sodium = GTMaterialRegistry.get("SodiumPersulfate");
        var potassium = GTMaterialRegistry.get("PotassiumPersulfate");
        for (var shape : SourceOreWashingRules.bathShapes()) {
            var input = GTItems.getStack(shape.input(), copper, shape.inputCount());
            var dust = GTItems.getStack(shape.reagent(), sodium, shape.reagentCount());
            var matches = rows.stream().filter(row -> row.map() == MachineRecipeMaps.Bath && row.inputs().length == 2
                    && ItemStack.matches(row.inputs()[0], input) && ItemStack.matches(row.inputs()[1], dust)).toList();
            helper.assertTrue(matches.size() == 1, "each persulfate shape is one row for both salts and every water");
            var row = matches.get(0);
            var reagents = row.itemTags().get(1);
            helper.assertTrue(reagents != null
                            && GTItems.getStack(shape.reagent(), sodium, 1).is(net.minecraft.tags.TagKey.create(
                                    net.minecraft.core.registries.Registries.ITEM, reagents))
                            && GTItems.getStack(shape.reagent(), potassium, 1).is(net.minecraft.tags.TagKey.create(
                                    net.minecraft.core.registries.Registries.ITEM, reagents)),
                    "sodium and potassium persulfate share the reagent group");
            helper.assertTrue(water.equals(row.fluidTags().get(0)), "any water serves the persulfate bath");
            boolean whole = shape.outputSize() == SourceOreWashingRules.Size.WHOLE;
            helper.assertTrue(row.fluidInputs()[0].getAmount() == (whole ? 900 : 100), "source water amount");
            helper.assertTrue(row.duration() == (whole ? 144 : 16) && row.power() == 0, "source time and power");
            helper.assertTrue(row.fluidOutputs().length == 0, "persulfate produces no steam");
            helper.assertTrue(row.outputs().length == (whole ? 6 : 2), "source byproduct slot count");
            for (int i = 1; i < row.outputs().length; i++) helper.assertTrue(row.outputs()[i].getCount() == (whole && i < 5 ? 2 : 1), "source byproduct count");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void sluiceAcceptsEveryWaterThroughOneRow(GameTestHelper helper) {
        var copper = GTMaterialRegistry.get("Copper");
        var crushed = GTItems.getStack(MaterialPrefix.crushed, copper, 1);
        var waterTag = RecipeInputGroups.waters().tag();
        var undistilledWaterTag = RecipeInputGroups.undistilledWaters().tag();
        helper.assertTrue(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", "any_water").equals(waterTag),
                "shared water group is gt6ce:any_water");
        helper.assertTrue(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", "undistilled_water")
                        .equals(undistilledWaterTag),
                "undistilled water group is gt6ce:undistilled_water");
        var allWaters = List.of("Water", "MnWtr", "DistW");

        Recipe sluice = null;
        for (String field : allWaters) {
            var water = DyeProcessingRecipes.fluid(field, 900);
            var row = MachineRecipeMaps.Sluice.findRecipe(List.of(crushed.copy()), List.of(water), false, 9, 9);
            helper.assertTrue(row != null, "sluice accepts " + field);
            helper.assertTrue(sluice == null || row == sluice, "every water resolves the same sluice row");
            sluice = row;
        }
        helper.assertTrue(sluice.fluidTag(0) != null && waterTag.equals(sluice.fluidTag(0).location()),
                "the sluice row takes the shared water tag");
        helper.assertTrue(sluice.viewerFluidInputAlternatives(0).size() == 3,
                "sluice viewer fluid alternatives expose all three waters");

        Recipe persulfate = null;
        for (String salt : List.of("SodiumPersulfate", "PotassiumPersulfate")) {
            var reagent = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(salt), 1);
            for (String field : allWaters) {
                var water = DyeProcessingRecipes.fluid(field, 900);
                var row = MachineRecipeMaps.Bath.findRecipe(
                        List.of(crushed.copy(), reagent.copy()), List.of(water), false, 9, 9);
                helper.assertTrue(row != null, "persulfate bath accepts " + salt + " + " + field);
                helper.assertTrue(persulfate == null || row == persulfate,
                        "every persulfate salt and water resolves the same bath row");
                persulfate = row;
            }
        }
        helper.assertTrue(persulfate.viewerInputAlternatives(1).size() >= 2,
                "persulfate viewer item alternatives expose both sodium and potassium salts");
        helper.assertTrue(persulfate.viewerFluidInputAlternatives(0).size() == 3,
                "persulfate viewer fluid alternatives expose all three waters");

        Recipe paper = null;
        for (String field : allWaters) {
            var row = MachineRecipeMaps.Bath.findRecipe(
                    List.of(new ItemStack(Items.SUGAR_CANE)), List.of(DyeProcessingRecipes.fluid(field, 125)), false, 9, 9);
            helper.assertTrue(row != null && row.fluidInputs[0].getAmount() == 125,
                    "sugar cane bath uses 125 mB for " + field);
            helper.assertTrue(paper == null || row == paper, "all waters share the sugar cane bath row");
            paper = row;
        }

        Recipe cutter = null;
        for (String field : allWaters) {
            var row = MachineRecipeMaps.Cutter.findRecipe(
                    List.of(new ItemStack(Items.GLASS)), List.of(DyeProcessingRecipes.fluid(field, 200)), false, 9, 9);
            helper.assertTrue(row != null && row.durationTicks == 128 && row.fluidInputs[0].getAmount() == 200,
                    "cutter uses unified 4x water timing and volume for " + field);
            helper.assertTrue(cutter == null || row == cutter, "all waters share the cutter water row");
            cutter = row;
        }

        Recipe drying = null;
        for (String field : List.of("Water", "MnWtr")) {
            var row = MachineRecipeMaps.Drying.findRecipe(
                    List.of(), List.of(DyeProcessingRecipes.fluid(field, 10)), false, 9, 9);
            helper.assertTrue(row != null, "drying accepts " + field);
            helper.assertTrue(drying == null || row == drying, "water and mineral water share the drying row");
            drying = row;
        }
        helper.assertTrue(drying.fluidTag(0) != null && undistilledWaterTag.equals(drying.fluidTag(0).location()),
                "drying distilled water uses undistilled_water");
        helper.assertTrue(MachineRecipeMaps.Drying.findRecipe(
                List.of(), List.of(DyeProcessingRecipes.fluid("DistW", 10)), false, 9, 9) == null,
                "distilled water does not dry into itself");

        var selector0 = new ItemStack(gregtech.content.registry.GTTechnological.selectorTag(0));
        Recipe distillery = null;
        for (String field : List.of("Water", "MnWtr")) {
            var row = MachineRecipeMaps.Distillery.findRecipe(
                    List.of(selector0.copy()), List.of(DyeProcessingRecipes.fluid(field, 10)), false, 9, 9);
            helper.assertTrue(row != null, "distillery accepts " + field);
            helper.assertTrue(distillery == null || row == distillery,
                    "water and mineral water share the distillery row");
            distillery = row;
        }
        helper.assertTrue(
                distillery.fluidTag(0) != null && undistilledWaterTag.equals(distillery.fluidTag(0).location()),
                "distilling distilled water uses undistilled_water");
        helper.assertTrue(MachineRecipeMaps.Distillery.findRecipe(
                List.of(selector0.copy()), List.of(DyeProcessingRecipes.fluid("DistW", 10)), false, 9, 9) == null,
                "distilled water does not distil into itself");
        helper.succeed();
    }

    /**
     * Rows that only differ by water, mineral water or distilled water must be one tagged row.
     * Biomass fermentation still lists every WATER-flagged fluid separately.
     */
    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 400)
    public static void waterVariantsShareOneTaggedRow(GameTestHelper helper) {
        var waters = new java.util.HashSet<net.minecraft.world.level.material.Fluid>();
        for (String field : List.of("Water", "MnWtr", "DistW")) waters.add(DyeProcessingRecipes.fluid(field, 1).getFluid());
        var failures = new java.util.ArrayList<String>();
        for (var map : gregtech.engine.recipe.RecipeMap.RECIPE_MAP_LIST) {
            if (map == MachineRecipeMaps.Fermenter) continue;
            var seen = new java.util.HashMap<String, java.util.Set<net.minecraft.world.level.material.Fluid>>();
            for (Recipe row : map.allRecipes()) {
                for (int slot = 0; slot < row.fluidInputs.length; slot++) {
                    var fluid = row.fluidInputs[slot];
                    if (fluid == null || fluid.isEmpty() || row.fluidTag(slot) != null || !waters.contains(fluid.getFluid())) continue;
                    var key = signature(row, slot);
                    var found = seen.computeIfAbsent(key, ignored -> new java.util.HashSet<>());
                    found.add(fluid.getFluid());
                    if (found.size() == 2 && failures.size() < 10) failures.add(map.internalName + ": " + key);
                }
            }
        }
        helper.assertTrue(failures.isEmpty(), "rows split by water type: " + failures);
        helper.succeed();
    }

    private static String signature(Recipe row, int waterSlot) {
        var out = new StringBuilder().append(row.energyPerTick).append('/').append(row.durationTicks).append('|');
        for (int i = 0; i < row.itemInputs.length; i++) {
            var stack = row.itemInputs[i];
            out.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())).append('x').append(stack.getCount());
            if (row.itemTag(i) != null) out.append('#').append(row.itemTag(i).location());
            out.append(',');
        }
        out.append('|');
        for (int i = 0; i < row.fluidInputs.length; i++) {
            var stack = row.fluidInputs[i];
            out.append(i == waterSlot ? "water" : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString())
                    .append('x').append(stack.getAmount()).append(',');
        }
        out.append("->");
        for (var stack : row.itemOutputs)
            out.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())).append('x').append(stack.getCount()).append(',');
        for (var stack : row.fluidOutputs)
            out.append(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.getFluid())).append('x').append(stack.getAmount()).append(',');
        return out.append(Arrays.toString(row.outputChances)).toString();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void mercuryBathsAndThermalDustUseCanonicalFluids(GameTestHelper helper) {
        var mercury = GTFluids.stack("Mercury", 1);
        helper.assertTrue(mercury != null && !mercury.isEmpty(), "mercury must be registered");
        var seen = new java.util.HashSet<Integer>();
        int tagged = 0;
        int ores = 0;
        int recipes = 0;
        List<SharedOreWashingRows.Definition> copperRows = List.of();
        for (var material : GTMaterialRegistry.allMaterials()) {
            var m = material.resolve();
            if (!seen.add(m.getId())) continue;
            boolean selfTagged = MaterialInfoRegistry.hasProcessingFlag(m, MaterialProcessingFlag.WASH_MERCURY);
            if (selfTagged) tagged++;
            var rows = SharedOreWashingRows.definitions(List.of(m)).stream()
                    .filter(row -> row.map() == MachineRecipeMaps.Bath)
                    .filter(row -> row.fluidInputs().length == 1 && !row.fluidInputs()[0].isEmpty())
                    .filter(row -> row.fluidInputs()[0].getFluid() == mercury.getFluid())
                    .toList();
            recipes += rows.size();
            if (!rows.isEmpty()) {
                ores++;
                helper.assertTrue(rows.size() == 2, m.getName() + " mercury bath rows: " + rows.size());
            }
            if (m.getName().equals("Copper")) copperRows = rows;
            if (!selfTagged || rows.isEmpty()) continue;
            helper.assertTrue(
                    rows.stream().anyMatch(row -> row.fluidInputs()[0].getAmount() == 144 && row.duration() == 144),
                    m.getName() + " whole mercury bath amount/duration");
            helper.assertTrue(
                    rows.stream().anyMatch(row -> row.fluidInputs()[0].getAmount() == 16 && row.duration() == 16),
                    m.getName() + " tiny mercury bath amount/duration");
        }
        helper.assertTrue(tagged > 0, "mercury wash flags exist");
        helper.assertTrue(ores == 43, "mercury bath ores: " + ores);
        helper.assertTrue(recipes == 86, "mercury bath rows: " + recipes);
        long registered = SharedOreWashingRows.owned().stream()
                .filter(row -> row.fluidInputs.length == 1)
                .filter(row -> row.fluidInputs[0] != null && row.fluidInputs[0].getFluid() == mercury.getFluid())
                .count();
        helper.assertTrue(registered == 86, "registered mercury bath rows: " + registered);
        helper.assertTrue(copperRows.size() == 2, "Copper mercury bath rows: " + copperRows.size());
        var goldTiny = GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, GTMaterialRegistry.get("Gold"), 1);
        for (var row : copperRows) {
            int[] counts = row.outputs().length == 6 ? new int[] {2, 2, 2, 2, 1} : new int[] {1};
            for (int i = 1; i < row.outputs().length; i++) {
                helper.assertTrue(
                        row.outputs()[i].is(goldTiny.getItem()) && row.outputs()[i].getCount() == counts[i - 1],
                        "Copper mercury byproduct: " + row.outputs()[i]);
            }
        }
        var mercuryMat = GTMaterialRegistry.get("Mercury");
        var ambientTiny = SharedPurifiedCentrifugeRows.ambientFluid(mercuryMat, GTValues.U / 72);
        helper.assertTrue(
                !ambientTiny.isEmpty() && ambientTiny.getFluid() == mercury.getFluid() && ambientTiny.getAmount() == 2,
                "mercury centrifuge ambient tiny amount: " + ambientTiny.getAmount());
        var ambientWhole = SharedPurifiedCentrifugeRows.ambientFluid(mercuryMat, GTValues.U);
        helper.assertTrue(
                !ambientWhole.isEmpty() && ambientWhole.getFluid() == mercury.getFluid() && ambientWhole.getAmount() == 144,
                "mercury ambient whole amount: " + ambientWhole.getAmount());
        for (String name : List.of("Iron", "Titanium")) {
            var dust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name), 1);
            var molten = GTFluids.stack("GenMolten_" + name, 144);
            var match = MachineRecipeMaps.Smelter.findRecipe(List.of(dust), List.of(), false, 1, 0);
            helper.assertTrue(
                    match != null
                            && match.fluidOutputs.length == 1
                            && match.fluidOutputs[0].getFluid() == molten.getFluid()
                            && match.fluidOutputs[0].getAmount() == 144,
                    name + " dust smelter lookup must resolve to 144 mB molten output");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodDustsStillMakePaper(GameTestHelper helper) {
        for (String name : List.of("Bamboo", "WoodRubber", "WoodTreated")) {
            for (var prefix : List.of(MaterialPrefix.dust, MaterialPrefix.dustSmall, MaterialPrefix.dustTiny)) {
                var stack = GTItems.getStack(prefix, GTMaterialRegistry.get(name), 1);
                if (stack.isEmpty()) continue;
                helper.assertTrue(MachineRecipeMaps.Bath.recipeRows.stream().anyMatch(row -> row.itemInputs.length == 1
                        && row.itemTag(0) != null && stack.is(row.itemTag(0))
                        && Arrays.stream(row.itemOutputs).anyMatch(output -> output.is(Items.PAPER))),
                        name + "/" + prefix.getName() + " remains in the paper input tag");
            }
        }
        for (var prefix : List.of(MaterialPrefix.dust, MaterialPrefix.dustSmall, MaterialPrefix.dustTiny)) {
            var petrified = GTItems.getStack(prefix, GTMaterialRegistry.get("PetrifiedWood"), 1);
            if (petrified.isEmpty()) continue;
            helper.assertFalse(MachineRecipeMaps.Bath.recipeRows.stream().anyMatch(row -> row.itemInputs.length == 1
                    && row.itemTag(0) != null && petrified.is(row.itemTag(0))
                    && Arrays.stream(row.itemOutputs).anyMatch(output -> output.is(Items.PAPER))),
                    "petrified wood is excluded from paper pulp");
        }
        helper.succeed();
    }

    private static boolean sameInputs(Recipe row, Recipe expected) {
        return row.itemInputs.length == 1 && row.fluidInputs.length == 1
                && ItemStack.matches(row.itemInputs[0], expected.itemInputs[0])
                && row.fluidInputs[0].getFluid() == expected.fluidInputs[0].getFluid()
                && row.fluidInputs[0].getAmount() == expected.fluidInputs[0].getAmount();
    }
}

package gregtech.content.recipe;

import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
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
import gregtech.engine.recipe.RecipeBuilder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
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
        var plan = (SpecialProcessValue.Target) MaterialViews.catalog().find(material).orElseThrow()
                .processes(RecoveryRecipePublisherTests.ExistingFormAddon.PROCESS).get(0).value();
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
        MaterialFormBindings forms = material -> material.equals(custom)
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
        helper.assertTrue(recipe.fluidInputs[0].fluid() == Fluids.LAVA && recipe.fluidInputs[0].amount() == 37,
                "reagent uses the published identity and exact mB");
        helper.assertTrue(recipe.fluidOutputs[0].fluid() == Fluids.LAVA && recipe.fluidOutputs[0].amount() == 123,
                "output uses the published identity and exact mB");
        helper.assertTrue(recipe.outputChances[0] == 5000, "item chance is preserved");

        var missingOutput = new SpecialProcessValue.FluidOutput(custom, 123, List.of(new FormKey("gas")));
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
        MaterialFormBindings mixed = material -> material.equals(custom)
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
                            && result.recipe().fluidInputs[0].amount() == 2,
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
        MaterialFormBindings onlyBlockReagent = material -> material.equals(copper) ? Set.of(copperOre) : bindings.find(material);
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

        MaterialFormBindings blockAndItem = material -> material.equals(copper)
                ? Set.of(copperOre, new MaterialFormBinding(copper, new FormKey("plate"), MaterialFormKind.ITEM, "minecraft:diamond", 0))
                : bindings.find(material);
        result = SharedSpecialProcessRows.build(gold, ore, 1, plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()), new SharedSpecialProcessRows.Resolver(blockAndItem));
        helper.assertTrue(result.recipe() != null && result.recipe().itemInputs[1].is(Items.DIAMOND),
                "the existing item reagent takes priority over a new block alternative");

        MaterialFormBindings mixed = material -> material.equals(copper)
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
        var target = ItemTags.create(Mc.gregtechId("special_process/aqua_regia_leaching/target"));
        var reagent = TagKey.create(Registries.FLUID, Mc.gregtechId("special_process/aqua_regia_leaching/reagent"));
        for (String name : List.of("Gold", "Copper", "Tin", "Cassiterite", "Platinum", "Nickel")) {
            var material = new MaterialKey(name);
            var plan = (SpecialProcessValue.Target) catalog.find(material).orElseThrow().processes(SpecialProcessMethods.AQUA_REGIA_LEACHING)
                    .stream().map(rule -> rule.value()).filter(SpecialProcessValue.Target.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(
                    plan.reagentAmount() > 0
                            && !plan.inputCounts().isEmpty()
                            && !plan.itemOutputs().isEmpty()
                            && !plan.fluidOutputs().isEmpty(),
                    name + " aqua regia plan declares positive reagent, inputs, and item/fluid outputs");
            helper.assertTrue(
                    plan.inputCounts().containsKey(new FormKey("crushedPurified"))
                            && plan.inputCounts().containsKey(new FormKey("crushedPurifiedTiny")),
                    name + " aqua regia plan covers both whole and tiny purified inputs");
            for (var input : plan.inputCounts().entrySet()) {
                var result = SharedSpecialProcessRows.build(material, input.getKey(), input.getValue(), plan,
                        new SharedSpecialProcessRows.ReagentSelector(new MaterialKey("AquaRegia"), Set.of(new FormKey("liquid"))),
                        new SharedSpecialProcessRows.Resolver());
                helper.assertTrue(result.recipe() != null, name + "/" + input.getKey() + ": " + result.reason());
                var built = result.recipe();
                helper.assertTrue(
                        built.itemInputs[0].is(target)
                                && built.fluidInputs[0].fluid().defaultFluidState().is(reagent)
                                && built.fluidInputs[0].amount() == plan.reagentAmount(),
                        "aqua regia retains its separate target and reagent tags and reagent volume for " + name);
                helper.assertTrue(
                        built.itemOutputs.length == plan.itemOutputs().size()
                                && built.fluidOutputs.length == plan.fluidOutputs().size(),
                        "all declared aqua-regia item and fluid outputs resolve for " + name);
                for (int i = 0; i < plan.itemOutputs().size(); i++) {
                    helper.assertTrue(
                            !built.itemOutputs[i].isEmpty()
                                    && built.outputChances[i] == plan.itemOutputs().get(i).chance(),
                            "built item output and chance match declaration at index " + i + " for " + name);
                }
                for (int i = 0; i < plan.fluidOutputs().size(); i++) {
                    helper.assertTrue(
                            !built.fluidOutputs[i].isEmpty()
                                    && built.fluidOutputs[i].amount() == plan.fluidOutputs().get(i).millibuckets(),
                            "built fluid output and volume match declaration at index " + i + " for " + name);
                }
                var published = MachineRecipeMaps.Bath.recipeRows.stream().filter(row -> sameInputs(row, built)).toList();
                helper.assertTrue(published.size() == 1, name + "/" + input.getKey() + " publishes exactly once, got " + published.size());
                helper.assertTrue(SharedSpecialProcessRows.owned().contains(published.get(0)), "declarative producer owns the published row");
                helper.assertTrue(
                        published.get(0).itemOutputs.length == plan.itemOutputs().size()
                                && published.get(0).fluidOutputs.length == plan.fluidOutputs().size(),
                        "published row retains every declared item and fluid output");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void persulfateBathKeepsSourceRatiosAndByproducts(GameTestHelper helper) {
        var copper = GTMaterialRegistry.get("Copper");
        var rows = SharedOreWashingRows.definitions(List.of(copper));
        var shapes = SourceOreWashingRules.bathShapes();
        helper.assertTrue(
                !shapes.isEmpty()
                        && shapes.stream().anyMatch(s -> s.outputSize() == SourceOreWashingRules.Size.WHOLE)
                        && shapes.stream().anyMatch(s -> s.outputSize() == SourceOreWashingRules.Size.TINY),
                "bath shapes cover both whole and tiny outputs");
        var water = RecipeInputGroups.waters().tag();
        var sodium = GTMaterialRegistry.get("SodiumPersulfate");
        var potassium = GTMaterialRegistry.get("PotassiumPersulfate");
        for (var shape : shapes) {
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
            var size = shape.outputSize();
            helper.assertTrue(row.fluidInputs()[0].amount() == size.waterMb(), "water volume matches output size");
            helper.assertTrue(row.duration() == size.ticks() && row.power() == SourceOreWashingRules.BATH_POWER,
                    "duration and power match washing rules");
            helper.assertTrue(row.fluidOutputs().length == 0, "persulfate produces no steam");
            var expectedByproducts = size == SourceOreWashingRules.Size.WHOLE
                    ? SourceOreWashingRules.WHOLE_BATH_BYPRODUCT_COUNTS
                    : SourceOreWashingRules.TINY_BATH_BYPRODUCT_COUNTS;
            helper.assertTrue(row.outputs().length == expectedByproducts.size() + 1, "byproduct slot count");
            for (int i = 1; i < row.outputs().length; i++) {
                helper.assertTrue(
                        row.outputs()[i].getCount() == expectedByproducts.get(i - 1),
                        "byproduct count at slot " + i);
            }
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
        assertViewerContainsDistinctWaters(helper, sluice, allWaters, "sluice");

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
        assertViewerContainsDistinctWaters(helper, persulfate, allWaters, "persulfate bath");
        var persulfateReagent = SharedOreWashingRows.reagent(
                MaterialProcessingFlag.WASH_PERSULFATE, SourceOreWashingRules.bathShapes().get(0));
        helper.assertTrue(
                persulfateReagent != null && persulfateReagent.members().size() >= 2
                        && SharedOreWashingRows.overlapsAnyMember(
                                persulfateReagent.members(),
                                new ItemStack[] {persulfateReagent.members().get(1).copy()}),
                "reagent overlap check covers non-representative group members");
        var removalJson = new java.util.LinkedHashMap<String, Boolean>();
        removalJson.put("sodium_item", MachineRecipeOverlay.matchesRemoval(
                gregtech.api.addon.recipe.MachineRecipeDocuments.removal(
                        gregtech.engine.recipe.data.JsonMaps.object(
                                "{\"map\":\"gt.recipe.bath\",\"item_inputs\":[{\"item\":\"gt6ce:dust_sodiumpersulfate\"}]}")),
                persulfate));
        removalJson.put("sodium_material", MachineRecipeOverlay.matchesRemoval(
                gregtech.api.addon.recipe.MachineRecipeDocuments.removal(
                        gregtech.engine.recipe.data.JsonMaps.object(
                                "{\"map\":\"gt.recipe.bath\",\"item_inputs\":[{\"material\":\"SodiumPersulfate\",\"form\":\"dust\"}]}")),
                persulfate));
        removalJson.put("potassium_item", MachineRecipeOverlay.matchesRemoval(
                gregtech.api.addon.recipe.MachineRecipeDocuments.removal(
                        gregtech.engine.recipe.data.JsonMaps.object(
                                "{\"map\":\"gt.recipe.bath\",\"item_inputs\":[{\"item\":\"gt6ce:dust_potassiumpersulfate\"}]}")),
                persulfate));
        removalJson.put("potassium_material", MachineRecipeOverlay.matchesRemoval(
                gregtech.api.addon.recipe.MachineRecipeDocuments.removal(
                        gregtech.engine.recipe.data.JsonMaps.object(
                                "{\"map\":\"gt.recipe.bath\",\"item_inputs\":[{\"material\":\"PotassiumPersulfate\",\"form\":\"dust\"}]}")),
                persulfate));
        removalJson.put("copper_material", MachineRecipeOverlay.matchesRemoval(
                gregtech.api.addon.recipe.MachineRecipeDocuments.removal(
                        gregtech.engine.recipe.data.JsonMaps.object(
                                "{\"map\":\"gt.recipe.bath\",\"item_inputs\":[{\"material\":\"Copper\",\"form\":\"dust\"}]}")),
                persulfate));
        helper.assertTrue(
                removalJson.get("sodium_item") && removalJson.get("sodium_material"),
                "representative persulfate dust matches removal via both item and material+form");
        helper.assertTrue(
                removalJson.get("potassium_item") && removalJson.get("potassium_material"),
                "non-representative potassium persulfate dust matches removal via both item and material+form");
        helper.assertFalse(
                removalJson.get("copper_material"),
                "unrelated copper dust material+form does not match persulfate bath removal");

        Recipe paper = null;
        for (String field : allWaters) {
            var row = MachineRecipeMaps.Bath.findRecipe(
                    List.of(new ItemStack(Items.SUGAR_CANE)), List.of(DyeProcessingRecipes.fluid(field, 125)), false, 9, 9);
            helper.assertTrue(row != null && row.fluidInputs[0].amount() == 125,
                    "sugar cane bath uses 125 mB for " + field);
            helper.assertTrue(paper == null || row == paper, "all waters share the sugar cane bath row");
            paper = row;
        }

        Recipe cutter = null;
        for (String field : allWaters) {
            var row = MachineRecipeMaps.Cutter.findRecipe(
                    List.of(new ItemStack(Items.GLASS)), List.of(DyeProcessingRecipes.fluid(field, 200)), false, 9, 9);
            helper.assertTrue(row != null && row.durationTicks == 128 && row.fluidInputs[0].amount() == 200,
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

        var coolantId = DyeProcessingRecipes.fluid("Coolant_IC2", 1000).fluid();
        for (String lapis : List.of("Lapis", "Lazurite", "Sodalite")) {
            var oneDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(lapis), 1);
            var twoDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(lapis), 2);
            var distRow = MachineRecipeMaps.Injector.findRecipe(
                    List.of(oneDust.copy()), List.of(DyeProcessingRecipes.fluid("DistW", 1000)), false, 9, 9);
            helper.assertTrue(
                    distRow != null && distRow.fluidTag(0) == null && distRow.fluidOutputs.length == 1
                            && distRow.fluidOutputs[0].fluid() == coolantId
                            && distRow.fluidOutputs[0].amount() == 1000,
                    "IC2 coolant accepts 1 " + lapis + " dust with distilled water");
            Recipe undistilledCoolant = null;
            for (String field : List.of("Water", "MnWtr")) {
                helper.assertTrue(
                        MachineRecipeMaps.Injector.findRecipe(
                                List.of(oneDust.copy()), List.of(DyeProcessingRecipes.fluid(field, 1000)), false, 9, 9)
                                == null,
                        field + " does not receive the 1-dust IC2 coolant discount for " + lapis);
                var row = MachineRecipeMaps.Injector.findRecipe(
                        List.of(twoDust.copy()), List.of(DyeProcessingRecipes.fluid(field, 1000)), false, 9, 9);
                helper.assertTrue(
                        row != null && row.fluidOutputs.length == 1
                                && row.fluidOutputs[0].fluid() == coolantId
                                && row.fluidOutputs[0].amount() == 1000,
                        "IC2 coolant accepts 2 " + lapis + " dust with " + field);
                helper.assertTrue(undistilledCoolant == null || row == undistilledCoolant,
                        "water and mineral water share the 2-dust IC2 coolant row for " + lapis);
                undistilledCoolant = row;
            }
            helper.assertTrue(
                    undistilledCoolant.fluidTag(0) != null
                            && undistilledWaterTag.equals(undistilledCoolant.fluidTag(0).location()),
                    "2-dust IC2 coolant uses undistilled_water for " + lapis);
            helper.assertTrue(
                    MachineRecipeMaps.Injector.findRecipe(
                            List.of(twoDust.copy()), List.of(DyeProcessingRecipes.fluid("DistW", 1000)), false, 9, 9)
                            == distRow,
                    "distilled water always resolves to the 1-dust IC2 coolant row for " + lapis);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void mercuryBathsAndThermalDustUseCanonicalFluids(GameTestHelper helper) {
        var mercury = GTFluids.amount("Mercury", 1);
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
                    .filter(row -> row.fluidInputs()[0].fluid() == mercury.fluid())
                    .toList();
            recipes += rows.size();
            if (!rows.isEmpty()) {
                ores++;
                helper.assertTrue(rows.size() == 2, m.getName() + " mercury bath rows: " + rows.size());
            }
            if (m.getName().equals("Copper")) copperRows = rows;
            if (!selfTagged || rows.isEmpty()) continue;
            helper.assertTrue(
                    rows.stream().anyMatch(row -> row.fluidInputs()[0].amount() == 144 && row.duration() == 144),
                    m.getName() + " whole mercury bath amount/duration");
            helper.assertTrue(
                    rows.stream().anyMatch(row -> row.fluidInputs()[0].amount() == 16 && row.duration() == 16),
                    m.getName() + " tiny mercury bath amount/duration");
        }
        helper.assertTrue(tagged > 0 && ores > 0, "mercury wash flags and eligible ores exist");
        helper.assertTrue(
                recipes == ores * 2,
                "each mercury-washable ore produces whole and tiny bath rows: ores=" + ores + ", recipes=" + recipes);
        long registered = SharedOreWashingRows.owned().stream()
                .filter(row -> row.fluidInputs.length == 1)
                .filter(row -> row.fluidInputs[0] != null && row.fluidInputs[0].fluid() == mercury.fluid())
                .count();
        helper.assertTrue(
                registered == recipes,
                "published mercury bath rows match generated definitions 1:1: expected="
                        + recipes + ", registered=" + registered);
        var silverTiny = GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, GTMaterialRegistry.get("Silver"), 1);
        for (String rubySilver : List.of("Pyrargyrite", "Proustite")) {
            var rubyRows = SharedOreWashingRows.definitions(List.of(GTMaterialRegistry.get(rubySilver))).stream()
                    .filter(row -> row.map() == MachineRecipeMaps.Bath)
                    .filter(row -> row.fluidInputs().length == 1 && !row.fluidInputs()[0].isEmpty())
                    .filter(row -> row.fluidInputs()[0].fluid() == mercury.fluid())
                    .toList();
            helper.assertTrue(rubyRows.size() == 2, rubySilver + " mercury bath rows: " + rubyRows.size());
            for (var row : rubyRows) {
                for (int i = 1; i < row.outputs().length; i++) {
                    helper.assertTrue(
                            row.outputs()[i].is(silverTiny.getItem()),
                            rubySilver + " mercury byproduct must be Silver: " + row.outputs()[i]);
                }
            }
        }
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
                !ambientTiny.isEmpty() && ambientTiny.fluid() == mercury.fluid() && ambientTiny.amount() == 2,
                "mercury centrifuge ambient tiny amount: " + ambientTiny.amount());
        var ambientWhole = SharedPurifiedCentrifugeRows.ambientFluid(mercuryMat, GTValues.U);
        helper.assertTrue(
                !ambientWhole.isEmpty() && ambientWhole.fluid() == mercury.fluid() && ambientWhole.amount() == 144,
                "mercury ambient whole amount: " + ambientWhole.amount());
        for (String name : List.of("Iron", "Titanium")) {
            var dust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name), 1);
            var molten = GTFluids.amount("GenMolten_" + name, 144);
            var match = MachineRecipeMaps.Smelter.findRecipe(List.of(dust), List.of(), false, 1, 0);
            helper.assertTrue(
                    match != null
                            && match.fluidOutputs.length == 1
                            && match.fluidOutputs[0].fluid() == molten.fluid()
                            && match.fluidOutputs[0].amount() == 144,
                    name + " dust smelter lookup must resolve to 144 mB molten output");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodFamiliesKeepTheirWaterCutterRecipes(GameTestHelper helper) {
        for (String name : List.of("Bamboo", "WoodRubber", "Rainbowood", "WoodTreated", "WoodPolished")) {
            var material = GTMaterialRegistry.get(name);
            var rod = GTItems.getStack(MaterialPrefix.stick, material);
            var bolt = GTItems.getStack(MaterialPrefix.bolt, material);
            var longRod = GTItems.getStack(MaterialPrefix.stickLong, material);
            var bolts = MachineRecipeMaps.Cutter.findRecipe(
                    List.of(rod), List.of(DyeProcessingRecipes.fluid("Water", 12)), false, 9, 9);
            var rods = MachineRecipeMaps.Cutter.findRecipe(
                    List.of(longRod), List.of(DyeProcessingRecipes.fluid("Water", 4)), false, 9, 9);
            helper.assertTrue(!bolt.isEmpty() && bolts != null && bolts.itemOutputs[0].is(bolt.getItem())
                            && bolts.itemOutputs[0].getCount() == 4, name + " rod must yield four bolts");
            helper.assertTrue(!rod.isEmpty() && rods != null && rods.itemOutputs[0].is(rod.getItem())
                            && rods.itemOutputs[0].getCount() == 2, name + " long rod must yield two rods");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodDustsStillMakePaper(GameTestHelper helper) {
        var counts = Map.of(MaterialPrefix.dust, 1, MaterialPrefix.dustSmall, 4, MaterialPrefix.dustTiny, 9);
        for (var prefix : counts.keySet()) {
            Recipe paper = null;
            for (String name : List.of("Bamboo", "WoodRubber", "WoodTreated")) {
                var stack = GTItems.getStack(prefix, GTMaterialRegistry.get(name), counts.get(prefix));
                helper.assertTrue(!stack.isEmpty(), name + "/" + prefix.getName() + " must exist");
                var row = MachineRecipeMaps.Bath.findRecipe(
                        List.of(stack), List.of(DyeProcessingRecipes.fluid("Water", 125)), false, 9, 9);
                helper.assertTrue(row != null && row.itemInputs.length == 1 && row.hasItemAlternatives(0)
                                && row.itemChoices(0) != null && !row.itemChoices(0).values().isEmpty()
                                && Arrays.stream(row.itemOutputs).anyMatch(output -> output.is(Items.PAPER)),
                        name + "/" + prefix.getName() + " makes paper via local dust choices");
                helper.assertTrue(paper == null || row == paper, "one paper recipe per dust size");
                helper.assertTrue(row.viewerInputAlternatives(0).stream().anyMatch(choice -> ItemStack.matches(choice, stack)),
                        "viewer includes the required amount of " + stack);
                helper.assertTrue(row.fluidTag(0) != null && row.fluidTag(0).location().equals(RecipeInputGroups.waters().tag()),
                        "the paper recipe keeps the public water tag");
                paper = row;
            }
            for (String name : List.of("PetrifiedWood", "Steeleaf")) {
                var dust = GTItems.getStack(prefix, GTMaterialRegistry.get(name), counts.get(prefix));
                helper.assertTrue(!dust.isEmpty(), name + " dust must exist");
                helper.assertFalse(MachineRecipeMaps.Bath.recipeRows.stream().anyMatch(row -> row.itemInputs.length == 1
                        && row.matchesItemInput(0, dust)
                        && Arrays.stream(row.itemOutputs).anyMatch(output -> output.is(Items.PAPER))),
                        name + " is excluded from paper pulp");
            }
            var representative = paper.itemInputs[0].getItem();
            var alternate = paper.viewerInputAlternatives(0).stream()
                    .filter(choice -> !choice.is(representative)).findFirst().orElseThrow();
            helper.assertTrue(removesBathInput(paper, "item_inputs", Map.of(
                            "item", BuiltInRegistries.ITEM.getKey(alternate.getItem()).toString(), "count", counts.get(prefix))),
                    "removal finds a non-representative paper input");
            helper.assertTrue(removesBathInput(paper, "item_inputs", Map.of("material", "WoodRubber", "form", prefix.getName())),
                    "removal resolves a paper input by material and form");
            helper.assertFalse(removesBathInput(paper, "item_inputs", Map.of("material", "Steeleaf", "form", prefix.getName())),
                    "removal rejects unrelated dust");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void bathConversionsAndPlanksKeepTheirAlternatives(GameTestHelper helper) {
        var diamond = BathMaterialRecipes.INSTANCE.entries().stream()
                .filter(entry -> entry.id().equals("convert/netherizeddiamond/gem/molten.netherite"))
                .findFirst().orElseThrow().recipe();
        var gems = diamond.viewerInputAlternatives(0);
        helper.assertTrue(
                diamond.hasItemAlternatives(0)
                        && diamond.itemChoices(0) != null
                        && !diamond.itemChoices(0).values().isEmpty()
                        && gems.size() >= 2,
                "diamond gem alternatives are local without a single private tag");
        for (var gem : gems) {
            helper.assertTrue(MachineRecipeMaps.Bath.findRecipe(List.of(gem), List.of(diamond.fluidInputs[0]), false, 9, 9) == diamond,
                    "molten netherite accepts " + gem);
        }
        var oil = DyeProcessingRecipes.fluid("Oil_Lin", 100);
        var oak = MachineRecipeMaps.Bath.findRecipe(List.of(new ItemStack(Items.OAK_PLANKS)), List.of(oil), false, 9, 9);
        var birch = MachineRecipeMaps.Bath.findRecipe(List.of(new ItemStack(Items.BIRCH_PLANKS)), List.of(oil), false, 9, 9);
        var treated = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("WoodTreated"), 1);
        helper.assertTrue(oak != null && oak == birch && oak.hasItemAlternatives(0)
                        && oak.itemChoices(0) != null && oak.itemChoices(0).values().size() >= 2
                        && oak.fluidTag(0) != null
                        && ItemStack.matches(oak.itemOutputs[0], treated), "plank species share a treated wood recipe");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline")
    public static void generifierDisplayOnlyYieldsToRunnableStaticRows(GameTestHelper helper) {
        var map = MachineRecipeMaps.Generifier;
        var input = GTItems.getCreativeStack(MaterialPrefix.dust, Materials.Ruby);
        var sapphire = GTItems.getCreativeStack(MaterialPrefix.dust, Materials.Sapphire);
        var override = RecipeBuilder.of(0, 1)
                .itemInputs(input)
                .itemOutputs(new ItemStack(Items.REDSTONE))
                .build()
                .withItemInputGuard(0, stack -> stack.getCount() > 1);
        map.add(override);
        try {
            var displayed = GenerifierRecipeFamily.displayRow(input);
            var actual = map.findRecipe(List.of(input), List.of(), false, 1, 1);
            helper.assertTrue(displayed != null && actual != null && !sapphire.isEmpty()
                            && ItemStack.matches(displayed.getOutput(0), sapphire)
                            && ItemStack.matches(actual.getOutput(0), sapphire),
                    "guarded override hid the single-dust conversion: display=" + displayed + ", machine=" + actual);
            var pair = input.copyWithCount(2);
            var winner = map.findRecipe(List.of(pair), List.of(), false, 1, 1);
            helper.assertTrue(winner == override && GenerifierRecipeFamily.displayRow(pair) == null,
                    "runnable static conversion must take precedence, got " + winner);
        } finally {
            map.unlink(override);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void treatedPipesMatchGenerifierDisplayAndAdmission(GameTestHelper helper) {
        var map = MachineRecipeMaps.Generifier;
        var displayed = new java.util.HashMap<net.minecraft.world.item.Item, ItemStack>();
        map.visitDisplayRows((row, index) -> {
            if (row.itemInputs.length == 1 && row.itemOutputs.length == 1 && row.fluidInputs.length == 0)
                displayed.put(row.itemInputs[0].getItem(), row.itemOutputs[0]);
        });
        for (var size : List.of("tiny", "small", "medium", "large", "huge", "quadruple", "nonuple")) {
            var pipe = new ItemStack(Mc.item(Mc.gregtechId("pipe_" + size + "_wood")));
            var oil = DyeProcessingRecipes.fluid("Oil_Creosote", 10_000);
            var bath = MachineRecipeMaps.Bath.findRecipe(List.of(pipe), List.of(oil), false, 9, 9);
            helper.assertTrue(bath != null, "missing treatment for " + size);
            var treated = bath.getOutput(0);
            helper.assertTrue(treated.is(Mc.item(Mc.gregtechId("pipe_" + size + "_treated_wood")))
                            && map.containsInput(treated),
                    "generifier must accept the actual bath output for " + size);
            var row = map.findRecipe(List.of(treated), List.of(), true, 1, 1);
            helper.assertTrue(row != null && ItemStack.matches(row.getOutput(0), pipe)
                            && ItemStack.matches(displayed.getOrDefault(treated.getItem(), ItemStack.EMPTY), pipe),
                    "display and machine must return the same untreated pipe for " + size);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodPelletsKeepYieldAndGlueCost(GameTestHelper helper) {
        var pellet = Mc.item(Mc.gregtechId("wood_pellet"));
        var yields = Map.of("Wood", 1, "Bark", 1);
        for (var entry : yields.entrySet()) {
            var powder = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(entry.getKey()), 1);
            helper.assertTrue(!powder.isEmpty(), entry.getKey() + " dust must exist");
            int count = entry.getValue();
            var glue = DyeProcessingRecipes.fluid("Glue", 25 * count);
            var row = MachineRecipeMaps.Mixer.findRecipe(List.of(powder), List.of(glue), false, 9, 9);
            helper.assertTrue(row != null && row.hasItemAlternatives(0)
                            && row.itemChoices(0) != null && !row.itemChoices(0).values().isEmpty()
                            && row.itemOutputs[0].is(pellet)
                            && row.itemOutputs[0].getCount() == count && row.fluidInputs[0].amount() == glue.amount(),
                    entry.getKey() + " makes " + count + " pellets with " + glue.amount() + " mB glue");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void foamColourAndBatchSizeUseTheExactRockGroup(GameTestHelper helper) {
        var stones = ItemTags.create(Mc.gregtechId("stone_dusts"));
        for (int scale : List.of(1, 4)) {
            var sand = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Glass"), 2 * scale);
            var clay = GTItems.getStack(scale == 1 ? MaterialPrefix.dustSmall : MaterialPrefix.dust,
                    GTMaterialRegistry.get("Clay"), 1);
            var water = DyeProcessingRecipes.fluid("Water", 1000 * scale);
            for (var entry : Map.of("Talc", "CFoam", "Marble", "CFoam_Dyed_White", "Deepslate", "CFoam_Dyed_Black").entrySet()) {
                var rock = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(entry.getKey()), 6 * scale);
                helper.assertTrue(rock.is(stones), "the public stone dust tag still includes " + rock);
                var row = MachineRecipeMaps.Mixer.findRecipe(List.of(rock, sand, clay), List.of(water), false, 9, 9);
                var expected = DyeProcessingRecipes.fluid(entry.getValue(), water.amountInt());
                helper.assertTrue(row != null && row.hasItemAlternatives(0) && row.hasItemAlternatives(1)
                                && row.hasItemAlternatives(2) && row.itemChoices().values().stream().allMatch(group -> group.tags().isEmpty())
                                && row.fluidOutputs[0].fluid() == expected.fluid()
                                && row.fluidOutputs[0].amount() == expected.amount(),
                        rock + " and " + water.amount() + " mB water produce " + entry.getValue());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void petrifyingSlabsRequiresNineOfOneSpecies(GameTestHelper helper) {
        var water = List.of(DyeProcessingRecipes.fluid("MnWtr", 500));
        var expected = GTItems.getStack(MaterialPrefix.rockGt, GTMaterialRegistry.get("PetrifiedWood"), 2);
        var maple = new ItemStack(Mc.item(Mc.gregtechId("slab_maple")), 9);
        var hazel = new ItemStack(Mc.item(Mc.gregtechId("slab_hazel")), 9);
        for (var slabs : List.of(maple, hazel)) {
            var row = MachineRecipeMaps.Injector.findRecipe(List.of(slabs), water, false, 9, 9);
            helper.assertTrue(row != null && row.hasItemAlternatives(0)
                            && row.itemChoices(0) != null && row.itemChoices(0).tags().isEmpty()
                            && ItemStack.matches(row.itemOutputs[0], expected),
                    slabs + " petrify into two rocks via local slab choices");
        }
        helper.assertTrue(MachineRecipeMaps.Injector.findRecipe(
                List.of(maple.copyWithCount(5), hazel.copyWithCount(4)), water, false, 9, 9) == null,
                "different slab species must not combine into one batch");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void privateGroupsStayOutOfRegistriesAndPanelDyeingKeepsEveryChoice(GameTestHelper helper) {
        var panel = new ItemStack(Mc.item(Mc.gregtechId("panel_concrete_white")));
        var red = Mc.item(Mc.gregtechId("panel_concrete_red"));
        Recipe dyeing = null;
        for (String field : List.of("Dye_Water_Red", "Dye_Flower_Red", "Dye_Chemical_Red")) {
            var dye = DyeProcessingRecipes.fluid(field, 1);
            var row = MachineRecipeMaps.Bath.findRecipe(List.of(panel), List.of(dye), false, 9, 9);
            helper.assertTrue(row != null && row.hasFluidAlternatives(0) && row.itemOutputs[0].is(red),
                    field + " dyes the concrete panel red");
            helper.assertTrue(
                    row.fluidChoices(0) != null && row.fluidChoices(0).tags().isEmpty(),
                    "dye alternatives stay local to the recipe without publishing global fluid tags");
            helper.assertTrue(row.itemTag(0) != null && row.itemTag(0).location().equals(Mc.gregtechId("panels/concrete")),
                    "panel family remains a public tag");
            helper.assertTrue(dyeing == null || row == dyeing, "all three dyes resolve to the same recipe");
            helper.assertTrue(row.viewerFluidInputAlternatives(0).stream()
                            .anyMatch(choice -> choice.fluid() == dye.fluid() && choice.amount() == 1),
                    "viewer includes 1 mB of " + field);
            helper.assertTrue(removesBathInput(row, "fluid_inputs", Map.of(
                            "fluid", BuiltInRegistries.FLUID.getKey(dye.fluid()).toString())),
                    "removal finds " + field);
            dyeing = row;
        }
        helper.assertFalse(removesBathInput(dyeing, "fluid_inputs", Map.of("fluid", "minecraft:water")),
                "removal by plain water cannot match a dye input");
        helper.succeed();
    }

    private static void assertViewerContainsDistinctWaters(
            GameTestHelper helper, Recipe recipe, List<String> waterFields, String label) {
        var alternatives = recipe.viewerFluidInputAlternatives(0);
        var seen = new HashSet<Fluid>();
        for (var alt : alternatives) {
            helper.assertTrue(
                    !alt.isEmpty() && seen.add(alt.fluid()),
                    label + " viewer fluid alternatives must be non-empty and deduplicated: " + alternatives);
        }
        for (String field : waterFields) {
            var expected = DyeProcessingRecipes.fluid(field, 900).fluid();
            helper.assertTrue(
                    seen.contains(expected),
                    label + " viewer fluid alternatives must include " + field);
        }
    }

    private static boolean removesBathInput(Recipe recipe, String field, Map<String, ?> input) {
        return MachineRecipeOverlay.matchesRemoval(
                MachineRecipeDocuments.removal(Map.of("map", "gt.recipe.bath", field, List.of(input))), recipe);
    }

    private static boolean sameInputs(Recipe row, Recipe expected) {
        return row.itemInputs.length == 1 && row.fluidInputs.length == 1
                && ItemStack.matches(row.itemInputs[0], expected.itemInputs[0])
                && row.fluidInputs[0].fluid() == expected.fluidInputs[0].fluid()
                && row.fluidInputs[0].amount() == expected.fluidInputs[0].amount();
    }
}

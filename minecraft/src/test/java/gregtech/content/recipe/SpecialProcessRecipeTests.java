package gregtech.content.recipe;

import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.material.SpecialProcessMethods;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.ItemMaterialRuntimeFacts;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.testcompat.TestGameCompat;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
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

        var tinyCopper = GTItems.getStack(MaterialPrefix.crushedTiny, copper, 1);
        Recipe tinyPersulfate = null;
        Recipe persulfate = null;
        for (String salt : List.of("SodiumPersulfate", "PotassiumPersulfate")) {
            var tinyReagent = GTItems.getStack(MaterialPrefix.dustTiny, GTMaterialRegistry.get(salt), 1);
            var tinyRow = MachineRecipeMaps.Bath.findRecipe(
                    List.of(tinyCopper.copy(), tinyReagent), List.of(DyeProcessingRecipes.fluid("Water", 100)), false, 9, 9);
            helper.assertTrue(tinyRow != null, "tiny copper bath accepts one dustTiny of " + salt + " and 100 mB water");
            helper.assertTrue(tinyPersulfate == null || tinyRow == tinyPersulfate,
                    "both tiny persulfate salts resolve the same bath row");
            tinyPersulfate = tinyRow;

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
        var mercury = GTFluids.amount("Mercury", 144);
        helper.assertTrue(mercury != null && !mercury.isEmpty(), "mercury must be registered");
        var owned = SharedOreWashingRows.owned();
        var copperCrushed = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get("Copper"), 1);
        var goldTiny = GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, GTMaterialRegistry.get("Gold"), 1);
        var copperBath = MachineRecipeMaps.Bath.findRecipe(List.of(copperCrushed), List.of(mercury), false, 9, 9);
        helper.assertTrue(
                copperBath != null && owned.contains(copperBath) && copperBath.itemOutputs.length == 6
                        && copperBath.itemOutputs[1].is(goldTiny.getItem()),
                "Copper mercury bath publishes through SharedOreWashingRows with Gold byproduct");
        var silverTiny = GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, GTMaterialRegistry.get("Silver"), 1);
        for (String rubySilver : List.of("Pyrargyrite", "Proustite")) {
            var crushed = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get(rubySilver), 1);
            var bath = MachineRecipeMaps.Bath.findRecipe(List.of(crushed), List.of(mercury), false, 9, 9);
            helper.assertTrue(
                    bath != null && owned.contains(bath) && bath.itemOutputs.length == 6
                            && bath.itemOutputs[1].is(silverTiny.getItem()),
                    rubySilver + " mercury bath publishes through SharedOreWashingRows with Silver byproduct");
        }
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
    public static void generifierAdmitsCosmeticRenameAndRejectsNonCosmeticOrStoredStacks(GameTestHelper helper) {
        var map = MachineRecipeMaps.Generifier;
        var cases = List.of(
                Map.entry(
                        GTItems.getCreativeStack(MaterialPrefix.dust, Materials.Ruby),
                        GTItems.getCreativeStack(MaterialPrefix.dust, Materials.Sapphire)),
                Map.entry(
                        new ItemStack(Mc.item(Mc.gregtechId("pipe_small_treated_wood"))),
                        new ItemStack(Mc.item(Mc.gregtechId("pipe_small_wood")))));
        for (var entry : cases) {
            var input = entry.getKey();
            var expected = entry.getValue();
            helper.assertTrue(!input.isEmpty() && !expected.isEmpty(), "generifier test pair must exist");
            var displayed = GenerifierRecipeFamily.displayRow(input);
            helper.assertTrue(
                    displayed != null && ItemStack.matches(displayed.getOutput(0), expected),
                    "displayRow must remain intact for " + input);

            var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
            anvil.getSlot(0).set(input.copy());
            anvil.setItemName("Lucky");
            var renamed = anvil.getSlot(2).getItem().copy();
            helper.assertTrue(
                    renamed.is(input.getItem()) && StackData.hasOnlyCosmeticData(renamed),
                    "anvil rename must remain cosmetic-only for " + input);
            var renamedRow = map.findRecipe(List.of(renamed), List.of(), false, 1, 1);
            helper.assertTrue(
                    map.containsInput(renamed)
                            && renamedRow != null
                            && renamedRow.matchesItemInput(0, renamed)
                            && ItemStack.matches(renamedRow.getOutput(0), expected),
                    "generifier must admit purely anvil-renamed stack: " + renamed);

            var customNbt = input.copy();
            StackData.putInt(customNbt, "custom_tag", 1);
            helper.assertTrue(
                    !StackData.hasOnlyCosmeticData(customNbt) && !ItemMaterialRegistry.hasStoredContents(customNbt),
                    "custom data fixture must isolate non-cosmetic guard: " + customNbt);
            helper.assertFalse(
                    map.containsInput(customNbt),
                    "generifier admission must reject non-cosmetic custom data: " + customNbt);
            helper.assertTrue(
                    map.findRecipe(List.of(customNbt), List.of(), false, 1, 1) == null,
                    "generifier lookup must reject non-cosmetic custom data: " + customNbt);
            helper.assertFalse(
                    renamedRow.matchesItemInput(0, customNbt),
                    "generifier input guard must reject non-cosmetic custom data: " + customNbt);

            var storedOnly = renamed.copy();
            helper.assertTrue(
                    StackData.hasOnlyCosmeticData(storedOnly) && !ItemMaterialRegistry.hasStoredContents(storedOnly),
                    "baseline cosmetic stack must not report stored contents: " + storedOnly);
            var previousPolicy = new ItemMaterialRuntimeFacts.StoredContentsPolicy[1];
            previousPolicy[0] = ItemMaterialRuntimeFacts.install(new ItemMaterialRuntimeFacts.StoredContentsPolicy() {
                @Override
                public boolean hasStoredContents(ItemStack stack) {
                    var previous = previousPolicy[0];
                    return ItemStack.matches(stack, storedOnly)
                            || (previous != null && previous.hasStoredContents(stack));
                }

                @Override
                public boolean hasInvalidPayload(ItemStack stack) {
                    var previous = previousPolicy[0];
                    return previous != null && previous.hasInvalidPayload(stack);
                }

                @Override
                public ItemMaterialRuntimeFacts.Durability compositionDurability(ItemStack stack) {
                    var previous = previousPolicy[0];
                    return previous == null ? null : previous.compositionDurability(stack);
                }
            });
            try {
                helper.assertTrue(
                        StackData.hasOnlyCosmeticData(storedOnly) && ItemMaterialRegistry.hasStoredContents(storedOnly),
                        "stored-contents fixture must remain cosmetic-only: " + storedOnly);
                helper.assertTrue(
                        map.containsInput(input),
                        "generifier must keep admitting unmarked stacks while stored-contents policy is active: "
                                + input);
                helper.assertFalse(
                        map.containsInput(storedOnly),
                        "generifier admission must reject cosmetic-only stack with stored contents: " + storedOnly);
                helper.assertTrue(
                        map.findRecipe(List.of(storedOnly), List.of(), false, 1, 1) == null,
                        "generifier lookup must reject cosmetic-only stack with stored contents: " + storedOnly);
                helper.assertFalse(
                        renamedRow.matchesItemInput(0, storedOnly),
                        "generifier input guard must reject cosmetic-only stack with stored contents: " + storedOnly);
            } finally {
                ItemMaterialRuntimeFacts.install(previousPolicy[0]);
            }
            helper.assertTrue(
                    !ItemMaterialRegistry.hasStoredContents(storedOnly) && map.containsInput(storedOnly),
                    "restored stored-contents policy must re-admit cosmetic-only stack: " + storedOnly);

            var stored = input.copy();
            var items = new ListTag();
            items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), helper.getLevel().registryAccess()));
            StackData.update(stored, tag -> tag.put("Items", items));
            helper.assertTrue(ItemMaterialRegistry.hasStoredContents(stored), "test stack must carry stored contents");
            helper.assertFalse(
                    map.containsInput(stored),
                    "generifier admission must reject stacks with stored contents: " + stored);
            helper.assertTrue(
                    map.findRecipe(List.of(stored), List.of(), false, 1, 1) == null,
                    "generifier lookup must reject stacks with stored contents: " + stored);
            helper.assertFalse(
                    renamedRow.matchesItemInput(0, stored),
                    "generifier input guard must reject stacks with stored contents: " + stored);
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

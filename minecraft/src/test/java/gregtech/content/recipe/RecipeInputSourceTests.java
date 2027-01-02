package gregtech.content.recipe;

import com.google.gson.JsonElement;
import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.MaterialUnitSources;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.GTFluids;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeInputSourceTests {
    private RecipeInputSourceTests() {}

    private static ItemStack gt(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Mc.gregtechId(id)).orElseThrow());
    }

    private static Ingredient slot(GameTestHelper helper, String id, int slot) {
        var row = Objects.requireNonNull(
                RecipeLookupCompat.byKey(helper.getLevel().getRecipeManager(), ResourceLocation.parse(id)),
                "missing recipe " + id);
        return row.getIngredients().get(slot);
    }

    private static boolean isLocalItemChoice(Ingredient ingredient) {
        return isItemOnlyJson(CraftingRecipeCompat.ingredientToJson(ingredient));
    }

    private static boolean isItemOnlyJson(JsonElement element) {
        if (element.isJsonObject()) {
            var obj = element.getAsJsonObject();
            return obj.has("item") && !obj.has("tag");
        }
        if (element.isJsonArray()) {
            var array = element.getAsJsonArray();
            if (array.isEmpty()) return false;
            for (var child : array) {
                if (!child.isJsonObject()) return false;
                var obj = child.getAsJsonObject();
                if (!obj.has("item") || obj.has("tag")) return false;
            }
            return true;
        }
        return false;
    }

    private static boolean sameStacks(List<ItemStack> left, List<ItemStack> right) {
        if (left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!ItemStack.matches(left.get(i), right.get(i))) return false;
        }
        return true;
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void craftingChoicesStayLocalAndKeepExistingRecipeIds(GameTestHelper helper) {
        var piston = slot(helper, "minecraft:piston", 4);
        helper.assertTrue(isLocalItemChoice(piston), "piston ingot slot uses a local item choice list");
        var pistonSeen = new HashSet<Item>();
        for (var candidate : piston.getItems()) {
            helper.assertTrue(
                    !candidate.isEmpty() && !candidate.is(Items.BARRIER),
                    "piston ingot candidate must be a valid registered item: " + candidate);
            helper.assertTrue(
                    pistonSeen.add(candidate.getItem()),
                    "piston ingot slot must not contain duplicate items: " + candidate);
        }
        helper.assertTrue(
                pistonSeen.size() >= 2
                        && piston.test(new ItemStack(Items.IRON_INGOT))
                        && piston.test(gt("ingot_bronze"))
                        && piston.test(gt("ingot_invar"))
                        && !piston.test(gt("dust_iron"))
                        && !piston.test(gt("plate_iron"))
                        && !piston.test(new ItemStack(Items.COPPER_INGOT)),
                "piston accepts registered unified piston metals and rejects non-ingot or excluded ingots");

        var gear = slot(helper, "gt6ce:engines/engine_diesel_steel", 6);
        helper.assertTrue(
                CraftingRecipeCompat.ingredientToJson(gear).isJsonArray()
                        && gear.test(gt("gear_gt_steel"))
                        && gear.test(gt("gear_gt_knightmetal"))
                        && !gear.test(gt("gear_gt_bronze")),
                "diesel engine preserves both gear tags as a local union");

        var wire = slot(helper, "gt6ce:long_distance/long_dist_wire_zpm", 4);
        helper.assertTrue(
                isLocalItemChoice(wire)
                        && wire.test(gt("wire_16_steel"))
                        && !wire.test(gt("wire_16_copper"))
                        && wire.getItems().length > 0
                        && Arrays.stream(wire.getItems()).noneMatch(item -> item.is(Items.BARRIER) || item.isEmpty()),
                "an absent optional wire cannot invalidate the existing local wire choice");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void recyclingDoesNotAdvertiseOtherPaletteItems(GameTestHelper helper) {
        var legacy = gt("concrete");
        var red = gt("concrete_red");
        var map = MachineRecipeMaps.Shredder;
        var row = map.findRecipe(List.of(legacy), List.of(), false, 1, 0);
        helper.assertTrue(row != null && !row.matchesItemInput(0, red)
                        && row.viewerInputAlternatives(0).stream().noneMatch(item -> item.is(red.getItem())),
                "the legacy palette row must not advertise a different physical input");
        var colored = map.findRecipe(List.of(red), List.of(), false, 1, 0);
        helper.assertTrue(colored != null && colored.itemInputs[0].is(red.getItem()),
                "the colored variant owns its recovery");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void thermalFoldingPreservesCompetingAddonBatches(GameTestHelper helper) {
        var map = new RecipeMap(RecipeMapSpec.builder("gt.test.smelter.batches", "Smelter", "textures/gui/test")
                .items(1, 1, 0).fluids(1, 1, 0).minimumInputs(1).build());
        var owned = new ArrayList<MaterialUnitRecipe>();
        try {
            var api = AddonRecipes.map(map.internalName);
            var dust = gt("dust_iron");
            var pair = dust.copyWithCount(2);
            var iron = GTFluids.amount("GenMolten_Iron", 144);
            var doubleBatch = api.add(AddonRecipes.Line.builder().itemInputs(pair)
                    .fluidOutputs(AddonFluidStack.of(iron.fluid(), 288)).duration(36).energyPerTick(16).build());
            var singleBatch = api.add(AddonRecipes.Line.builder().itemInputs(dust)
                    .fluidOutputs(AddonFluidStack.of(iron.fluid(), 144)).duration(20).energyPerTick(16).build());
            helper.assertTrue(doubleBatch != null && singleBatch != null
                            && doubleBatch.equals(api.find(List.of(pair), List.of(), false, 1, 1))
                            && singleBatch.equals(api.find(List.of(dust), List.of(), false, 1, 1)),
                    "both addon batches must run before thermal folding");

            var titanium = gt("dust_titanium");
            var melt = GTFluids.amount("GenMolten_Titanium", 144);
            helper.assertTrue(api.add(AddonRecipes.Line.builder().itemInputs(titanium)
                            .fluidOutputs(AddonFluidStack.of(melt.fluid(), 144)).duration(31).energyPerTick(16).build()) != null,
                    "uncontested titanium recovery must register");
            var thermal = new MoltenMetalUnitRecipes(map);
            thermal.add(dust, iron, 64, 16, stack -> true);
            thermal.publish(owned);

            var one = map.findRecipe(List.of(dust), List.of(), false, 1, 1);
            var two = map.findRecipe(List.of(pair), List.of(), false, 1, 1);
            helper.assertTrue(one != null && one.durationTicks == 20 && one.fluidOutputs[0].amount() == 144
                            && two != null && two.durationTicks == 36 && two.fluidOutputs[0].amount() == 288,
                    "folding must keep both costs and yields, got " + one + " and " + two);
            var simple = map.findRecipe(List.of(titanium), List.of(), false, 1, 1);
            helper.assertTrue(simple != null && simple.durationTicks == 31 && simple.fluidOutputs[0].equals(melt)
                            && owned.size() == 1 && owned.get(0).template.materialInputDisplay(0).alternatives()
                                    .stream().anyMatch(stack -> stack.is(titanium.getItem())),
                    "only uncontested titanium should have a unit page: " + owned);
        } finally {
            owned.forEach(MaterialUnitRecipe::remove);
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void unitPagesFollowPublishedSourcesAndMachineLookup(GameTestHelper helper) {
        var entries = MaterialUnitSources.entries();
        var signalum = gt("unit_signalum").getItem();
        var mold = gt("extruder_shape_block");
        var page = entries.stream().filter(entry -> entry.unit().is(signalum)
                        && entry.molds().stream().anyMatch(stack -> stack.is(mold.getItem())))
                .findFirst().orElseThrow();
        var row = MachineRecipeMaps.Extruder.recipeRows.stream()
                .filter(recipe -> recipe.enabled && !recipe.hidden && recipe.materialInputDisplay(0) != null
                        && recipe.itemInputs[0].is(signalum) && recipe.itemInputs[1].is(mold.getItem()))
                .findFirst().orElseThrow();
        var publishedSources = MachineRecipeMaps.Extruder.viewerMaterialInputs(row, row.materialInputDisplay(0));
        helper.assertTrue(
                !page.members().isEmpty() && sameStacks(page.members(), publishedSources),
                "navigation exposes the published extruder source set");
        for (String form : List.of("ingot", "bolt", "screw", "nugget", "dust_tiny")) {
            var input = gt(form + "_signalum");
            var match = MachineRecipeMaps.Extruder.findRecipe(
                    List.of(input.copyWithCount(64), mold), List.of(), false, 2, 9);
            boolean shown = page.members().stream().anyMatch(stack -> stack.is(input.getItem()));
            helper.assertTrue(shown == form.equals("ingot") && shown == (match != null),
                    "block mold and viewer disagree about " + form);
        }
        var aluminium = gt("unit_aluminium").getItem();
        var chest = gt("chest_aluminium");
        var molten = MachineRecipeMaps.Smelter.findRecipe(List.of(chest), List.of(), false, 1, 0);
        helper.assertTrue(molten != null && molten.fluidOutputs[0].amount() == 720,
                "an aluminium chest still yields 720 mB");
        var named = chest.copy();
        Mc.setCustomName(named, net.minecraft.network.chat.Component.literal("Lucky"));
        var namedMelt = MachineRecipeMaps.Smelter.findRecipe(List.of(named), List.of(), false, 1, 0);
        helper.assertTrue(namedMelt != null && namedMelt.durationTicks == molten.durationTicks
                        && namedMelt.fluidOutputs[0].amount() == 720,
                "a custom name changes neither thermal recovery amount nor cost");
        var loaded = named.copy();
        gregtech.bridge.stack.StackData.update(loaded, data -> data.put("Items", new net.minecraft.nbt.ListTag()));
        helper.assertTrue(!molten.matchesItemInput(0, loaded) && !namedMelt.matchesItemInput(0, loaded)
                        && MachineRecipeMaps.Smelter.findRecipe(List.of(loaded), List.of(), false, 1, 0) == null,
                "thermal recovery rechecks storage on every stack even after batch resolution");
        helper.assertTrue(entries.stream().anyMatch(entry -> entry.family().equals("smeltable")
                        && entry.unit().is(aluminium)
                        && entry.members().stream().anyMatch(stack -> stack.is(chest.getItem()))),
                "recovery inputs published after tag binding appear in the viewer");
        helper.succeed();
    }
}

package gregtech.content.recipe;

import gregtech.compat.common.MaterialUnitSources;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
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

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void craftingChoicesStayLocalAndKeepExistingRecipeIds(GameTestHelper helper) {
        var unwanted = BuiltInRegistries.ITEM.getTagNames().map(key -> key.location().toString())
                .filter(id -> id.startsWith("gt6ce:engines/") || id.startsWith("gt6ce:long_distance/")
                        || id.startsWith("gt6ce:extrudable/") || id.startsWith("gt6ce:smeltable/")
                        || id.equals("gt6ce:technology/piston_ingots"))
                .toList();
        helper.assertTrue(unwanted.isEmpty(), "unexpected global inputs " + unwanted);
        var piston = slot(helper, "minecraft:piston", 4);
        helper.assertTrue(piston.test(new ItemStack(Items.IRON_INGOT)) && piston.test(gt("ingot_bronze"))
                        && !piston.test(gt("dust_iron")) && piston.getItems().length == 12,
                "piston accepts the twelve registered, unified metals");
        var gear = slot(helper, "gt6ce:engines/engine_diesel_steel", 6);
        helper.assertTrue(gear.test(gt("gear_gt_steel")) && gear.test(gt("gear_gt_knightmetal"))
                        && !gear.test(gt("gear_gt_bronze")),
                "diesel engine preserves both gear tags");
        var wire = slot(helper, "gt6ce:long_distance/long_dist_wire_zpm", 4);
        helper.assertTrue(wire.test(gt("wire_16_steel")) && !wire.test(gt("wire_16_copper"))
                        && Arrays.stream(wire.getItems()).noneMatch(item -> item.is(Items.BARRIER) || item.isEmpty()),
                "an absent optional wire cannot invalidate the existing wire");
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
        helper.assertTrue(page.members() == row.materialInputDisplay(0).alternatives(),
                "navigation reuses the published source set");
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
        helper.assertTrue(entries.stream().anyMatch(entry -> entry.family().equals("smeltable")
                        && entry.unit().is(aluminium)
                        && entry.members().stream().anyMatch(stack -> stack.is(chest.getItem()))),
                "recovery inputs published after tag binding appear in the viewer");
        helper.succeed();
    }
}

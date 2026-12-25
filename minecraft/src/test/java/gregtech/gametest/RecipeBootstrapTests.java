package gregtech.gametest;

import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.CrucibleDisplayItems;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@EventBusSubscriber(modid = "gt6ce")
*///?} else {
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@EventBusSubscriber(modid = "gt6ce", bus = EventBusSubscriber.Bus.MOD)
//?}
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeBootstrapTests implements GregTechAddon {
    private static final String CENTRIFUGE = "gt.recipe.centrifuge";
    private static volatile List<Item> visibleAtCallback;
    private static volatile List<Item> visibleBeforeLoadCompleteWork;

    @SubscribeEvent
    public static void register(FMLConstructModEvent event) {
        GregTechAddons.register(new RecipeBootstrapTests());
    }

    @Override public String id() { return "gt6ce_api_test"; }

    @Override public void onRecipesReady(Context context) {
        visibleAtCallback = visibleInputs();
        StructureApiTestAddon.registerRecipes();
    }

    @SubscribeEvent
    public static void loadComplete(FMLLoadCompleteEvent event) {
        visibleBeforeLoadCompleteWork = visibleInputs();
    }

    private static List<Item> visibleInputs() {
        var map = AddonRecipes.map(CENTRIFUGE);
        return inputs().stream().filter(item -> find(map, item) != null).toList();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void centrifugeRowsAppearAfterAddonCallbacks(GameTestHelper helper) {
        helper.assertTrue(List.of(Items.MAGMA_CREAM).equals(visibleAtCallback),
                "Expected only the common-setup magma cream row during onRecipesReady, got " + visibleAtCallback);
        helper.assertTrue(visibleAtCallback.equals(visibleBeforeLoadCompleteWork),
                "Unexpected centrifuge inputs before load-complete work ran: " + visibleBeforeLoadCompleteWork);
        var map = AddonRecipes.map(CENTRIFUGE);
        for (Item input : inputs()) {
            var row = find(map, input);
            helper.assertTrue(row != null, "Missing centrifuge row after load complete for " + input);
            helper.assertTrue(map.collision(row) != null, "Expected default priority for " + input);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void addonEggRowKeepsPrecedence(GameTestHelper helper) {
        var builtin = find(AddonRecipes.map(CENTRIFUGE), Items.EGG);
        helper.assertTrue(builtin != null, "Missing built-in egg recipe");
        // Replay addon-first registration with identical and differing conditions on isolated maps.
        checkEggRegistration(helper, builtin, 64, false);
        checkEggRegistration(helper, builtin, 65, true);
        helper.succeed();
    }

    private static void checkEggRegistration(GameTestHelper helper, AddonRecipes.Line builtin,
                                             int addonDuration, boolean expectBoth) {
        var scratch = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.egg", "Test", "textures/gui/test")
                .items(1, 3, 1).build());
        try {
            var map = AddonRecipes.map(scratch.internalName);
            var addon = map.add(AddonRecipes.Line.builder()
                    .itemInputs(new ItemStack(Items.EGG))
                    .itemOutputs(new ItemStack(Items.DIRT), new ItemStack(Items.STONE), new ItemStack(Items.CLAY_BALL))
                    .duration(addonDuration).energyPerTick(16).build());
            helper.assertTrue(addon != null, "The addon must be able to register its egg recipe first");
            helper.assertTrue((map.add(builtin) != null) == expectBoth,
                    "Unexpected built-in egg registration result for addon duration " + addonDuration);
            helper.assertTrue(addon.equals(find(map, Items.EGG)), "Equal priority must keep the earlier addon row");
        } finally {
            RecipeMap.unregister(scratch);
        }
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void crucibleAlloyingDisplayUsesRequiredTemperature(GameTestHelper helper) {
        List<Recipe> displayRows = new ArrayList<>();
        for (Recipe row : MachineRecipeMaps.CrucibleAlloying.allRecipes()) {
            displayRows.add(row);
        }
        int checked = 0;
        for (CrucibleReactions.Reaction reaction : CrucibleReactions.allRecipes()) {
            if (reaction.yield() <= 0 || reaction.yield() > 64) continue;
            List<ItemStack> expectedInputs = new ArrayList<>();
            boolean complete = true;
            for (CrucibleReactions.Part part : reaction.parts()) {
                if (part.ratio() > 64) {
                    complete = false;
                    break;
                }
                ItemStack stack = CrucibleDisplayItems.units(part.material(), (int) part.ratio());
                if (stack.isEmpty()) {
                    complete = false;
                    break;
                }
                expectedInputs.add(stack);
            }
            if (!complete || expectedInputs.isEmpty()) continue;
            ItemStack expectedOutput = CrucibleDisplayItems.units(reaction.output(), (int) reaction.yield());
            if (expectedOutput.isEmpty()) continue;
            int expectedTemp = reaction.requiredTemperature();
            boolean matched = displayRows.stream().anyMatch(row -> matchesDisplayRow(row, expectedInputs, expectedOutput, expectedTemp));
            helper.assertTrue(
                    matched,
                    "Missing CrucibleAlloying display row for " + reaction.output().getName() + " at " + expectedTemp
                            + " K");
            checked++;
        }
        helper.assertTrue(checked > 0, "Expected registered crucible alloying display rows");

        // Representative regression cases including multi-recipe Constantan (Cu 1542 K vs Annealed Copper 1728 K).
        helper.assertTrue(
                Set.of(1542L, 1728L).equals(displayTemperaturesFor(displayRows, "Constantan")),
                "Constantan display temperatures mismatch");
        helper.assertTrue(
                Set.of(1838L).equals(displayTemperaturesFor(displayRows, "RedSteel")),
                "RedSteel display temperature mismatch");
        helper.assertTrue(
                Set.of(2180L).equals(displayTemperaturesFor(displayRows, "Ultimet")),
                "Ultimet display temperature mismatch");
        helper.assertTrue(
                Set.of(3695L).equals(displayTemperaturesFor(displayRows, "TungstenCarbide")),
                "TungstenCarbide display temperature mismatch");
        helper.succeed();
    }

    private static boolean matchesDisplayRow(
            Recipe row, List<ItemStack> expectedInputs, ItemStack expectedOutput, int expectedTemp) {
        if (row.specialValue != expectedTemp
                || row.itemInputs.length != expectedInputs.size()
                || row.itemOutputs.length != 1
                || !sameItemAndCount(row.itemOutputs[0], expectedOutput)) {
            return false;
        }
        for (int i = 0; i < expectedInputs.size(); i++) {
            if (!sameItemAndCount(row.itemInputs[i], expectedInputs.get(i))) return false;
        }
        return true;
    }

    private static Set<Long> displayTemperaturesFor(List<Recipe> displayRows, String materialName) {
        var material = gregtech.engine.material.GTMaterialRegistry.get(materialName).resolve();
        ItemStack probe = CrucibleDisplayItems.units(material, 1);
        return displayRows.stream()
                .filter(row -> row.itemOutputs.length == 1 && row.itemOutputs[0].getItem() == probe.getItem())
                .map(row -> row.specialValue)
                .collect(Collectors.toSet());
    }

    private static boolean sameItemAndCount(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getCount() == b.getCount();
    }

    private static List<Item> inputs() {
        return List.of(Items.MAGMA_CREAM, Items.EGG, gtItem("egg"), Items.SLIME_BALL, gtItem("sticky_goo"));
    }

    private static Item gtItem(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }

    private static AddonRecipes.Line find(AddonRecipes.RecipeMap map, Item input) {
        return map.find(List.of(new ItemStack(input)), List.of(), false, 1, 3);
    }
}

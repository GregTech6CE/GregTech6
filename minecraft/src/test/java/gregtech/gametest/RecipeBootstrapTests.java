package gregtech.gametest;

import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.content.block.wood.TreeHoleBlock;
import gregtech.content.blockentity.SapBagBlockEntity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.nuclear.PlayerRadiation;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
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
    public static void addonSlimeRowKeepsPrecedence(GameTestHelper helper) {
        var builtin = find(AddonRecipes.map(CENTRIFUGE), Items.SLIME_BALL);
        helper.assertTrue(builtin != null, "Missing built-in slime recipe");
        // Replay addon-first registration with identical and differing conditions on isolated maps.
        checkSlimeRegistration(helper, builtin, builtin.duration(), false);
        checkSlimeRegistration(helper, builtin, builtin.duration() + 1, true);
        helper.succeed();
    }

    private static void checkSlimeRegistration(GameTestHelper helper, AddonRecipes.Line builtin,
                                             long addonDuration, boolean expectBoth) {
        var scratch = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.slime", "Test", "textures/gui/test")
                .items(1, 3, 1).fluids(0, 2, 0).build());
        try {
            var map = AddonRecipes.map(scratch.internalName);
            var addon = map.add(AddonRecipes.Line.builder()
                    .itemInputs(new ItemStack(Items.SLIME_BALL))
                    // Keep the same output-chance shape as the built-in fluid-only row.
                    .fluidOutputs(GTFluids.stack("Glue", 1))
                    .duration(addonDuration).energyPerTick(builtin.energyPerTick()).build());
            helper.assertTrue(addon != null, "The addon must be able to register its slime recipe first");
            helper.assertTrue((map.add(builtin) != null) == expectBoth,
                    "Unexpected built-in slime registration result for addon duration " + addonDuration);
            helper.assertTrue(addon.equals(find(map, Items.SLIME_BALL)), "Equal priority must keep the earlier addon row");
        } finally {
            RecipeMap.unregister(scratch);
        }
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void foodExtractionKeepsSharedMaterials(GameTestHelper helper) {
        for (String id : List.of("raw_ham", "tomato", "apple_juice", "small_food_can_meat", "sandwich_block",
                "bush_blueberry", "bale_rye")) {
            helper.assertTrue(gtItem(id) == Items.AIR, "Retired GT item: " + id);
        }
        for (String id : List.of("empty_wax_pill", "radaway", "cure_all", "antidote", "peppermint", "blue_pill",
                "red_pill", "medicine", "laxative", "empty_food_can", "canned_air", "canned_hot_air",
                "canned_space_air", "rubber_resin", "plant_remains", "bush_cotton", "tapped_maple", "tapped_rainbowood")) {
            helper.assertTrue(gtItem(id) != Items.AIR, "Missing GT item: " + id);
        }
        for (String field : List.of("Sap_Maple", "Sap_Rainbow", "Honey", "RoyalJelly", "Ambrosia", "Juice_Cactus",
                "Soup_Mushroom", "Lubricant", "Oil_Frying")) {
            helper.assertTrue(GTFluids.stillFluid(field) != null, "Missing shared fluid: " + field);
        }
        for (String id : List.of("binnie_juiceapple", "potion_coffee", "blueberryjuice", "potion_goldenapplejuice")) {
            helper.assertTrue(!BuiltInRegistries.FLUID.containsKey(ResourceLocation.fromNamespaceAndPath("gt6ce", id)),
                    "Retired GT fluid: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void sapBagsCollectBothSaps(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (String sap : List.of("maple", "rainbowood")) {
            var hole = (TreeHoleBlock) ((BlockItem) gtItem("tapped_" + sap)).getBlock();
            level.setBlockAndUpdate(pos, hole.defaultBlockState()
                    .setValue(TreeHoleBlock.FACING, Direction.EAST).setValue(TreeHoleBlock.RESIN, true));
            level.setBlockAndUpdate(pos.east(), GTManualStations.SAP_BAG.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.WEST));
            var bag = (SapBagBlockEntity) level.getBlockEntity(pos.east());
            bag.collect();
            var portion = bag.tank().getFluid();
            String expected = sap.equals("maple") ? "Sap_Maple" : "Sap_Rainbow";
            helper.assertTrue(!level.getBlockState(pos).getValue(TreeHoleBlock.RESIN)
                            && portion.getAmount() == 250 && portion.getFluid() == GTFluids.stillFluid(expected),
                    "Sap bag must extract a single portion of " + sap);
            level.removeBlock(pos.east(), false);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void radiationMedicineWithoutFoodOrBees(GameTestHelper helper) {
        var wax = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("WaxParaffin"));
        var mold = new ItemStack(gtItem("extruder_shape_bottle"));
        var capsule = MachineRecipeMaps.Extruder.findRecipe(List.of(wax, mold), List.of(), true, 2, 1);
        helper.assertTrue(capsule != null && capsule.itemOutputs[0].is(gtItem("empty_wax_pill")),
                "Paraffin must extrude into a wax pill without bees");
        var empty = capsule.itemOutputs[0].copy();
        var iodine = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Iodine"));
        var boxed = MachineRecipeMaps.Boxinator.findRecipe(List.of(iodine, empty), List.of(), true, 2, 1);
        helper.assertTrue(boxed != null && boxed.itemOutputs[0].is(gtItem("radaway")), "Iodine and wax pill");
        long count = MachineRecipeMaps.Boxinator.recipeRows.stream()
                .filter(row -> row.enabled && !row.fakeRecipe && row.itemOutputs.length == 1
                        && row.itemOutputs[0].is(gtItem("radaway")))
                .count();
        helper.assertTrue(count == 1, "Expected one Radaway recipe, found " + count);
        var player = survivalPlayer(helper);
        PlayerRadiation.change(player, 90);
        consume(helper, player, boxed.itemOutputs[0].copy());
        helper.assertTrue(PlayerRadiation.dose(player) == 40, "Last Radaway must remove 50 radiation once");
        consume(helper, player, new ItemStack(gtItem("cure_all")));
        helper.assertTrue(PlayerRadiation.dose(player) == 0, "Cure All must clear remaining radiation");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void airCanRoundTrip(GameTestHelper helper) {
        var can = new ItemStack(gtItem("empty_food_can"));
        var air = GTFluids.stack("Air", 16000);
        var filled = MachineRecipeMaps.Canner.findRecipe(List.of(can), List.of(air), true, 1, 1);
        helper.assertTrue(filled != null && filled.itemOutputs[0].is(gtItem("canned_air")), "Air can filling");
        var drained = MachineRecipeMaps.Canner.findRecipe(List.of(filled.itemOutputs[0].copy()), List.of(), true, 1, 1);
        helper.assertTrue(drained != null && drained.itemOutputs[0].is(can.getItem())
                && drained.fluidOutputs[0].getFluid() == air.getFluid() && drained.fluidOutputs[0].getAmount() == 16000,
                "Air must drain into the original container and amount");
        var player = survivalPlayer(helper);
        player.setAirSupply(0);
        var serving = filled.itemOutputs[0].copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, serving);
        serving.use(player.level(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "A full hunger bar must not prevent use of an air can");
        var remainder = serving.finishUsingItem(player.level(), player);
        helper.assertTrue(remainder.is(can.getItem()) && player.getAirSupply() == 400,
                "Using the last air can must restore breath and return the empty can");
        helper.succeed();
    }

//? if <1.21.1 {
    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void forgeConditionsAreNotMachineFields(GameTestHelper helper) {
        var json = com.google.gson.JsonParser.parseString("""
                {
                  "type": "gt6ce:machine",
                  "conditions": [{"type":"forge:not","value":{"type":"forge:item_exists","item":"gt6ce:sliced_bread"}}],
                  "map": "gt.recipe.slicer",
                  "item_inputs": [{"item":"minecraft:bread"}],
                  "item_outputs": [{"item":"minecraft:wheat"}],
                  "duration": 16,
                  "eu_per_tick": 16
                }
                """).getAsJsonObject();
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/conditional_slicing");
        var recipe = gregtech.content.recipe.MachineDatapackRecipe.ADDITION.fromJson(id, json);
        helper.assertTrue(recipe.addition() != null && json.has("conditions"),
                "The serializer must accept Forge's evaluated condition without mutating the source");
        helper.succeed();
    }
//?}

    private static Player survivalPlayer(GameTestHelper helper) {
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        player.getAbilities().instabuild = false;
        return player;
    }

    private static void consume(GameTestHelper helper, Player player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.use(player.level(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "Cannot use " + stack);
        for (int i = 0; i < 40 && player.isUsingItem(); i++) player.tick();
        helper.assertTrue(!player.isUsingItem(), "Item use did not finish");
    }

    private static List<Item> inputs() {
        return List.of(Items.MAGMA_CREAM, Items.SLIME_BALL, gtItem("sticky_goo"));
    }

    private static Item gtItem(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }

    private static AddonRecipes.Line find(AddonRecipes.RecipeMap map, Item input) {
        return map.find(List.of(new ItemStack(input)), List.of(), false, 1, 3);
    }
}

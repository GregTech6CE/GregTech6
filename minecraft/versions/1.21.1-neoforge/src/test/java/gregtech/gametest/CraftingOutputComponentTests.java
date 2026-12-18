package gregtech.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.OriginalCraftingJson;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.material.Materials;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.FormConversionCraftingRecipe;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.recipe.PoweredToolAssemblyRecipe;
import gregtech.content.recipe.RuntimeRecipeLifecycle;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.tool.ElectricToolAssembly;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CraftingOutputComponentTests {
    @GameTest(template = "test_empty", timeoutTicks = 200)
    public static void shapedAndShapelessPreserveComponents(GameTestHelper helper) {
        var output = new ItemStack(Items.COPPER_INGOT, 3);
        var data = new CompoundTag();
        data.putInt("addon:quality", 42);
        data.putLong("addon:timestamp", 42L);
        data.putIntArray("addon:values", new int[] {1, 2, 3});
        output.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        output.set(DataComponents.CUSTOM_NAME, Component.literal("Component output"));
        output.enchant(
                helper.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.ENCHANTMENT)
                        .getOrThrow(Enchantments.UNBREAKING),
                2);
        if (net.neoforged.fml.ModList.get().isLoaded("tfc")) {
            helper.assertTrue(
                    output.getComponentsPatch().entrySet().stream()
                            .anyMatch(entry -> ResourceLocation.parse("tfc:heat")
                                    .equals(net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(
                                            entry.getKey()))),
                    "TFC attached heat after reload");
        }
        var rows = new LinkedHashMap<ResourceLocation, byte[]>();
        OriginalCraftingJson.shaped(
                rows,
                id("shaped"),
                "",
                CraftingBookCategory.MISC,
                output,
                new String[] {"I"},
                Map.of('I', Ingredient.of(Items.IRON_INGOT)),
                false);
        OriginalCraftingJson.toolShapeless(
                rows, id("shapeless"), "", CraftingBookCategory.MISC, output, List.of(Ingredient.of(Items.IRON_INGOT)));
        for (var row : rows.values()) {
            var json = JsonParser.parseString(new String(row, StandardCharsets.UTF_8));
            var recipe = Recipe.CODEC
                    .parse(helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), json)
                    .getOrThrow();
            var decoded = recipe.getResultItem(helper.getLevel().registryAccess());
            helper.assertTrue(
                    decoded.getCount() == 3 && ItemStack.isSameItemSameComponents(output, decoded),
                    "recipe output preserves count and components");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 600)
    public static void manualPackRegeneratesAfterDataReload(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var first = new ArrayList<RecipeHolder<?>>();
        var second = new ArrayList<RecipeHolder<?>>();
        RuntimeRecipeLifecycle.contributeAll(first, access);
        RuntimeRecipeLifecycle.contributeAll(second, access);
        var firstById = indexById(first);
        var secondById = indexById(second);
        helper.assertTrue(
                !firstById.isEmpty() && firstById.keySet().equals(secondById.keySet()),
                "stable recipe IDs on runtime regeneration");
        helper.assertTrue(
                firstById.containsKey(FormConversionRules.RECIPE_ID)
                        && firstById.get(FormConversionRules.RECIPE_ID) instanceof FormConversionCraftingRecipe,
                "dynamic form conversion present after regeneration");
        // NeoForge scans in insertion order. Only the rod and casing families should move ahead
        // of the material conversions, leaving ordinary hand recipes behind them.
        var earlyHand = firstById.keySet().stream()
                .map(ResourceLocation::getPath)
                .takeWhile(path -> !path.equals(FormConversionRules.RECIPE_ID.getPath()))
                .filter(path -> path.startsWith("hand/"))
                .toList();
        helper.assertTrue(
                earlyHand.contains("hand/rod/ingot/iron")
                        && earlyHand.contains("hand/rod/billet/iron")
                        && earlyHand.contains("hand/machine_casing/casing_machine/steel_galvanized"),
                "ingot rods, billet rods and casings precede material conversions");
        helper.assertTrue(
                earlyHand.stream().allMatch(p -> p.startsWith("hand/rod/") || p.startsWith("hand/machine_casing/")),
                "unrelated hand recipes stay after material conversions");
        assertPoweredToolAssembly(helper, firstById);
        assertStreamCodecRoundTrips(helper, firstById);
        helper.succeed();
    }

    private static Map<ResourceLocation, Recipe<?>> indexById(List<RecipeHolder<?>> rows) {
        var map = new LinkedHashMap<ResourceLocation, Recipe<?>>(rows.size());
        for (var holder : rows) map.putIfAbsent(holder.id(), holder.value());
        return map;
    }

    private static void assertPoweredToolAssembly(GameTestHelper helper, Map<ResourceLocation, Recipe<?>> rows) {
        var chemistry = ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM;
        var battery = GTChemicalBatteries.item(chemistry, 1);
        var tool = ElectricToolAssembly.DRILL;
        var access = helper.getLevel().registryAccess();
        var rowId = ResourceLocation.fromNamespaceAndPath(
                "gt6ce", "electric_tools/electric_drill/steel/" + battery.spec().id());
        var recipe = rows.get(rowId);
        if (recipe == null) {
            helper.fail("Missing powered assembly " + rowId);
            return;
        }
        helper.assertTrue(
                recipe instanceof PoweredToolAssemblyRecipe
                        && recipe.getIngredients().size() == 9,
                "Generated drill recipe retains all nine inputs");

        var stack = new ItemStack(battery);
        var eu = GregTechTags.Energy.EU;
        var expected = tool.item().assembled(Materials.Steel, battery.getEnergyCapacity(stack, eu));
        var output = recipe.getResultItem(access);
        helper.assertTrue(
                ItemStack.isSameItemSameComponents(expected, output),
                "Published powered assembly preserves material and battery capacity components");
        helper.assertTrue(
                tool.recipe(Materials.Steel, new ItemStack(GTChemicalBatteries.item(chemistry, 2)), "") == null,
                "LV drill rejects MV batteries");
        helper.assertTrue(
                tool.recipe(Materials.Steel, ItemStack.EMPTY, "") == null, "The battery slot cannot be empty");
    }

    private static void assertStreamCodecRoundTrips(GameTestHelper helper, Map<ResourceLocation, Recipe<?>> rows) {
        var access = helper.getLevel().registryAccess();
        assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(PoweredToolAssemblyRecipe.class::isInstance)
                        .findFirst()
                        .orElseThrow(),
                "PoweredToolAssemblyRecipe");
        assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(r -> r.getClass() == ToolShapedRecipe.class)
                        .findFirst()
                        .orElseThrow(),
                "ToolShapedRecipe");
        assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(ToolShapelessRecipe.class::isInstance)
                        .findFirst()
                        .orElseThrow(),
                "ToolShapelessRecipe");
        assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(FiniteBottleFillingRecipe.class::isInstance)
                        .findFirst()
                        .orElseThrow(),
                "FiniteBottleFillingRecipe");
        assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(FormConversionCraftingRecipe.class::isInstance)
                        .findFirst()
                        .orElseThrow(),
                "FormConversionCraftingRecipe");
    }

    @SuppressWarnings("unchecked")
    private static <R extends Recipe<?>> void assertRoundTrip(
            GameTestHelper helper, net.minecraft.core.RegistryAccess access, R recipe, String label) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            var serializer = (net.minecraft.world.item.crafting.RecipeSerializer<R>) recipe.getSerializer();
            serializer.streamCodec().encode(buf, recipe);
            R decoded = serializer.streamCodec().decode(buf);
            helper.assertTrue(
                    ItemStack.isSameItemSameComponents(recipe.getResultItem(access), decoded.getResultItem(access))
                            && recipe.getIngredients().size()
                                    == decoded.getIngredients().size(),
                    label + " must survive STREAM_CODEC network sync losslessly");
        } finally {
            buf.release();
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void invalidOutputReportsRecipeIdentity(GameTestHelper helper) {
        try {
            OriginalCraftingJson.result(id("invalid_output"), ItemStack.EMPTY);
            helper.fail("empty output accepted");
        } catch (IllegalArgumentException expected) {
            helper.assertTrue(expected.getMessage().contains("component_test/invalid_output"), "error names recipe");
        }
        helper.succeed();
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "component_test/" + name);
    }
}

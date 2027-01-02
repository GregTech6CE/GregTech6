package gregtech.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.FormConversionCraftingRecipe;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.recipe.RuntimeRecipeBatch;
import gregtech.content.recipe.RuntimeRecipeLifecycle;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.neoforge.recipe.OriginalCraftingJson;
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
    @GameTest(template = "test_empty", timeoutTicks = 100)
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

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void manualPackRegeneratesAfterDataReload(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var first = new ArrayList<RecipeHolder<?>>();
        var second = new ArrayList<RecipeHolder<?>>();
        RuntimeRecipeLifecycle.contributeAll(RuntimeRecipeBatch.of(RecipeLookupCompat.MutableBatch.of(first)), access);
        RuntimeRecipeLifecycle.contributeAll(RuntimeRecipeBatch.of(RecipeLookupCompat.MutableBatch.of(second)), access);
        var firstById = indexById(first);
        var secondById = indexById(second);
        helper.assertTrue(
                !firstById.isEmpty() && firstById.keySet().equals(secondById.keySet()),
                "stable recipe IDs on runtime regeneration");
        helper.assertTrue(
                firstById.containsKey(FormConversionRules.RECIPE_ID)
                        && firstById.get(FormConversionRules.RECIPE_ID) instanceof FormConversionCraftingRecipe,
                "dynamic form conversion present after regeneration");
        // NeoForge scans in insertion order. Dynamic original hand crafting (which owns rods and
        // casings) precedes material conversions, while unrelated static hand/* rows stay after them.
        var earlyIds = firstById.keySet().stream()
                .takeWhile(id -> !id.equals(FormConversionRules.RECIPE_ID))
                .toList();
        var rodTemplateId = gregtech.content.recipe.OriginalHandCraftingRules.templateRecipeId("rod/ingot");
        var casingTemplateId =
                gregtech.content.recipe.OriginalHandCraftingRules.templateRecipeId("machine_casing/casing_machine");
        helper.assertTrue(
                earlyIds.contains(rodTemplateId)
                        && earlyIds.contains(casingTemplateId)
                        && firstById.get(rodTemplateId) instanceof gregtech.content.recipe.OriginalHandCraftingRecipe
                        && firstById.get(casingTemplateId)
                                instanceof gregtech.content.recipe.OriginalHandCraftingRecipe,
                "dynamic original_hand_crafting templates precede material conversions");
        helper.assertTrue(
                earlyIds.stream().noneMatch(id -> id.getPath().startsWith("hand/")),
                "unrelated static hand recipes stay after material conversions");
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
        var chassisId = tool.chassisRecipeId();
        var chassis = rows.get(chassisId);
        if (chassis == null) {
            helper.fail("Missing empty chassis recipe " + chassisId);
            return;
        }
        helper.assertTrue(
                chassis instanceof ToolShapedRecipe && chassis.getIngredients().size() == 9,
                "Generated empty chassis recipe retains a 3x3 grid");
        var output = chassis.getResultItem(access);
        helper.assertTrue(
                ItemStack.isSameItemSameComponents(tool.item().emptyChassis(), output)
                        && !tool.item().hasHead(output)
                        && tool.item().getEnergyCapacity(output, GregTechTags.Energy.EU) == 0L,
                "Published empty chassis has no head and zero capacity");
        helper.assertTrue(
                rows.get(ElectricToolAssembly.MODULAR_RECIPE_ID) instanceof ElectricToolModularRecipe,
                "Dynamic electric tool modular recipe is published");
        helper.assertTrue(
                rows.get(ElectricToolAssembly.DIRECT_RECIPE_ID) instanceof ElectricToolDirectAssemblyRecipe,
                "Dynamic electric tool direct assembly recipe is published");
        long legacyRows = rows.keySet().stream()
                .filter(id -> id.getPath().startsWith("electric_tools/electric_"))
                .count();
        helper.assertTrue(legacyRows == 0, "Legacy per-material electric tool recipes are retired");
        helper.assertTrue(tool.acceptsBattery(new ItemStack(battery)), "LV drill accepts LV battery");
        helper.assertFalse(
                tool.acceptsBattery(new ItemStack(GTChemicalBatteries.item(chemistry, 2))),
                "LV drill rejects MV batteries");
        helper.assertFalse(tool.acceptsBattery(ItemStack.EMPTY), "Empty stack is not a valid battery");
    }

    private static void assertStreamCodecRoundTrips(GameTestHelper helper, Map<ResourceLocation, Recipe<?>> rows) {
        var level = helper.getLevel();
        var access = level.registryAccess();
        var modular = assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(ElectricToolModularRecipe.class::isInstance)
                        .map(ElectricToolModularRecipe.class::cast)
                        .findFirst()
                        .orElseThrow(),
                "ElectricToolModularRecipe");
        var nicd = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);
        var fullBattery = new ItemStack(nicd);
        nicd.setCharge(fullBattery, nicd.spec().capacity());
        var modularInput = net.minecraft.world.item.crafting.CraftingInput.of(
                2,
                2,
                List.of(
                        ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis(),
                        GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Steel, 1),
                        fullBattery.copy(),
                        ItemStack.EMPTY));
        helper.assertTrue(
                modular.matches(modularInput, level),
                "decoded ElectricToolModularRecipe must match representative 2x2 grid");
        var modularOut = modular.assemble(modularInput, access);
        helper.assertTrue(
                modularOut.getItem() instanceof ElectricToolItem chainsaw
                        && modularOut.is(ElectricToolAssembly.CHAINSAW.item())
                        && chainsaw.hasHead(modularOut)
                        && chainsaw.headMaterial(modularOut).resolve() == Materials.Steel.resolve()
                        && chainsaw.getEnergyStored(modularOut, GregTechTags.Energy.EU)
                                == nicd.spec().capacity(),
                "decoded ElectricToolModularRecipe must assemble charged Steel chainsaw");

        var direct = assertRoundTrip(
                helper,
                access,
                rows.values().stream()
                        .filter(ElectricToolDirectAssemblyRecipe.class::isInstance)
                        .map(ElectricToolDirectAssemblyRecipe.class::cast)
                        .findFirst()
                        .orElseThrow(),
                "ElectricToolDirectAssemblyRecipe");
        var screw = GTItems.getStack(MaterialPrefix.screw, Materials.SteelGalvanized, 1);
        var curved = GTItems.getStack(MaterialPrefix.plateCurved, Materials.SteelGalvanized, 1);
        var motor = new ItemStack(ElectricToolAssembly.MINING_DRILL.motorOrPistonItem());
        var drillHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Steel, 1);
        var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        var directInput = net.minecraft.world.item.crafting.CraftingInput.of(
                3,
                3,
                List.of(
                        screwdriver,
                        drillHead,
                        screw,
                        curved,
                        motor,
                        curved.copy(),
                        curved.copy(),
                        fullBattery.copy(),
                        curved.copy()));
        helper.assertTrue(
                direct.matches(directInput, level),
                "decoded ElectricToolDirectAssemblyRecipe must match representative 3x3 grid");
        var directOut = direct.assemble(directInput, access);
        helper.assertTrue(
                directOut.getItem() instanceof ElectricToolItem drill
                        && directOut.is(ElectricToolAssembly.MINING_DRILL.item())
                        && drill.hasHead(directOut)
                        && drill.headMaterial(directOut).resolve() == Materials.Steel.resolve()
                        && drill.getEnergyStored(directOut, GregTechTags.Energy.EU)
                                == nicd.spec().capacity(),
                "decoded ElectricToolDirectAssemblyRecipe must assemble charged Steel mining drill");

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
        var wireRoundTrip = assertRoundTrip(
                helper,
                access,
                (gregtech.content.recipe.OriginalHandCraftingRecipe)
                        rows.get(gregtech.content.recipe.OriginalHandCraftingRules.templateRecipeId("wire")),
                "OriginalHandCraftingRecipe(wire)");
        helper.assertTrue(
                "wire".equals(wireRoundTrip.templateId())
                        && wireRoundTrip.disabledHeadMaterials().isEmpty(),
                "OriginalHandCraftingRecipe(wire) preserves templateId and empty disabled list");
        var disabledChainsaw = new gregtech.content.recipe.OriginalHandCraftingRecipe(
                gregtech.content.recipe.OriginalHandCraftingRules.templateRecipeId("tool_head/chainsaw"),
                CraftingBookCategory.MISC,
                "tool_head/chainsaw",
                3,
                3,
                List.of("Bronze"));
        var disabledRoundTrip = assertRoundTrip(
                helper, access, disabledChainsaw, "OriginalHandCraftingRecipe(tool_head/chainsaw, disabled=[Bronze])");
        helper.assertTrue(
                "tool_head/chainsaw".equals(disabledRoundTrip.templateId())
                        && List.of("Bronze").equals(disabledRoundTrip.disabledHeadMaterials())
                        && disabledRoundTrip.isMaterialDisabled(Materials.Bronze)
                        && !disabledRoundTrip.isMaterialDisabled(Materials.Steel),
                "OriginalHandCraftingRecipe preserves server-synced disabledHeadMaterials across STREAM_CODEC");

        var stoneSawRoundTrip = assertRoundTrip(
                helper,
                access,
                (gregtech.content.recipe.StoneShapedCraftingRecipe)
                        rows.get(gregtech.content.recipe.StoneCraftingRules.templateRecipeId("block_to_slab_by_saw")),
                "StoneShapedCraftingRecipe(block_to_slab_by_saw)");
        helper.assertTrue(
                "block_to_slab_by_saw".equals(stoneSawRoundTrip.templateId()) && !stoneSawRoundTrip.allowMirror(),
                "StoneShapedCraftingRecipe preserves templateId and allowMirror=false");
        var stoneStairsRoundTrip = assertRoundTrip(
                helper,
                access,
                (gregtech.content.recipe.StoneShapedCraftingRecipe)
                        rows.get(gregtech.content.recipe.StoneCraftingRules.templateRecipeId("rocks_to_stairs")),
                "StoneShapedCraftingRecipe(rocks_to_stairs)");
        helper.assertTrue(
                "rocks_to_stairs".equals(stoneStairsRoundTrip.templateId()) && stoneStairsRoundTrip.allowMirror(),
                "StoneShapedCraftingRecipe preserves allowMirror=true");
        var stoneVineRoundTrip = assertRoundTrip(
                helper,
                access,
                (gregtech.content.recipe.StoneShapelessCraftingRecipe)
                        rows.get(gregtech.content.recipe.StoneCraftingRules.templateRecipeId("mossy_from_vine")),
                "StoneShapelessCraftingRecipe(mossy_from_vine)");
        helper.assertTrue(
                "mossy_from_vine".equals(stoneVineRoundTrip.templateId()) && stoneVineRoundTrip.ingredientCount() == 2,
                "StoneShapelessCraftingRecipe preserves templateId and ingredientCount");
    }

    @SuppressWarnings("unchecked")
    private static <R extends Recipe<?>> R assertRoundTrip(
            GameTestHelper helper, net.minecraft.core.RegistryAccess access, R recipe, String label) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            var serializer = (net.minecraft.world.item.crafting.RecipeSerializer<R>) recipe.getSerializer();
            serializer.streamCodec().encode(buf, recipe);
            R decoded = serializer.streamCodec().decode(buf);
            helper.assertTrue(
                    decoded.getClass() == recipe.getClass()
                            && decoded.getSerializer() == recipe.getSerializer()
                            && ItemStack.isSameItemSameComponents(
                                    recipe.getResultItem(access), decoded.getResultItem(access))
                            && recipe.getIngredients().size()
                                    == decoded.getIngredients().size(),
                    label + " must survive STREAM_CODEC network sync losslessly");
            return decoded;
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

package gregtech.content.recipe;

import static gregtech.api.material.GTValues.U;

import gregtech.api.material.DataKey;
import gregtech.api.material.form.MaterialForm.IdRef;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.BlockStateData;
import gregtech.bridge.stack.StackData;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.compat.dynamic.crafting.families.FormConversionCraftingFamily;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.OreHostPhysics;
import gregtech.content.material.Materials;
import gregtech.content.recipe.SourceOilSandRules.Byproduct;
import gregtech.content.recipe.SourceOilSandRules.Request;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.machine.crucible.CrucibleItemInput;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.gametest.MaterialTagProbeFixture;
import gregtech.testcompat.TestRecipeCompat;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class OreHostFormTests {
    private OreHostFormTests() {}

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void oreHostsConstrainConversionWithoutChangingOreSize(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var recipe = (CraftingRecipe) RecipeLookupCompat.byKey(manager, FormConversionRules.RECIPE_ID);
        var raw = GTItems.getStack(MaterialPrefix.oreRaw, Materials.Iron);
        for (var prefix : List.of(BlockMaterialPrefix.ore, BlockMaterialPrefix.oreSmall)) {
            var block = (OreBlock) GTBlocks.getObject(prefix, Materials.Iron).get();
            var sample = new ItemStack(block);
            var base = ItemMaterialForms.formOf(sample.getItem());
            helper.assertTrue("stone".equals(base.hostId()), "catalog base must be plain stone");
            for (var host : OreHostStone.values()) {
                var state = block.stateFor(host);
                var stack = OreBlock.withStone(sample.copy(), state);
                var form = ItemMaterialForms.usableFormOf(stack);
                var label = prefix.getName() + "/" + host.id();
                helper.assertTrue(form != null && form.name().equals(prefix.getName())
                                && form.material() == Materials.Iron
                                && form.roles().equals(Map.of(FormIdentity.HOST, new IdRef(new DataKey("gt6ce", host.id())))),
                        "host must remain an id, preserving the ore size: " + label);
                helper.assertTrue(OreBlock.validHost(stack) == host
                                && OreHostPhysics.itemParams(stack).equals(OreHostPhysics.params(state)),
                        "item and block state disagree about host physics: " + label);
                boolean convert = !block.isSmall() && !host.isBedrock() && !host.isSediment();
                var result = TestRecipeCompat.assemble(recipe, 1, 1, List.of(stack), helper.getLevel().registryAccess());
                helper.assertTrue((convert ? ItemStack.matches(raw, result) : result.isEmpty())
                                && FormConversionRules.hasInputEntry(stack) == convert
                                && FormConversionRules.entriesForInput(stack).isEmpty() != convert,
                        "ordinary conversion and viewer must agree: " + label);
            }
            helper.assertTrue(ItemMaterialForms.formOf(sample).equals(base), "stack host must not pollute item cache");
        }
        var vanilla = ItemMaterialForms.usableFormOf(new ItemStack(Items.DEEPSLATE_IRON_ORE));
        helper.assertTrue(vanilla.name().equals("ore") && "deepslate".equals(vanilla.hostId())
                        && !ItemMaterialForms.isNative(Items.DEEPSLATE_IRON_ORE),
                "vanilla deepslate shares an ore identity without gaining GT block behavior");
        var specs = new FormConversionCraftingFamily().lookup(
                FocusQuery.inputItem(OreBlock.stackFor(Materials.Iron, OreHostStone.STONE)), manager).specs();
        helper.assertTrue(!specs.isEmpty() && specs.stream().allMatch(spec -> spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY),
                "vanilla ingredient transfer cannot preserve the host restriction");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void oreDefaultsOnlyYieldForCoveredHosts(GameTestHelper helper) {
        // OilSand has no ore block in the base catalog. Use a registered multi-host ore without changing the map.
        var stone = OreBlock.stackFor(Materials.Iron, OreHostStone.STONE);
        var custom = RecipeBuilder.of(16, 20)
                .itemInputs(stone)
                .itemOutputs(new ItemStack(Items.GRAVEL))
                .build()
                .withItemInputGuard(0, stack -> OreBlock.validHost(stack) == OreHostStone.BASALT);
        var independent = List.of(custom);
        assertDefaultHosts(helper, "OilSand", SharedOilSandRows.hostRows(stone, independent));
        var ore = new SharedOreCrushingRows.Candidate(Materials.Iron, stone, SharedOreCrushingRows.NativeKind.HOST_ORE);
        for (var machine : SourceOreCrushingRules.Machine.values()) {
            assertDefaultHosts(helper, machine.name(), SharedOreCrushingRows.definitions(ore, machine, independent));
        }
        helper.succeed();
    }

    private static void assertDefaultHosts(GameTestHelper helper, String family, List<Recipe> defaults) {
        for (var host : List.of(OreHostStone.STONE, OreHostStone.BASALT, OreHostStone.TUFF)) {
            var stack = OreBlock.stackFor(Materials.Iron, host);
            long matches = defaults.stream().filter(row -> row.matchesItemInput(0, stack)).count();
            helper.assertTrue(matches == (host == OreHostStone.BASALT ? 0 : 1),
                    "unexpected default " + family + " rows for " + host + ": " + matches);
        }
        for (var row : defaults) {
            helper.assertTrue(OreBlock.validHost(row.itemInputs[0]) != OreHostStone.BASALT
                            && row.viewerInputAlternatives(0).stream().noneMatch(stack -> OreBlock.validHost(stack) == OreHostStone.BASALT),
                    family + " still displays the overridden basalt host: " + row.itemInputs[0]);
        }
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void oilSandByproductsKeepPlannedFormsAndCounts(GameTestHelper helper) {
        var request = new Request(SourceOilSandRules.WEIGHT_STANDARD, List.of(
                new Byproduct("Iron", U / 2),
                new Byproduct("Copper", 2 * U / 9),
                new Byproduct("Gold", 2 * U / 72),
                new Byproduct("Iron", 72 * U)));
        var row = SharedOilSandRows.make(GTItems.getStack(MaterialPrefix.dust, Materials.OilSand), request, stack -> true);
        var expected = List.of(
                GTItems.getStack(MaterialPrefix.dust, Materials.Sand, 4),
                GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 2),
                GTItems.getStack(MaterialPrefix.dustTiny, Materials.Copper, 2),
                GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Gold, 2),
                GTBlocks.getStack(BlockMaterialPrefix.blockDust, Materials.Iron).copyWithCount(8));
        helper.assertTrue(row != null && row.itemOutputs.length == expected.size(),
                "missing OilSand outputs: " + (row == null ? "no row" : Arrays.toString(row.itemOutputs)));
        for (int i = 0; i < expected.size(); i++) {
            var output = expected.get(i);
            helper.assertTrue(!output.isEmpty() && ItemStack.matches(output, row.itemOutputs[i]),
                    "OilSand slot " + i + " expected " + output + ", got " + row.itemOutputs[i]);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void corruptedOreHostsCannotBecomeStone(GameTestHelper helper) {
        var sample = OreBlock.stackFor(Materials.Iron, OreHostStone.STONE);
        var retired = sample.copy();
        BlockStateData.with(retired, "stone", "stone_basalt");
        helper.assertTrue(OreBlock.validHost(retired) == OreHostStone.BASALT
                        && ItemMaterialForms.usableFormOf(retired).hostId().equals("basalt")
                        && OreHostPhysics.itemParams(retired).equals(OreHostPhysics.itemParams(
                                OreBlock.stackFor(Materials.Iron, OreHostStone.BASALT))),
                "retired host maps identically for identity and physics");
        var unknown = sample.copy();
        BlockStateData.with(unknown, "stone", "unknown_host");
        var empty = sample.copy();
        BlockStateData.with(empty, "stone", "");
        var malformed = sample.copy();
        StackData.putString(malformed, "BlockStateTag", "not_a_compound");
        var nonString = sample.copy();
        var payload = new CompoundTag();
        payload.putInt("stone", 7);
        StackData.update(nonString, tag -> tag.put("BlockEntityTag", payload));
        var malformedEntity = sample.copy();
        BlockEntityData.write(malformedEntity, payload, "gt6ce:ore");
        for (var stack : List.of(unknown, empty, malformed, nonString, malformedEntity)) {
            helper.assertTrue(OreBlock.validHost(stack) == null && ItemMaterialForms.formOf(stack) == null
                            && OreHostPhysics.itemParams(stack).isEmpty()
                            && FormConversionRules.entriesForInput(stack).isEmpty()
                            && !FormConversionRules.hasInputEntry(stack),
                    "malformed host cannot become stone: " + stack);
            helper.assertTrue(ItemMaterialRegistry.recoverableComposition(stack).isEmpty()
                            && CrucibleItemInput.parse(stack).isEmpty(),
                    "recovery cannot consume a malformed host");
            var level = helper.getLevel();
            helper.assertTrue(!TestRecipeCompat.hasCookingRecipe(level.getRecipeManager(), RecipeType.SMELTING, stack, level)
                            && !TestRecipeCompat.hasCookingRecipe(level.getRecipeManager(), RecipeType.BLASTING, stack, level),
                    "invalid hosts must not re-enter smelting through the vanilla bridge");
            for (var map : List.of(MachineRecipeMaps.Crusher, MachineRecipeMaps.Hammer, MachineRecipeMaps.Sifting, MachineRecipeMaps.Furnace)) {
                helper.assertTrue(map.findRecipe(List.of(stack), List.of(), false, 9, 9) == null,
                        "malformed host not admitted by " + map.internalName);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void customHostFormItemsResolvePhysicsAndHostPredicates(GameTestHelper helper) {
        String probeNamespace = MaterialTagProbeFixture.EXT_IRON_INGOT.getNamespace();
        var apiSmallOre = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(probeNamespace, "api_ore_small"));
        var apiCrushed = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(probeNamespace, "api_crushed"));
        var datapackOre = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(probeNamespace, "ext_iron_ore_reload_toggle"));
        var smallIronBlock = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.oreSmall, Materials.Iron).get();

        var defaultStack = new ItemStack(apiSmallOre);
        helper.assertTrue(
                OreHostPhysics.itemParams(defaultStack)
                        .equals(OreHostPhysics.params(smallIronBlock.stateFor(OreHostStone.STONE))),
                "custom oreSmall host item should resolve stone physics via form identity");

        var gravelStack = new ItemStack(apiSmallOre);
        StackData.putString(gravelStack, "probe_host", "gravel");
        helper.assertTrue(
                OreHostPhysics.itemParams(gravelStack)
                        .equals(OreHostPhysics.params(smallIronBlock.stateFor(OreHostStone.GRAVEL))),
                "custom oreSmall host item should resolve dynamic gravel physics");

        var basaltStack = new ItemStack(apiSmallOre);
        StackData.putString(basaltStack, "probe_host", "basalt");
        helper.assertTrue(
                OreHostPhysics.itemParams(basaltStack)
                        .equals(OreHostPhysics.params(smallIronBlock.stateFor(OreHostStone.BASALT))),
                "custom oreSmall host item should resolve dynamic basalt physics");

        var nonCanonicalHostStack = new ItemStack(apiSmallOre);
        StackData.putString(nonCanonicalHostStack, "probe_host", "stone_basalt");
        var unknownHostStack = new ItemStack(apiSmallOre);
        StackData.putString(unknownHostStack, "probe_host", "unknown_host");
        var missingHostStack = new ItemStack(apiSmallOre);
        StackData.putString(missingHostStack, "probe_host", "missing");
        var invalidHostStack = new ItemStack(apiSmallOre);
        StackData.putString(invalidHostStack, "probe_host", "invalid");
        for (var bad : List.of(nonCanonicalHostStack, unknownHostStack, missingHostStack, invalidHostStack)) {
            helper.assertTrue(
                    OreHostPhysics.itemParams(bad).isEmpty(),
                    "invalid, unknown, or noncanonical custom host must return empty physics without stone fallback: "
                            + bad);
        }
        helper.assertTrue(
                OreHostPhysics.itemParams(new ItemStack(apiCrushed)).isEmpty(),
                "non-ore form item must not resolve ore host physics");

        var ironBlock = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.ore, Materials.Iron).get();
        var datapackStack = new ItemStack(datapackOre);
        helper.assertTrue(
                OreHostPhysics.itemParams(datapackStack)
                        .equals(OreHostPhysics.params(ironBlock.stateFor(OreHostStone.STONE))),
                "datapack-bound ore host item resolves stone physics via form identity");
        helper.assertTrue(
                SharedOreCrushingRows.hostMatcher(datapackOre, List.of(OreHostStone.STONE)).test(datapackStack)
                        && !SharedOreCrushingRows.hostMatcher(datapackOre, List.of(OreHostStone.BASALT))
                                .test(datapackStack)
                        && SharedOilSandRows.hostMatcher(datapackOre, OreHostStone.STONE).test(datapackStack)
                        && !SharedOilSandRows.hostMatcher(datapackOre, OreHostStone.BASALT).test(datapackStack),
                "datapack-bound ore host item matches only its declared host in crushing and oil sand predicates");
        helper.assertTrue(
                OreHostPhysics.itemParams(new ItemStack(Items.IRON_ORE))
                        .equals(OreHostPhysics.params(ironBlock.stateFor(OreHostStone.STONE))),
                "vanilla iron ore resolves stone host physics via form identity");

        var crushingSediment = SharedOreCrushingRows.hostMatcher(apiSmallOre, List.of(OreHostStone.GRAVEL, OreHostStone.SAND));
        var crushingStone = SharedOreCrushingRows.hostMatcher(apiSmallOre, List.of(OreHostStone.STONE));
        var crushingBasalt = SharedOreCrushingRows.hostMatcher(apiSmallOre, List.of(OreHostStone.BASALT));
        helper.assertTrue(crushingSediment.test(gravelStack), "crushing matcher accepts matching custom host");
        helper.assertFalse(crushingSediment.test(defaultStack), "crushing matcher rejects non-matching custom host");
        helper.assertTrue(crushingBasalt.test(basaltStack), "crushing matcher accepts matching dynamic basalt host");
        helper.assertFalse(
                crushingSediment.test(OreBlock.stackFor(Materials.Iron, OreHostStone.GRAVEL)),
                "crushing matcher must retain item identity constraint");
        for (var bad : List.of(nonCanonicalHostStack, unknownHostStack, missingHostStack, invalidHostStack)) {
            helper.assertFalse(crushingStone.test(bad), "crushing stone matcher must reject invalid host: " + bad);
            helper.assertFalse(crushingBasalt.test(bad), "crushing basalt matcher must reject invalid host: " + bad);
            helper.assertFalse(crushingSediment.test(bad), "crushing sediment matcher must reject invalid host: " + bad);
        }

        var oilGravel = SharedOilSandRows.hostMatcher(apiSmallOre, OreHostStone.GRAVEL);
        var oilStone = SharedOilSandRows.hostMatcher(apiSmallOre, OreHostStone.STONE);
        var oilBasalt = SharedOilSandRows.hostMatcher(apiSmallOre, OreHostStone.BASALT);
        helper.assertTrue(oilGravel.test(gravelStack), "oil sand matcher accepts matching custom host");
        helper.assertFalse(oilGravel.test(defaultStack), "oil sand matcher rejects non-matching custom host");
        helper.assertTrue(oilBasalt.test(basaltStack), "oil sand matcher accepts matching dynamic basalt host");
        helper.assertFalse(
                oilGravel.test(OreBlock.stackFor(Materials.Iron, OreHostStone.GRAVEL)),
                "oil sand matcher must retain item identity constraint");
        for (var bad : List.of(nonCanonicalHostStack, unknownHostStack, missingHostStack, invalidHostStack)) {
            helper.assertFalse(oilStone.test(bad), "oil sand stone matcher must reject invalid host: " + bad);
            helper.assertFalse(oilBasalt.test(bad), "oil sand basalt matcher must reject invalid host: " + bad);
            helper.assertFalse(oilGravel.test(bad), "oil sand gravel matcher must reject invalid host: " + bad);
        }
        helper.succeed();
    }
}

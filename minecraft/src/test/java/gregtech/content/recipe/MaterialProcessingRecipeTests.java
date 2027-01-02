package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.client.MaterialTooltipHandler;
import gregtech.content.block.MaterialBlockItem;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.generated.GeneratedRecipeResolver;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolType;
import gregtech.event.MaterialWashingHandler;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestRecipeCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MaterialProcessingRecipeTests {
    private MaterialProcessingRecipeTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void nonOreMaterialsHaveNoRawOrCrushedForms(GameTestHelper helper) {
        for (String name : List.of("Steel", "Brass", "Sand", "Flint", "Wood", "MeatRaw", "FishRaw")) {
            var material = GTMaterialRegistry.get(name);
            helper.assertTrue(GTItems.getStack(MaterialPrefix.oreRaw, material).isEmpty()
                            && GTItems.getStack(MaterialPrefix.crushed, material).isEmpty()
                            && GTBlocks.getStack(BlockMaterialPrefix.blockRaw, material).isEmpty(),
                    name + " must not register raw or crushed ores");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void rawIronStillHasACrusherRecipe(GameTestHelper helper) {
        var iron = GTMaterialRegistry.get("Iron");
        var rawIron = GTItems.getStack(MaterialPrefix.oreRaw, iron);
        var rawIronBlock = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, iron);
        var crushedHematite = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get("Hematite"));
        var row = MachineRecipeMaps.Crusher.findRecipe(List.of(rawIron), List.of(), true, 1, 1);
        helper.assertTrue(
                !rawIron.isEmpty()
                        && !rawIronBlock.isEmpty()
                        && !GTBlocks.getStack(BlockMaterialPrefix.ore, iron).isEmpty()
                        && GTItems.getStack(MaterialPrefix.crushed, iron).isEmpty()
                        && row != null
                        && row.itemOutputs.length > 0
                        && row.itemOutputs[0].is(crushedHematite.getItem()),
                "iron must keep ore_raw, block_raw, ore blocks, and ore_raw -> crushed_hematite without crushed iron");
        assertRawBlockRoundTrip(helper, "Iron", true);
        for (String external : List.of("Aluminium", "Uranium", "Cobalt")) {
            assertRawBlockRoundTrip(helper, external, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void sedimentIronOresRetainSiftingRecipes(GameTestHelper helper) {
        var iron = GTMaterialRegistry.get("Iron");
        var purifiedHematite = GTItems.getStack(MaterialPrefix.crushedPurified, GTMaterialRegistry.get("Hematite"));
        helper.assertTrue(!purifiedHematite.isEmpty(), "crushed_purified_hematite must exist");
        for (OreHostStone host : OreHostStone.SEDIMENTS) {
            var input = OreBlock.stackFor(iron, host);
            helper.assertTrue(!input.isEmpty(), "sediment iron ore stack must exist for " + host.id());
            var row = MachineRecipeMaps.Sifting.findRecipe(List.of(input), List.of(), false, 1, 12);
            helper.assertTrue(row != null, "sediment iron ore must have a sifting recipe for " + host.id());
            int guaranteedPurified = 0;
            for (int i = 0; i < row.itemOutputs.length; i++) {
                var out = row.itemOutputs[i];
                long chance = row.outputChances != null && i < row.outputChances.length ? row.outputChances[i] : 10000L;
                if (!out.isEmpty() && out.is(purifiedHematite.getItem()) && chance == 10000L) {
                    guaranteedPurified += out.getCount();
                }
            }
            helper.assertTrue(
                    guaranteedPurified == 2,
                    "sediment iron ore (" + host.id()
                            + ") must guarantee 2x crushed_purified_hematite, got "
                            + guaranteedPurified + " from " + Arrays.toString(row.itemOutputs));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 20)
    public static void renamedVanillaIngotKeepsItsMaterialTooltip(GameTestHelper helper) {
        var plain = new ItemStack(Items.IRON_INGOT);
        var named = plain.copy();
        Mc.setCustomName(named, Component.literal("Lucky"));
        for (var input : List.of(plain, named)) {
            var tooltip = new ArrayList<Component>();
            MaterialTooltipHandler.onItemTooltip(input, TooltipFlag.ADVANCED, tooltip);
            helper.assertTrue(tooltip.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                            && text.getKey().equals("tooltip.gt6ce.material_tag")),
                    "the advanced tooltip must identify the ingot form of " + input);
        }
        helper.assertTrue(MaterialEquivalence.pureForm(named) == null, "a named ingot is not a plain substitute");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 20)
    public static void nativeMaterialBlocksAndStonesSkipForeignTooltipWhileForeignItemsAppend(GameTestHelper helper) {
        var nativeBlock = GTBlocks.getStack(BlockMaterialPrefix.blockSolid, Materials.Iron);
        helper.assertTrue(
                !nativeBlock.isEmpty()
                        && ItemMaterialForms.nativeBlockForm(nativeBlock.getItem()) != null
                        && ItemMaterialRegistry.get(nativeBlock).isPresent(),
                "native solid iron block must carry both native block form and composition");
        var nativeBlockTooltip = new ArrayList<Component>();
        MaterialTooltipHandler.onItemTooltip(nativeBlock, TooltipFlag.ADVANCED, nativeBlockTooltip);
        helper.assertTrue(
                nativeBlockTooltip.isEmpty(),
                "native material block must skip appendForeign tooltip, got " + nativeBlockTooltip);

        var stoneBlock = GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.STONE);
        var stoneSlab = GTBlocks.getStoneSlab(StoneType.GRANITE_BLACK, StoneVariant.STONE);
        helper.assertTrue(stoneBlock != null && stoneSlab != null, "GT stone block and slab must be registered");
        for (var stoneStack : List.of(new ItemStack(stoneBlock), new ItemStack(stoneSlab))) {
            helper.assertTrue(
                    ItemMaterialForms.nativeBlockForm(stoneStack.getItem()) == null
                            && stoneStack.getItem() instanceof MaterialBlockItem blockItem
                            && blockItem.rendersStoneTooltip()
                            && ItemMaterialRegistry.get(stoneStack).isPresent(),
                    "GT stone item must rely on self-rendered stone tooltip guard: " + stoneStack);
            var stoneTooltip = new ArrayList<Component>();
            MaterialTooltipHandler.onItemTooltip(stoneStack, TooltipFlag.ADVANCED, stoneTooltip);
            helper.assertTrue(
                    stoneTooltip.isEmpty(),
                    "GT stone block/slab must skip appendForeign tooltip, got " + stoneTooltip);
        }

        for (var foreign : List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_BLOCK))) {
            helper.assertTrue(
                    ItemMaterialForms.nativeItemForm(foreign.getItem()) == null
                            && ItemMaterialForms.nativeBlockForm(foreign.getItem()) == null
                            && ItemMaterialRegistry.get(foreign).isPresent(),
                    "vanilla iron item must be treated as foreign composition carrier: " + foreign);
            var foreignTooltip = new ArrayList<Component>();
            MaterialTooltipHandler.onItemTooltip(foreign, TooltipFlag.ADVANCED, foreignTooltip);
            helper.assertTrue(
                    foreignTooltip.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                            && text.getKey().equals("tooltip.gt6ce.contained_materials")),
                    "foreign material item must still append foreign composition tooltip: " + foreign);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 20)
    public static void cauldronWashesRenamedCrushedOreButNotStoredContents(GameTestHelper helper) {
        var hematite = GTMaterialRegistry.get("Hematite");
        var crushed = GTItems.getStack(MaterialPrefix.crushed, hematite, 1);
        var purified = GTItems.getStack(MaterialPrefix.crushedPurified, hematite, 1);
        helper.assertTrue(!crushed.isEmpty() && !purified.isEmpty(), "both hematite washing forms must exist");
        var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
        anvil.getSlot(0).set(crushed.copy());
        anvil.setItemName("Lucky");
        var named = anvil.getSlot(2).getItem().copy();
        helper.assertTrue(named.is(crushed.getItem()) && named.getHoverName().getString().equals("Lucky")
                        && MaterialEquivalence.pureForm(named) == null,
                "the anvil output retains its name and is not a plain substitute");
        var loaded = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), helper.getLevel().registryAccess()));
        StackData.update(loaded, tag -> tag.put("Items", items));
        assertCauldronWashing(helper, crushed, purified);
        assertCauldronWashing(helper, named, purified);
        assertCauldronWashing(helper, loaded, ItemStack.EMPTY);
        helper.succeed();
    }

    private static void assertCauldronWashing(GameTestHelper helper, ItemStack input, ItemStack expected) {
        boolean washable = !expected.isEmpty();
        var tooltip = new ArrayList<Component>();
        MaterialTooltipHandler.onItemTooltip(input, TooltipFlag.NORMAL, tooltip);
        helper.assertTrue(tooltip.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("gt.behaviour.washing")) == washable,
                "washing hint must agree with cauldron eligibility for " + input);

        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        var center = Vec3.atCenterOf(pos);
        var source = new ItemEntity(level, center.x, center.y, center.z, input.copy());
        helper.assertTrue(level.addFreshEntity(source), "spawned crushed ore in the water cauldron");
        MaterialWashingHandler.tick(level);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
        helper.assertTrue(level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == (washable ? 2 : 3),
                "only successful washing spends one water level");
        if (washable) {
            helper.assertTrue(source.isRemoved()
                            && drops.stream().filter(drop -> ItemStack.matches(drop.getItem(), expected)).count() == 1,
                    "one crushed ore becomes one purified ore, apart from possible tiny byproducts");
        } else {
            helper.assertTrue(drops.size() == 1 && drops.contains(source) && ItemStack.matches(source.getItem(), input),
                    "stored contents must remain intact without spawning any outputs");
        }
        drops.forEach(ItemEntity::discard);
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void clayOreProcessingRetainsPurifiedAndCentrifugedByproducts(GameTestHelper helper) {
        var water = DyeProcessingRecipes.fluid("Water", 900);
        var clayRed = GTMaterialRegistry.get("ClayRed");
        var kaolinite = GTMaterialRegistry.get("Kaolinite");
        var bentonite = GTMaterialRegistry.get("Bentonite");
        var clayBrown = GTMaterialRegistry.get("ClayBrown");
        var clay = GTMaterialRegistry.get("Clay");
        var palygorskite = GTMaterialRegistry.get("Palygorskite");

        var redSluice = MachineRecipeMaps.Sluice.findRecipe(
                List.of(GTItems.getStack(MaterialPrefix.crushed, clayRed)), List.of(water), false, 9, 9);
        helper.assertTrue(redSluice != null, "ClayRed crushed must have a sluice recipe");
        assertContainsOutput(
                helper,
                redSluice.itemOutputs,
                GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, bentonite).getItem(),
                "ClayRed sluice must yield crushed_purified_tiny_bentonite");
        assertContainsOutput(
                helper,
                redSluice.itemOutputs,
                GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, clayBrown).getItem(),
                "ClayRed sluice must yield crushed_purified_tiny_clay_brown");

        var kaoliniteSluice = MachineRecipeMaps.Sluice.findRecipe(
                List.of(GTItems.getStack(MaterialPrefix.crushed, kaolinite)), List.of(water), false, 9, 9);
        helper.assertTrue(kaoliniteSluice != null, "Kaolinite crushed must have a sluice recipe");
        assertContainsOutput(
                helper,
                kaoliniteSluice.itemOutputs,
                GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, clayBrown).getItem(),
                "Kaolinite sluice must yield crushed_purified_tiny_clay_brown");
        assertContainsOutput(
                helper,
                kaoliniteSluice.itemOutputs,
                GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, clay).getItem(),
                "Kaolinite sluice must yield crushed_purified_tiny_clay");

        var palyRefined = GTItems.getStack(MaterialPrefix.crushedCentrifugedTiny, palygorskite).getItem();
        for (var source : List.of(bentonite, clay)) {
            var cent = MachineRecipeMaps.Centrifuge.findRecipe(
                    List.of(GTItems.getStack(MaterialPrefix.crushedPurified, source)), List.of(), false, 9, 9);
            helper.assertTrue(cent != null, source.getName() + " purified crushed must have a centrifuge recipe");
            assertContainsOutput(
                    helper,
                    cent.itemOutputs,
                    palyRefined,
                    source.getName() + " centrifuge must yield crushed_centrifuged_tiny_palygorskite");
        }
        var brownCent = MachineRecipeMaps.Centrifuge.findRecipe(
                List.of(GTItems.getStack(MaterialPrefix.crushedPurified, clayBrown)), List.of(), false, 9, 9);
        helper.assertTrue(brownCent != null, "ClayBrown purified crushed must have a centrifuge recipe");
        assertContainsOutput(
                helper,
                brownCent.itemOutputs,
                GTItems.getStack(MaterialPrefix.crushedCentrifugedTiny, clay).getItem(),
                "ClayBrown centrifuge must yield crushed_centrifuged_tiny_clay");
        helper.succeed();
    }

    private static void assertContainsOutput(
            GameTestHelper helper, ItemStack[] outputs, Item expected, String message) {
        helper.assertTrue(
                Arrays.stream(outputs).anyMatch(stack -> !stack.isEmpty() && stack.is(expected)),
                message + ", got " + Arrays.toString(outputs));
    }

    private static void assertRawBlockRoundTrip(GameTestHelper helper, String materialName, boolean expectOreBlocks) {
        var material = GTMaterialRegistry.get(materialName);
        var raw = GTItems.getStack(MaterialPrefix.oreRaw, material);
        var blockRaw = GTBlocks.getStack(BlockMaterialPrefix.blockRaw, material);
        helper.assertTrue(!raw.isEmpty() && !blockRaw.isEmpty(), materialName + " must register oreRaw and blockRaw");
        helper.assertTrue(
                expectOreBlocks == !GTBlocks.getStack(BlockMaterialPrefix.ore, material).isEmpty()
                        && expectOreBlocks == !GTBlocks.getStack(BlockMaterialPrefix.oreSmall, material).isEmpty(),
                materialName + " ore block presence mismatch (expected " + expectOreBlocks + ")");

        var nineRaw = new ItemStack[9];
        Arrays.fill(nineRaw, raw.copy());
        var craftedBlock = craftGrid(helper, 3, 3, nineRaw);
        helper.assertTrue(
                craftedBlock.is(blockRaw.getItem()) && craftedBlock.getCount() == 1,
                materialName + " 9x oreRaw must craft 1x blockRaw, got " + craftedBlock);
        var craftedRaw = craftGrid(helper, 3, 3, blockRaw.copy());
        helper.assertTrue(
                craftedRaw.is(raw.getItem()) && craftedRaw.getCount() == 9,
                materialName + " 1x blockRaw must craft 9x oreRaw, got " + craftedRaw);

        var selector9 = new ItemStack(GTTechnological.selectorTag(9));
        var boxRow = MachineRecipeMaps.Boxinator.findRecipe(
                List.of(GTItems.getStack(MaterialPrefix.oreRaw, material, 9), selector9), List.of(), false, 9, 9);
        helper.assertTrue(
                boxRow != null
                        && boxRow.itemOutputs.length > 0
                        && boxRow.itemOutputs[0].is(blockRaw.getItem())
                        && boxRow.itemOutputs[0].getCount() == 1,
                materialName + " Boxinator must pack 9x oreRaw into 1x blockRaw");
        var unboxRow = MachineRecipeMaps.Unboxinator.findRecipe(List.of(blockRaw.copy()), List.of(), false, 9, 9);
        helper.assertTrue(
                unboxRow != null
                        && unboxRow.itemOutputs.length > 0
                        && unboxRow.itemOutputs[0].is(raw.getItem())
                        && unboxRow.itemOutputs[0].getCount() == 9,
                materialName + " Unboxinator must unpack 1x blockRaw into 9x oreRaw");
    }

    private static ItemStack craftGrid(GameTestHelper helper, int width, int height, ItemStack... items) {
        var grid = new TransientCraftingContainer(
                new AbstractContainerMenu(null, -1) {
                    @Override
                    public ItemStack quickMoveStack(Player player, int index) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean stillValid(Player player) {
                        return true;
                    }
                },
                width,
                height);
        for (int i = 0; i < items.length && i < width * height; i++) {
            grid.setItem(i, items[i].copy());
        }
        var level = helper.getLevel();
        var query = RecipeLookupCompat.craftingQuery(grid);
        var match = query.find(level.getRecipeManager(), level);
        return match == null ? ItemStack.EMPTY : query.assemble(match, level.registryAccess());
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void mortarGrindsMeatAndFishIntoMatchingDust(GameTestHelper helper) {
        for (String family : List.of("Fish", "Meat")) {
            for (String state : List.of("Raw", "Cooked", "Rotten")) {
                var material = GTMaterialRegistry.get(family + state);
                var ingot = GTItems.getStack(MaterialPrefix.ingot, material);
                var dust = GTItems.getStack(MaterialPrefix.dust, material);
                var row = MachineRecipeMaps.Mortar.findRecipe(List.of(ingot), List.of(), true, 1, 1);
                helper.assertTrue(!ingot.isEmpty() && !dust.isEmpty() && row != null
                                && row.itemOutputs.length == 1 && row.itemOutputs[0].is(dust.getItem())
                                && row.itemOutputs[0].getCount() == 1,
                        family + state + " must grind into one dust");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void grainAndQuartzFamiliesReachMachineRecipes(GameTestHelper helper) {
        for (String name : List.of("Rye", "Wheat", "Potato")) {
            var flour = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name));
            for (String meat : List.of("MeatRaw", "FishRaw", "MeatRotten", "FishRotten")) {
                var material = GTMaterialRegistry.get(meat);
                var dust = GTItems.getStack(MaterialPrefix.dust, material);
                var row = MachineRecipeMaps.Mixer.findRecipe(List.of(flour, dust), List.of(), false, 9, 9);
                var expected = GTItems.getStack(MaterialPrefix.ingot, material);
                helper.assertTrue(row != null && ItemStack.matches(row.itemOutputs[0], expected),
                        name + " must bind " + meat + " dust in the mixer");
            }
        }
        var selector = new ItemStack(GTTechnological.selectorTag(1));
        var powder = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Gunpowder"), 4);
        for (String name : List.of("Quartzite", "NetherQuartz", "Fluix")) {
            var silica = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name), 4);
            var row = MachineRecipeMaps.Press.findRecipe(List.of(selector, powder, silica), List.of(), false, 9, 9);
            helper.assertTrue(row != null && row.itemOutputs[0].is(Items.TNT),
                    name + " must work as silica in the press");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void pinkDiamondIsAnAlternativeForDiamondDustAndGems(GameTestHelper helper) {
        var pink = GTMaterialRegistry.get("PinkDiamond");
        var tag = TagKey.create(Registries.ITEM, Mc.gregtechId("technology/any_diamond_dust"));
        helper.assertTrue(GTItems.getStack(MaterialPrefix.dust, pink).is(tag),
                "diamond dust tag must include PinkDiamond");
        var gem = GTItems.getStack(MaterialPrefix.gem, pink);
        var molten = GeneratedRecipeResolver.byRegistryName("molten.netherite", 36);
        var row = MachineRecipeMaps.Bath.findRecipe(List.of(gem), List.of(molten), false, 9, 9);
        var result = GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("NetherizedDiamond"));
        helper.assertTrue(row != null && ItemStack.matches(row.itemOutputs[0], result),
                "PinkDiamond must accept a netherite bath");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void rawMeatAndFishDustSmokeButDoNotBlast(GameTestHelper helper) {
        // Meat has an explicit same-form food recipe. Fish uses the furnace's ingot output.
        assertSmoking(helper, "Meat", MaterialPrefix.dust);
        assertSmoking(helper, "Fish", MaterialPrefix.ingot);
        helper.succeed();
    }

    private static void assertSmoking(GameTestHelper helper, String family, MaterialPrefix output) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var raw = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(family + "Raw"));
        var cooked = GTItems.getStack(output, GTMaterialRegistry.get(family + "Cooked"));
        helper.assertTrue(!raw.isEmpty() && !cooked.isEmpty(), family + " cooking forms must exist");
        var result = TestRecipeCompat.assembleCooking(manager, RecipeType.SMOKING, raw, level);
        helper.assertTrue(ItemStack.matches(result, cooked), family + " smoking produced " + result + " instead of " + cooked);
        helper.assertTrue(!TestRecipeCompat.hasCookingRecipe(manager, RecipeType.BLASTING, raw, level),
                family + " dust must not match a blasting recipe");
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodenRollingPinRejectsLeafAlloyPlatesAndSticks(GameTestHelper helper) {
        var type = GTToolType.ROLLING_PIN;
        var patterns = GTToolRecipes.shaped(type);
        var wood = GTMaterialRegistry.get("Bamboo");
        var pattern = patterns.stream().filter(row -> GTToolRecipes.isWoodenRollingPin(type, row)).findFirst().orElseThrow();
        var recipe = new GTToolCraftingRecipe(Mc.gregtechId("test/rolling_pin"), type, patterns.indexOf(pattern));
        var sticks = GTToolPatternRecipe.specialIngredient(type, pattern, 'S');
        helper.assertTrue(recipe.acceptsMaterial(wood) && sticks.test(GTItems.getStack(MaterialPrefix.stick, wood)),
                "bamboo must work in a wooden rolling pin");
        for (String name : List.of("Steeleaf")) {
            var alloy = GTMaterialRegistry.get(name);
            var stick = GTItems.getStack(MaterialPrefix.stick, alloy);
            helper.assertTrue(!stick.isEmpty() && !GTItems.getStack(MaterialPrefix.plate, alloy).isEmpty(),
                    name + " plates and sticks must exist");
            helper.assertFalse(recipe.acceptsMaterial(alloy), name + " is not a wooden plate");
            helper.assertFalse(sticks.test(stick), name + " is not a wooden stick");
        }
        helper.succeed();
    }
}

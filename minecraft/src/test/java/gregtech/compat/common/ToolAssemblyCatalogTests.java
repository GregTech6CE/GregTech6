package gregtech.compat.common;

import gregtech.engine.material.FormIdentity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.MaterialItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.GTToolRecipes;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.recipe.SharpeningRecipes;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import gregtech.testcompat.TestRecipeCompat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolAssemblyCatalogTests {
    private ToolAssemblyCatalogTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void manualToolRowsMatchRegisteredRecipes(GameTestHelper helper) {
        var rows = MaterialAtlasTestFixtures.sharedCatalog();
        var ids = new HashSet<ResourceLocation>();
        var chisels = new HashSet<String>();
        var heads = new HashSet<String>();
        var registeredHeads = new HashSet<String>();
        for (var entry : GTToolRecipes.allHeads().entrySet()) {
            for (int i = 0; i < entry.getValue().size(); i++) {
                String path = "tool_heads/" + entry.getKey().id() + (i == 0 ? "" : "_" + i);
                if (helper.getLevel().getRecipeManager().byKey(Mc.gregtechId(path)).isPresent()) registeredHeads.add(path);
            }
        }
        var sampleMaterials = java.util.Set.of(
                Materials.Copper.resolve(),
                Materials.Bronze.resolve(),
                Materials.Iron.resolve(),
                Materials.Steel.resolve(),
                Materials.Diamond.resolve(),
                Materials.Jade.resolve());
        var verifiedRecipes = new HashSet<String>();
        var errors = new ArrayList<String>();
        int craftedChecks = 0;
        for (var row : rows) {
            var id = MaterialAtlas.toolId(row);
            if (!ids.add(id)) errors.add("duplicate viewer row " + id);
            String path;
            if (row.headAssembly()) {
                path = "tools/" + row.type().id() + "_assembly";
            } else {
                if (row.producesHead() && row.type() == GTToolType.CHISEL)
                    chisels.add(MaterialItem.getMaterial(row.output()).getName());
                path = (row.producesHead() ? "tool_heads/" : "tools/") + row.type().id()
                        + (row.patternIndex() == 0 ? "" : "_" + row.patternIndex());
                if (row.producesHead()) heads.add(path);
            }
            var body = row.producesHead()
                    ? MaterialItem.getMaterial(row.output())
                    : GTToolHelper.getHead(row.output());
            // Verify every registered recipe variant at least once plus representative materials,
            // instead of running 10k+ redundant crafting-grid assemblies over every material.
            if (verifiedRecipes.add(path) || (body != null && sampleMaterials.contains(body.resolve()))) {
                craftedChecks++;
                if (!crafts(helper, path, row.grid(), row.output()))
                    errors.add(id + " " + row.output() + " from " + row.grid());
            }
        }
        Mc.logger().info(
                "Checked {} viewer rows ({} crafted samples), {} head patterns, {} chisel materials",
                rows.size(),
                craftedChecks,
                heads.size(),
                chisels.size());
        helper.assertTrue(errors.isEmpty(), errors.size() + " invalid viewer grids: " + errors.stream().limit(32).toList());
        helper.assertTrue(heads.equals(registeredHeads), "displayed " + heads + ", registered " + registeredHeads);
        helper.assertTrue(chisels.containsAll(List.of("Copper", "Lead", "Bronze", "Iron", "WroughtIron", "Steel", "Diamond")),
                "missing chisel materials: " + chisels);
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.SCREWDRIVER && row.producesHead()
                        && MaterialItem.getMaterial(row.output()) == GTMaterialRegistry.get("Bronze")),
                "bronze screwdriver head");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.WRENCH && !row.producesHead()
                        && row.patternIndex() == 1), "gem wrench pattern");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.PICKAXE && row.headAssembly())
                        && rows.stream().anyMatch(row -> row.type() == GTToolType.PICKAXE && !row.headAssembly()
                                && !row.producesHead()), "pickaxe keeps assembly and early patterns");
        helper.assertTrue(rows.stream().anyMatch(row -> row.type() == GTToolType.GEM_PICK && row.headAssembly()
                        && GTToolHelper.getHead(row.output()) == Materials.Jade),
                "viewer catalog includes Jade gem-tipped pickaxe assembly");
        // Verify representative chisel materials (accepted vs coated/excluded) independently of catalog filtering.
        var acceptedSamples = List.of("Copper", "Lead", "Bronze", "Iron", "WroughtIron", "Steel", "Diamond");
        var rejectedSamples = List.of("SteelGalvanized", "NetherizedDiamond");
        var probeNames = new ArrayList<String>(acceptedSamples);
        probeNames.addAll(rejectedSamples);
        var craftable = new HashSet<String>();
        var excluded = new HashSet<String>();
        for (int index = 0; index < 2; index++) {
            boolean gem = index == 1;
            var sample = rows.stream().filter(row -> row.type() == GTToolType.CHISEL && row.producesHead()
                    && row.patternIndex() == (gem ? 1 : 0)).findFirst().orElseThrow();
            var slots = sample.grid();
            for (String name : probeNames) {
                var material = GTMaterialRegistry.get(name);
                var head = GTItems.getStack(MaterialPrefix.toolHeadChisel, material);
                if (head.isEmpty()) continue;
                var plate = GTItems.getCreativeStack(gem ? MaterialPrefix.plateGem : MaterialPrefix.plate, material);
                var stick = GTItems.getCreativeStack(MaterialPrefix.stick, material);
                if (plate.isEmpty() || stick.isEmpty()) continue;
                slots.set(gem ? 0 : 1, plate);
                slots.set(gem ? 3 : 4, stick);
                var path = gem ? "tool_heads/chisel_1" : "tool_heads/chisel";
                if (crafts(helper, path, slots, head)) craftable.add(material.getName());
                else excluded.add(material.getName());
            }
        }
        excluded.removeAll(craftable);
        helper.assertTrue(
                craftable.containsAll(acceptedSamples),
                "expected craftable chisel samples missing: " + craftable);
        helper.assertTrue(
                excluded.containsAll(rejectedSamples),
                "coated materials must be tested and rejected: " + excluded);
        for (String rejected : rejectedSamples) {
            helper.assertFalse(chisels.contains(rejected), "catalog must exclude rejected chisel material: " + rejected);
        }
        helper.succeed();
    }

    private static boolean crafts(GameTestHelper helper, String path, List<ItemStack> slots, ItemStack expected) {
        var level = helper.getLevel();
        var registered = RecipeLookupCompat.byKey(level.getRecipeManager(), Mc.gregtechId(path));
        if (!(registered instanceof net.minecraft.world.item.crafting.CraftingRecipe recipe)) return false;
        return TestRecipeCompat.matches(recipe, 3, 3, slots, level) == !expected.isEmpty()
                && ItemStack.matches(expected, TestRecipeCompat.assemble(recipe, 3, 3, slots, level.registryAccess()));
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void gemTippedPickaxeAssemblyCraftsWithExpectedStatsAndRejectsInvalidInputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        var jadeHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Jade, 1);
        var vanillaStick = new ItemStack(Items.STICK);
        var oakStick = GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("Oak"), 1);
        var plasticStick = GTItems.getStack(MaterialPrefix.stick, Materials.Plastic, 1);
        var ironStick = GTItems.getStack(MaterialPrefix.stick, Materials.Iron, 1);
        var steelDrillHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Steel, 1);
        helper.assertFalse(jadeHead.isEmpty() || oakStick.isEmpty() || plasticStick.isEmpty(),
                "gem head and GT handle sticks must be registered");

        // Same-metal parts merge in the composition, but their role is still composite.
        var drillComposition = ItemMaterialRegistry.get(steelDrillHead).orElseThrow();
        helper.assertTrue(drillComposition.components().size() == 1
                        && drillComposition.amount() == 8 * gregtech.api.material.GTValues.U,
                "Steel drill head must merge both roles in one 8U physical component");
        helper.assertTrue(MaterialEquivalence.pureForm(jadeHead) == null,
                "composite gem pickaxe head must not pass pure MaterialEquivalence.pureForm()");
        helper.assertTrue(MaterialEquivalence.pureForm(steelDrillHead) == null,
                "composite steel drill head must not pass pure MaterialEquivalence.pureForm()");
        helper.assertTrue(FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Jade.resolve())
                        .equals(ItemMaterialForms.itemForm(jadeHead)),
                "composite gem pickaxe head must resolve through ItemMaterialForms.itemForm()");
        helper.assertTrue(FormIdentity.item(MaterialPrefix.toolHeadDrill, Materials.Steel.resolve())
                        .equals(ItemMaterialForms.itemForm(steelDrillHead)),
                "composite steel drill head must resolve through ItemMaterialForms.itemForm()");

        // Jade gem-tipped pickaxe from crafting table (3x3) with vanilla wooden stick.
        var jadeQuery = RecipeLookupCompat.craftingQuery(grid(3, 3, jadeHead, vanillaStick));
        var jadeMatch = jadeQuery.find(manager, level);
        helper.assertTrue(jadeMatch != null, "Jade gem pickaxe head + vanilla stick must match crafting recipe");
        var jadePick = jadeQuery.assemble(jadeMatch, access);
        helper.assertTrue(jadePick.getItem() instanceof GTToolItem tool && tool.toolType() == GTToolType.GEM_PICK,
                "assembled item must be GEM_PICK");
        helper.assertTrue(GTToolHelper.isTool(jadePick) && GTToolHelper.isUsable(jadePick),
                "assembled Jade gem pickaxe must be a usable GT tool");
        helper.assertTrue(GTToolHelper.getHead(jadePick) == Materials.Jade
                        && GTToolHelper.getHandle(jadePick) == GTMaterialRegistry.get("Wood"),
                "assembled Jade gem pickaxe must store Jade head and Wood handle");
        int expectedJadeDurability = GTToolHelper.computeMaxDurability(GTToolType.GEM_PICK, Materials.Jade);
        helper.assertTrue(expectedJadeDurability == 12800
                        && jadePick.getMaxDamage() == expectedJadeDurability
                        && jadePick.getDamageValue() == 0,
                "Jade gem pickaxe must have 12800 max durability and 0 damage");
        helper.assertTrue(GTToolHelper.getHarvestLevel(jadePick) == Materials.Jade.getToolQuality()
                        && GTToolHelper.getHarvestLevel(jadePick) == 2
                        && GTToolHelper.getCombatDamage(jadePick) == 5.0F
                        && jadePick.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 8.0F,
                "Jade gem pickaxe must expose Jade harvest level, speed, and combat damage");
        helper.assertTrue(jadePick.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState())
                        && !jadePick.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),
                "Jade gem pickaxe (quality 2) harvests iron ore but not obsidian");
        helper.assertTrue(EnchantmentCompat.fortune(jadePick, level) == 3,
                "Jade gem pickaxe must receive Fortune III from material enchantments");
        var statsRoot = StackData.read(jadePick);
        helper.assertTrue(statsRoot != null && statsRoot.contains(GTToolHelper.ROOT),
                "assembled Jade gem pickaxe must carry GT.ToolStats data");
//? if >=1.21.1 {
        /*helper.assertTrue(Integer.valueOf(expectedJadeDurability)
                                .equals(jadePick.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE))
                        && Integer.valueOf(0)
                                .equals(jadePick.get(net.minecraft.core.component.DataComponents.DAMAGE))
                        && jadePick.has(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS),
                "1.21.1 Jade gem pickaxe must populate durability and attribute modifier components");
*///?}

        // GT handle sticks (Oak, Plastic) and 2x2 inventory grid also assemble with matching handle material.
        var oakQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, oakStick, jadeHead));
        var oakMatch = oakQuery.find(manager, level);
        helper.assertTrue(oakMatch != null, "Jade gem pickaxe head + Oak stick must match");
        var oakPick = oakQuery.assemble(oakMatch, access);
        helper.assertTrue(GTToolHelper.getHead(oakPick) == Materials.Jade
                        && GTToolHelper.getHandle(oakPick) == GTMaterialRegistry.get("Oak"),
                "Oak stick assembly must record Oak handle");

        var plasticQuery = RecipeLookupCompat.craftingQuery(grid(3, 3, jadeHead, plasticStick));
        var plasticMatch = plasticQuery.find(manager, level);
        helper.assertTrue(plasticMatch != null
                        && GTToolHelper.getHandle(plasticQuery.assemble(plasticMatch, access)) == Materials.Plastic,
                "Plastic stick assembly must record Plastic handle");

        // Other gems: Diamond (quality 3, harvests obsidian).
        var diamondHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Diamond, 1);
        var diamondQuery = RecipeLookupCompat.craftingQuery(grid(3, 3, diamondHead, vanillaStick));
        var diamondMatch = diamondQuery.find(manager, level);
        helper.assertTrue(diamondMatch != null, "Diamond gem pickaxe head + vanilla stick must match");
        var diamondPick = diamondQuery.assemble(diamondMatch, access);
        helper.assertTrue(GTToolHelper.getHead(diamondPick) == Materials.Diamond
                        && GTToolHelper.getHarvestLevel(diamondPick) == 3
                        && diamondPick.getMaxDamage()
                                == GTToolHelper.computeMaxDurability(GTToolType.GEM_PICK, Materials.Diamond)
                        && diamondPick.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),
                "Diamond gem pickaxe must harvest obsidian with quartered diamond durability");

        // Invalid head/handle/composite inputs must remain rejected.
        var emptyGemHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty, 1);
        var coalGemHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, GTMaterialRegistry.get("Coal"), 1);
        var redstoneGemHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Redstone, 1);
        var glassGemHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Glass, 1);
        helper.assertTrue(coalGemHead.isEmpty(), "Coal must not register a gem pickaxe head");
        helper.assertTrue(redstoneGemHead.isEmpty(), "Non-tool Redstone must not register a gem pickaxe head");
        helper.assertFalse(glassGemHead.isEmpty(), "Glass (gemFlawed && typemin(1)) must register a gem pickaxe head");
        helper.assertTrue(!emptyGemHead.isEmpty() && ItemMaterialForms.registeredForms(emptyGemHead.getItem())
                        .contains(FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty.resolve()))
                        && ItemMaterialRegistry.get(emptyGemHead).isEmpty(),
                "An unfilled gem head has a declaration even though it has no recovery components");
        helper.assertTrue(ItemMaterialForms.itemForm(emptyGemHead) == null,
                "Empty gem pickaxe head must not resolve through ItemMaterialForms.itemForm()");
        helper.assertTrue(RecipeLookupCompat.craftingQuery(grid(3, 3, emptyGemHead, vanillaStick)).find(manager, level) == null,
                "Empty gem pickaxe head must not craft");
        helper.assertTrue(RecipeLookupCompat.craftingQuery(grid(3, 3, glassGemHead, vanillaStick)).find(manager, level) == null,
                "Tier-1 Glass gem pickaxe head must not craft GEM_PICK");
        helper.assertTrue(RecipeLookupCompat.craftingQuery(grid(3, 3, jadeHead, ironStick)).find(manager, level) == null,
                "Jade gem pickaxe head must reject iron stick");
        helper.assertTrue(RecipeLookupCompat.craftingQuery(grid(3, 3, steelDrillHead, vanillaStick)).find(manager, level) == null,
                "Composite drill head must not match manual tool assembly");
        helper.assertTrue(RecipeLookupCompat.craftingQuery(grid(3, 3, jadeHead, vanillaStick, vanillaStick.copy()))
                        .find(manager, level) == null,
                "Extra occupied slot must not match gem pickaxe assembly");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void compositeProjectilesMatchGenerifierAndRejectEmptyForms(GameTestHelper helper) {
        var projectilePrefixes = List.of(
                MaterialPrefix.arrowGtWood,
                MaterialPrefix.arrowGtPlastic,
                MaterialPrefix.bulletGtSmall,
                MaterialPrefix.bulletGtMedium,
                MaterialPrefix.bulletGtLarge);
        for (var prefix : projectilePrefixes) {
            var rubyAmmo = GTItems.getStack(prefix, Materials.Ruby, 1);
            var sapphireAmmo = GTItems.getStack(prefix, Materials.Sapphire, 1);
            var emptyAmmo = GTItems.getStack(prefix, Materials.Empty, 1);
            helper.assertFalse(rubyAmmo.isEmpty() || sapphireAmmo.isEmpty() || emptyAmmo.isEmpty(),
                    prefix.getName() + " Ruby/Sapphire/Empty items must be registered");

            helper.assertTrue(MaterialEquivalence.pureForm(rubyAmmo) == null,
                    prefix.getName() + "/Ruby must not pass pure MaterialEquivalence.pureForm()");
            helper.assertTrue(FormIdentity.item(prefix, Materials.Ruby.resolve())
                            .equals(ItemMaterialForms.itemForm(rubyAmmo)),
                    prefix.getName() + "/Ruby must resolve through ItemMaterialForms.itemForm()");
            var generified = MachineRecipeMaps.Generifier.findRecipe(List.of(rubyAmmo), List.of(), true, 1, 1);
            helper.assertTrue(generified != null
                            && generified.itemOutputs.length == 1
                            && generified.itemOutputs[0].is(sapphireAmmo.getItem()),
                    prefix.getName() + "/Ruby must match Generifier recipe to Sapphire");

            helper.assertTrue(ItemMaterialForms.registeredForms(emptyAmmo.getItem())
                            .contains(FormIdentity.item(prefix, Materials.Empty.resolve()))
                            && ItemMaterialRegistry.get(emptyAmmo).isPresent(),
                    "Empty projectile must retain a declared role and shaft/casing material");
            helper.assertTrue(MaterialEquivalence.pureForm(emptyAmmo) == null
                            && ItemMaterialForms.itemForm(emptyAmmo) == null,
                    prefix.getName() + "/Empty must not resolve as a material form");
            helper.assertTrue(MachineRecipeMaps.Generifier.findRecipe(List.of(emptyAmmo), List.of(), true, 1, 1) == null,
                    prefix.getName() + "/Empty must not match Generifier");
        }
        helper.succeed();
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        return grid(width, height, List.of(items));
    }

    private static TransientCraftingContainer grid(int width, int height, List<ItemStack> items) {
        var menu = new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        var container = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.size() && i < container.getContainerSize(); i++) {
            container.setItem(i, items.get(i).copy());
        }
        return container;
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void atlasKeepsDirectHeadCraftingAcrossMachineRefresh(GameTestHelper helper) {
        var bronze = GTMaterialRegistry.get("Bronze");
        var bronzeRows = MaterialAtlasTestFixtures.sharedCatalog().stream()
                .filter(row -> (row.producesHead()
                                ? MaterialItem.getMaterial(row.output())
                                : GTToolHelper.getHead(row.output()))
                        == bronze)
                .toList();
        var atlas = new MaterialAtlas(bronzeRows, Map.of(), helper.getLevel());
        var head = GTItems.getStack(MaterialPrefix.toolHeadChisel, bronze);
        var page = atlas.pages(MaterialAtlas.Kind.MATERIAL).stream()
                .filter(p -> p.entry().material == bronze).findFirst().orElseThrow();
        var sharpening = SharpeningRecipes.entries().stream().filter(e -> e.recipe().itemOutputs.length > 0
                && e.recipe().itemOutputs[0].is(head.getItem())).findFirst().orElseThrow();
        for (int i = 0; i < 2; i++) {
            atlas.accept(sharpening.map(), sharpening.recipe(), 0);
            helper.assertTrue(page.entry().preview(head) instanceof MaterialAtlas.Assembly row
                            && row.tool() != null && row.tool().producesHead()
                            && row.id().equals(MaterialAtlas.toolId(row.tool()))
                            && crafts(helper, "tool_heads/chisel", row.grid(), head),
                    "bronze chisel head must preview direct crafting before and after refresh");
            atlas.clearMachineRecipes();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void materialFormBindingsAndAtlasDeduplicateOreAndUnifiedItems(GameTestHelper helper) {
        var redstone = Materials.Redstone;
        var oreStack = gregtech.content.registry.GTBlocks.getStack(
                gregtech.engine.prefix.BlockMaterialPrefix.ore, redstone);
        var oreId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(oreStack.getItem())
                .toString();
        var bindings = gregtech.engine.material.MaterialViews.catalog()
                .formBindings()
                .find(new gregtech.api.material.MaterialKey(redstone.getName()));
        var oreBindings = bindings.stream().filter(b -> b.id().equals(oreId)).toList();
        helper.assertTrue(
                oreBindings.size() == 1
                        && oreBindings.get(0).form().name().equals("ore")
                        && oreBindings.get(0).kind() == gregtech.api.material.form.MaterialFormKind.BLOCK,
                "gt6ce:ore_redstone must publish once as BLOCK/ore without an oreVanillastone duplicate");

        var oreComposition = ItemMaterialRegistry.get(oreStack).orElse(null);
        helper.assertTrue(
                oreComposition != null && oreComposition.amount() == 2 * gregtech.api.material.GTValues.U
                        && ItemMaterialForms.processingPrefix(oreStack.getItem()) == MaterialPrefix.oreVanillastone,
                "GT ore blocks must keep the stone-ore processing rule and independent 2U payload");
        helper.assertTrue(
                !gregtech.engine.machine.crucible.CrucibleItemInput.parse(oreStack).isEmpty(),
                "CrucibleItemInput must keep parsing GT ore blocks");

        var atlas = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(helper.getLevel());
        var page = atlas.pages(MaterialAtlas.Kind.MATERIAL).stream()
                .filter(p -> p.entry().material == redstone)
                .findFirst()
                .orElseThrow();
        var seenItems = new HashSet<net.minecraft.world.item.Item>();
        for (var form : page.entry().forms) {
            if (form.icon().isFluid()) continue;
            helper.assertTrue(
                    seenItems.add(form.stack().getItem()),
                    "MaterialAtlas must not list duplicate item form " + form.prefix() + " -> " + form.stack());
        }
        var hiddenDust = GTItems.getCreativeStack(MaterialPrefix.dust, redstone).getItem();
        helper.assertTrue(seenItems.contains(oreStack.getItem()), "Redstone atlas must include gt6ce:ore_redstone");
        helper.assertTrue(seenItems.contains(Items.REDSTONE), "Redstone atlas must include vanilla redstone dust");
        helper.assertTrue(!seenItems.contains(hiddenDust), "Redstone atlas must hide duplicated gt6ce:dust_redstone");
        helper.assertTrue(
                seenItems.contains(Items.REDSTONE_BLOCK), "Redstone atlas must canonicalize storage block to vanilla");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void oreProcessingAtlasIncludesRouteOutputsAndVanillaOres(GameTestHelper helper) {
        var atlas = new MaterialAtlas(List.of(), Map.of(), helper.getLevel());
        var targetMaterials = java.util.Set.of(
                Materials.Redstone.resolve(),
                GTMaterialRegistry.get("Cinnabar").resolve(),
                GTMaterialRegistry.get("Glowstone").resolve());
        for (var map : List.of(
                MachineRecipeMaps.Crusher,
                MachineRecipeMaps.Hammer,
                MachineRecipeMaps.Bath,
                MachineRecipeMaps.Sluice,
                MachineRecipeMaps.MagneticSeparator,
                MachineRecipeMaps.Centrifuge,
                MachineRecipeMaps.Sifting,
                MachineRecipeMaps.Shredder,
                MachineRecipeMaps.Anvil,
                MachineRecipeMaps.Mortar)) {
            map.visitDisplayRows((row, index) -> {
                if (touchesMaterials(row, targetMaterials)) atlas.accept(map, row, index);
            });
        }
        var orePages = atlas.pages(MaterialAtlas.Kind.ORE);
        var redstonePage = orePages.stream()
                .filter(p -> p.entry().material == Materials.Redstone)
                .findFirst()
                .orElseThrow();
        var hiddenDust = GTItems.getCreativeStack(MaterialPrefix.dust, Materials.Redstone).getItem();
        helper.assertTrue(
                redstonePage.oreOutputs().stream().anyMatch(s -> s.is(Items.REDSTONE)),
                "Redstone ore processing page must expose minecraft:redstone as an output for R lookup");
        helper.assertTrue(
                redstonePage.oreOutputs().stream().noneMatch(s -> s.is(hiddenDust)),
                "Redstone ore processing outputs must not expose hidden gt6ce:dust_redstone");
        helper.assertTrue(
                redstonePage.lookup().stream().anyMatch(s -> s.is(Items.REDSTONE_ORE))
                        && redstonePage.lookup().stream().anyMatch(s -> s.is(Items.DEEPSLATE_REDSTONE_ORE)),
                "Redstone ore processing lookup must include vanilla redstone ore blocks");
        helper.assertTrue(
                redstonePage.entry().forms.stream().noneMatch(f -> f.stack().is(Items.REDSTONE_ORE)),
                "Vanilla ore lookup must not pollute MaterialAtlas forms");

        for (String byproductSource : List.of("Cinnabar", "Glowstone")) {
            var mat = GTMaterialRegistry.get(byproductSource);
            var sourcePage = orePages.stream()
                    .filter(p -> p.entry().material == mat)
                    .findFirst()
                    .orElseThrow();
            helper.assertTrue(
                    sourcePage.oreOutputs().stream().anyMatch(s -> s.is(Items.REDSTONE)),
                    byproductSource + " ore processing page must keep minecraft:redstone byproduct output");
        }

        // Ore processing fluid outputs must preserve exact recipe amounts (e.g. non-1000 mB wash water),
        // never normalizing them through a 1000 mB creative fluid tank stack.
        boolean hasNonCanonicalFluidAmount = orePages.stream()
                .flatMap(p -> p.oreFluidOutputs().stream())
                .anyMatch(f -> f.amount() > 0 && f.amount() != 1000);
        helper.assertTrue(
                hasNonCanonicalFluidAmount,
                "Ore processing atlas must preserve non-1000 mB recipe fluid output amounts");

        // Static ORE category ordering (used by EMI with EmiRecipeSorting.none()) puts Redstone before Glowstone & Cinnabar.
        int redstoneIdx = orePages.indexOf(redstonePage);
        int glowstoneIdx = orePages.stream()
                .map(p -> p.entry().material)
                .toList()
                .indexOf(GTMaterialRegistry.get("Glowstone"));
        int cinnabarIdx = orePages.stream()
                .map(p -> p.entry().material)
                .toList()
                .indexOf(GTMaterialRegistry.get("Cinnabar"));
        helper.assertTrue(
                redstoneIdx >= 0 && redstoneIdx < glowstoneIdx && redstoneIdx < cinnabarIdx,
                "Redstone ore page must precede Glowstone and Cinnabar in Kind.ORE order");

        // Dynamic per-output lookup (used by JEI) always places the queried material's own ore page first.
        var redstoneOutputPages = atlas.orePagesForOutput(new ItemStack(Items.REDSTONE));
        helper.assertTrue(
                redstoneOutputPages.size() >= 3 && redstoneOutputPages.get(0).entry().material == Materials.Redstone,
                "Querying minecraft:redstone must place Redstone ore page first");
        var cinnabarDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Cinnabar"));
        var cinnabarOutputPages = atlas.orePagesForOutput(cinnabarDust);
        helper.assertTrue(
                !cinnabarOutputPages.isEmpty()
                        && cinnabarOutputPages.get(0).entry().material == GTMaterialRegistry.get("Cinnabar"),
                "Querying Cinnabar dust must place Cinnabar ore page first");
        var glowstoneOutputPages = atlas.orePagesForOutput(new ItemStack(Items.GLOWSTONE_DUST));
        helper.assertTrue(
                !glowstoneOutputPages.isEmpty()
                        && glowstoneOutputPages.get(0).entry().material == GTMaterialRegistry.get("Glowstone"),
                "Querying Glowstone dust must place Glowstone ore page first");
        var vanillaOrePages = atlas.orePagesForOutput(new ItemStack(Items.REDSTONE_ORE));
        helper.assertTrue(
                vanillaOrePages.size() == 1 && vanillaOrePages.get(0).entry().material == Materials.Redstone,
                "Querying vanilla redstone_ore must return Redstone ore page first");

        // Fractional dust piles (dustSmall / dustTiny) also resolve byproduct ore pages with own material first.
        for (MaterialPrefix pilePrefix : List.of(MaterialPrefix.dustSmall, MaterialPrefix.dustTiny)) {
            var pile = GTItems.getStack(pilePrefix, Materials.Redstone);
            var pilePages = atlas.orePagesForOutput(pile);
            helper.assertTrue(
                    pilePages.size() >= 3
                            && pilePages.get(0).entry().material == Materials.Redstone
                            && pilePages.stream().anyMatch(p -> p.entry().material == GTMaterialRegistry.get("Cinnabar"))
                            && pilePages.stream()
                                    .anyMatch(p -> p.entry().material == GTMaterialRegistry.get("Glowstone")),
                    "Querying " + pilePrefix.getName()
                            + "/Redstone must place Redstone first and include Cinnabar and Glowstone");
        }
        // Gems are only produced by Redstone's own sifting route, never by Cinnabar or Glowstone.
        var gemFlawless = GTItems.getStack(MaterialPrefix.gemFlawless, Materials.Redstone);
        var gemPages = atlas.orePagesForOutput(gemFlawless);
        helper.assertTrue(
                gemPages.size() == 1 && gemPages.get(0).entry().material == Materials.Redstone,
                "Querying gemFlawless/Redstone must only return Redstone ore page");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void rollingPinRecipesAndAtlasRespectMaterialWhitelist(GameTestHelper helper) {
        var rows = MaterialAtlasTestFixtures.sharedCatalog();
        var pins = rows.stream().filter(row -> row.type() == GTToolType.ROLLING_PIN).toList();
        var ingots = pins.stream().filter(row -> row.patternIndex() == 0).toList();
        long expectedIngots = GTMaterialRegistry.allMaterials().stream()
                .filter(m -> m.isValid() && m.resolve() == m)
                .filter(m -> !m.has(gregtech.api.material.MaterialProperty.WOOD)
                        && gregtech.content.tool.OriginalToolMaterials.acceptsHead(
                                GTToolType.ROLLING_PIN.definition(), m))
                .filter(m -> !GTItems.getStack(MaterialPrefix.ingot, m).isEmpty()
                        && !GTItems.getStack(MaterialPrefix.stick, m).isEmpty())
                .count();
        helper.assertTrue(
                !ingots.isEmpty() && ingots.size() == expectedIngots,
                "rolling pin ingot recipes must match whitelisted materials (" + expectedIngots + "), got "
                        + ingots.size());
        for (var row : ingots) {
            helper.assertTrue(crafts(helper, "tools/rolling_pin", row.grid(), row.output()),
                    "rolling pin must craft from " + GTToolHelper.getHead(row.output()).getName());
        }

        var pages = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(helper.getLevel()).pages(MaterialAtlas.Kind.MATERIAL);
        var pinItem = ingots.get(0).output().getItem();
        for (var material : List.of(Materials.Iron, Materials.Steel, Materials.Copper)) {
            var stick = GTItems.getStack(MaterialPrefix.stick, material);
            var ingot = GTItems.getStack(MaterialPrefix.ingot, material);
            helper.assertFalse(stick.isEmpty() || ingot.isEmpty(), "missing rolling pin inputs for " + material);
            var slots = ingots.get(0).grid();
            slots.set(2, stick);
            slots.set(4, ingot);
            slots.set(6, stick.copy());
            helper.assertTrue(crafts(helper, "tools/rolling_pin", slots, ItemStack.EMPTY),
                    material + " must not craft a rolling pin");
            helper.assertFalse(pins.stream().anyMatch(row -> GTToolHelper.getHead(row.output()) == material),
                    material + " rolling pin must not appear in the catalog");
            var page = pages.stream().filter(p -> p.entry().material == material).findFirst().orElseThrow();
            helper.assertFalse(page.entry().tools.stream().anyMatch(tool -> tool.output().is(pinItem)),
                    material + " rolling pin must not appear in the atlas");
        }

        for (int index : List.of(1, 2)) {
            var row = pins.stream().filter(pin -> pin.patternIndex() == index).findFirst().orElseThrow();
            var slots = row.grid();
            slots.set(2, new ItemStack(Items.STICK));
            slots.set(6, GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("Oak")));
            helper.assertTrue(crafts(helper, "tools/rolling_pin_" + index, slots, row.output()),
                    "wooden rolling pin must accept mixed sticks for pattern " + index);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void flintAndTinderWhitelistEnforcesFormsAndAtlasMetadata(GameTestHelper helper) {
        var rows = MaterialAtlasTestFixtures.sharedCatalog();
        var flintRows = rows.stream()
                .filter(row -> row.type() == GTToolType.FLINT_AND_TINDER && !row.producesHead())
                .toList();
        long expectedFlintRows = GTMaterialRegistry.allMaterials().stream()
                .filter(m -> m.isValid() && m.resolve() == m)
                .filter(m -> !gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(m).isEmpty())
                .count();
        helper.assertTrue(
                !flintRows.isEmpty() && flintRows.size() == expectedFlintRows,
                "flint-and-tinder catalog rows must match whitelisted materials (" + expectedFlintRows + "), got "
                        + flintRows.size());
        var flint = new ItemStack(Items.FLINT);
        var keyFlintMaterials = java.util.Set.of("Iron", "Steel", "Gold", "Pyrite", "RedJasper", "Phosphorus");
        var seenStrikerForms = new HashSet<String>();
        for (var row : flintRows) {
            var material = GTToolHelper.getHead(row.output());
            var allowed = gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(material);
            helper.assertTrue(!allowed.isEmpty(), "non-whitelisted flint-and-tinder row: " + material.getName());
            boolean alwaysCraft = keyFlintMaterials.contains(material.getName());
            for (var striker : row.inputs().get(0)) {
                var form = gregtech.engine.material.ItemMaterialForms.usableFormOf(striker);
                String formKey = form != null ? form.name() : striker.getItem().toString();
                if (!alwaysCraft && !seenStrikerForms.add(formKey)) continue;
                var slots = List.of(
                        striker,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY,
                        flint,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY);
                helper.assertTrue(
                        crafts(helper, "tools/flint_and_tinder", slots, row.output()),
                        "catalog flint-and-tinder striker must craft: " + material.getName() + " " + striker);
            }
        }

        // Wrong striking forms for whitelisted materials and non-whitelisted materials must all be rejected.
        var rejectedInputs = List.of(
                GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("RedJasper")),
                GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("Pyrite")),
                GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("NetherizedDiamond")),
                GTItems.getStack(MaterialPrefix.gem, Materials.Redstone),
                GTItems.getStack(MaterialPrefix.gemChipped, Materials.Redstone),
                GTItems.getStack(MaterialPrefix.rockGt, Materials.Redstone),
                GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("Glowstone")),
                GTItems.getStack(MaterialPrefix.gem, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.gemChipped, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.nugget, Materials.Copper));
        for (var invalidStriker : rejectedInputs) {
            helper.assertFalse(invalidStriker.isEmpty(), "rejected test fixture stack must exist");
            var slots = List.of(
                    invalidStriker,
                    ItemStack.EMPTY,
                    ItemStack.EMPTY,
                    ItemStack.EMPTY,
                    flint,
                    ItemStack.EMPTY,
                    ItemStack.EMPTY,
                    ItemStack.EMPTY,
                    ItemStack.EMPTY);
            helper.assertTrue(
                    crafts(helper, "tools/flint_and_tinder", slots, ItemStack.EMPTY),
                    "invalid flint-and-tinder striker must be rejected: " + invalidStriker);
        }

        // Live atlas metadata wiring smoke (exhaustive AtlasPanel gating rules live in AtlasPanelTest).
        var atlas = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(helper.getLevel());
        var byMaterial = new java.util.IdentityHashMap<gregtech.api.material.GTMaterial, MaterialAtlas.Page>();
        for (var page : atlas.pages(MaterialAtlas.Kind.MATERIAL)) byMaterial.put(page.entry().material, page);

        var redstonePage = byMaterial.get(Materials.Redstone);
        helper.assertTrue(
                redstonePage != null && redstonePage.entry().tools.isEmpty() && !AtlasPanel.showsToolStats(redstonePage),
                "Redstone atlas page must have no tools or tool stats");
        var pyritePage = byMaterial.get(GTMaterialRegistry.get("Pyrite"));
        helper.assertTrue(
                pyritePage != null
                        && pyritePage.entry().tools.size() == 1
                        && pyritePage.entry().tools.get(0).tool().type() == GTToolType.FLINT_AND_TINDER
                        && !AtlasPanel.showsToolStats(pyritePage)
                        && !AtlasPanel.showsHandleMaterial(pyritePage.entry()),
                "Pyrite atlas page must only list flint and tinder without tool stats or handle");
        var steelPage = byMaterial.get(Materials.Steel);
        helper.assertTrue(
                steelPage != null
                        && AtlasPanel.showsToolStats(steelPage)
                        && AtlasPanel.showsHandleMaterial(steelPage.entry()),
                "Steel atlas page must show tool stats and handle material");
        helper.succeed();
    }

    private static boolean touchesMaterials(
            gregtech.engine.recipe.Recipe row, java.util.Set<gregtech.api.material.GTMaterial> targets) {
        for (var stack : row.itemInputs) {
            if (isMaterialStack(stack, targets)) return true;
        }
        for (var stack : row.itemOutputs) {
            if (isMaterialStack(stack, targets)) return true;
        }
        return false;
    }

    private static boolean isMaterialStack(
            ItemStack stack, java.util.Set<gregtech.api.material.GTMaterial> targets) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.is(Items.REDSTONE)
                || stack.is(Items.REDSTONE_ORE)
                || stack.is(Items.DEEPSLATE_REDSTONE_ORE)
                || stack.is(Items.GLOWSTONE_DUST)
                || stack.is(Items.GLOWSTONE)) {
            return true;
        }
        var form = gregtech.engine.material.ItemMaterialForms.usableFormOf(stack);
        return form != null && targets.contains(form.material().resolve());
    }
}

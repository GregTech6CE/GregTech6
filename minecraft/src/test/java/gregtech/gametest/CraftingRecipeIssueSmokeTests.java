package gregtech.gametest;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.AutocraftingRecipes;
import gregtech.content.recipe.CraftingGridView;
import gregtech.content.recipe.CraftingRecipeCompat;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.FiniteFluidCraftingIngredient;
import gregtech.content.recipe.GTShapedCraftingRecipe;
import gregtech.content.recipe.GTShapelessCraftingRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.AdvancedCraftingTransfer;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.network.PacketFillAdvancedCrafting;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fluids.FluidStack;
//?}

/** Data-driven smoke regressions for fixed crafting-table issues; see docs/development/validation/checks/gametest.md. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CraftingRecipeIssueSmokeTests {
    // Runtime rows only. Static source checks for the remaining fixed issues live in the core
    // crafting-issue-static-cases table; this table is the runtime authority for match/assemble.
    private static final Set<String> RUNTIME_ISSUES = Set.of(
            "2", "148", "151", "155", "157", "176", "209", "312", "326", "345", "346", "352", "398", "435");

    // Checks the table covers every runtime issue.
    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void tableCoversEveryRuntimeIssue(GameTestHelper helper) {
        var rows = loadRows();
        var issues = new HashSet<String>();
        for (var row : rows) {
            issues.add(row.issue());
            helper.assertFalse(row.issue().isEmpty(), "empty issue in " + row);
            helper.assertTrue(row.level().equals("R"), "bad level in " + row);
            helper.assertFalse(row.recipe().isEmpty(), "empty recipe in " + row);
        }
        helper.assertTrue(issues.equals(RUNTIME_ISSUES), "issue coverage " + issues);
        helper.succeed();
    }

    // Runs every runtime row and reports all row failures together.
    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void runtimeCasesMatchAndAssemble(GameTestHelper helper) {
        runLevel(helper, "R", CraftingRecipeIssueSmokeTests::checkRuntime);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void autocrafterReturnsPartiallyDrainedJug(GameTestHelper helper) {
        var oil = GTDrinks.fluidForField("Oil_Seed");
        var jug = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        helper.assertTrue(jug.fill(new FluidStack(oil, 2000), FluidCompat.EXECUTE) == 2000, "jug could not hold seed oil");
        var filled = jug.getContainer();
        var bottles = BottleItem.emptyBottle();
        var plan = autocraft(helper, filled, bottles, bottles, bottles, bottles);
        helper.assertTrue(plan != null, "finite bottle recipe is available to the autocrafter");
        helper.assertTrue(plan.itemOutputs.length == 2, "autocrafter should return both bottles and jug");
        helper.assertTrue(plan.itemOutputs[0].is(item("gt6ce:seed_oil")) && plan.itemOutputs[0].getCount() == 4,
                "autocrafter should fill all four bottles");
        var remainder = StackCompat.fluidContained(plan.itemOutputs[1]);
        helper.assertTrue(plan.itemOutputs[1].is(filled.getItem())
                        && remainder.getFluid() == oil && remainder.getAmount() == 1000,
                "autocrafter should return the jug with 1000 mB of seed oil");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void mirroredFiniteRecipeDrainsTheMatchedSlot(GameTestHelper helper) {
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/mirrored_finite_ingredients");
        var ingredients = overlappingJugIngredients();
        var base = GTShapedCraftingRecipe.shaped(id, "", CraftingBookCategory.MISC, 2, 1, ingredients, new ItemStack(Items.DIAMOND));
        var recipe = new ToolShapedRecipe(base, true);
        var inputs = List.of(seedOilJug(1000), seedOilJug(2000));
        helper.assertTrue(matches(helper, recipe, 2, 1, inputs), "both orientations should match these jugs");
        var remains = remainders(recipe, 2, 1, inputs);
        helper.assertTrue(remains.get(0).isEmpty() && StackCompat.fluidContained(remains.get(1)).getAmount() == 1000,
                "the native mirror-first match must consume the left jug and drain the right jug");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void shapelessFiniteRecipeDrainsOnlyOneAssignedVessel(GameTestHelper helper) {
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/shapeless_finite_ingredients");
        var base = new GTShapelessCraftingRecipe(id, "", CraftingBookCategory.MISC, new ItemStack(Items.DIAMOND),
                overlappingJugIngredients()) {};
        var recipe = new FiniteBottleFillingRecipe(base);
        var inputs = List.of(seedOilJug(2000), seedOilJug(2000));
        helper.assertTrue(matches(helper, recipe, 2, 1, inputs), "one jug can fill each ingredient");
        var vessels = remainders(recipe, 2, 1, inputs).stream().filter(stack -> !stack.isEmpty()).toList();
        helper.assertTrue(vessels.size() == 1 && StackCompat.fluidContained(vessels.get(0)).getAmount() == 1000,
                "only the jug assigned to the finite ingredient should be returned, with 1000 mB left");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void compoundFluidAlternativeUsesMatchedRemainder(GameTestHelper helper) {
        var finite = overlappingJugIngredients().get(0);
        var compound = CompoundIngredient.of(Ingredient.of(Items.HONEY_BOTTLE), finite);
        var base = GTShapedCraftingRecipe.shaped(transferId(), "", CraftingBookCategory.MISC, 1, 1,
                NonNullList.of(Ingredient.EMPTY, compound), new ItemStack(Items.DIAMOND));
        var recipe = new ToolShapedRecipe(base, false);
        var oil = List.of(seedOilJug(2000));
        var honey = List.of(new ItemStack(Items.HONEY_BOTTLE));
        helper.assertTrue(FiniteFluidCraftingIngredient.contains(compound)
                        && matches(helper, recipe, 1, 1, oil) && matches(helper, recipe, 1, 1, honey),
                "the same slot should recognize both the finite and ordinary alternatives");
        helper.assertTrue(StackCompat.fluidContained(remainders(recipe, 1, 1, oil).get(0)).getAmount() == 1000,
                "the finite alternative should return its partially drained vessel");
        helper.assertTrue(remainders(recipe, 1, 1, honey).get(0).is(Items.GLASS_BOTTLE),
                "the ordinary alternative should retain its native bottle remainder");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferKeepsOnlyEligiblePayloadForItsSlot(GameTestHelper helper) {
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        var menu = new AdvancedCraftingMenu(1, player.getInventory());
        var ingredients = overlappingJugIngredients();
        java.util.Collections.swap(ingredients, 0, 1);
        var base = GTShapedCraftingRecipe.shaped(transferId(), "", CraftingBookCategory.MISC, 2, 1,
                ingredients, new ItemStack(Items.DIAMOND));
        var layout = new ArrayList<>(ingredients);
        while (layout.size() < 9) layout.add(Ingredient.EMPTY);
        var recipe = new AdvancedCraftingTransfer.Recipe(new ToolShapedRecipe(base, false), layout);
        var oil = seedOilJug(2000);
        var water = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        water.fill(new FluidStack(Fluids.WATER, 2000), FluidCompat.EXECUTE);
        player.getInventory().setItem(9, oil);
        player.getInventory().setItem(10, water.getContainer());
        var plan = AdvancedCraftingTransfer.select(recipe, helper.getLevel(), player, menu, 1).placement();
        helper.assertTrue(plan != null && StackCompat.sameItem(water.getContainer(), plan.grid().get(0))
                        && StackCompat.sameItem(oil, plan.grid().get(1)),
                "the generic slot should leave the only matching oil jug for the finite slot");
        helper.assertTrue(StackCompat.sameItem(player.getInventory().getItem(9), oil)
                        && StackCompat.sameItem(player.getInventory().getItem(10), water.getContainer()),
                "availability and transfer planning should never consume or alter real slots");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferPacketHonorsCountAndCarriesStackableOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        var product = item("gt6ce:seed_oil");
        var recipeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
        var recipe = AdvancedCraftingTransfer.find(level, recipeId);
        helper.assertTrue(recipe != null && recipe.recipe() instanceof FiniteBottleFillingRecipe,
                "the installed four-bottle seed oil recipe supports finite transfer");
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var table = worktable.table();
            var player = worktable.player();
            var inventory = player.getInventory();
            helper.assertTrue(menu.transferInputSources().stream().allMatch(slot -> slot.mayPickup(player)),
                    "an empty slot is a valid transfer participant");
            var oil = seedOilJug(2000);
            var bottles = BottleItem.emptyBottle().copyWithCount(3);
            inventory.setItem(9, oil.copy());
            inventory.setItem(10, bottles.copy());
            var selection = AdvancedCraftingTransfer.select(recipe, level, player, menu, 1);
            helper.assertTrue(selection.placement() == null
                            && selection.available().stream().filter(available -> !available).count() == 1,
                    "with three empty bottles, exactly one requirement is missing: " + selection.available());
            var single = new PacketFillAdvancedCrafting(menu.containerId, recipeId, 1,
                    AdvancedCraftingTransfer.Destination.INVENTORY);
            single.apply(player);
            helper.assertTrue(menu.craftingSlots().stream().noneMatch(slot -> slot.hasItem())
                            && ItemStack.matches(inventory.getItem(9), oil)
                            && ItemStack.matches(inventory.getItem(10), bottles),
                    "a transfer with insufficient ingredients leaves every source and target untouched");

            table.items().setStackInSlot(0, BottleItem.emptyBottle().copyWithCount(16));
            single.apply(player);
            helper.assertTrue(inventory.countItem(product) == 4 && menu.getCarried().isEmpty(),
                    "a request for one craft makes four bottles even when the worktable can craft again");

            var cursor = new PacketFillAdvancedCrafting(menu.containerId, recipeId, 1,
                    AdvancedCraftingTransfer.Destination.CURSOR);
            inventory.setItem(9, seedOilJug(2000));
            cursor.apply(player);
            helper.assertTrue(menu.getCarried().is(product) && menu.getCarried().getCount() == 4,
                    "a cursor request puts the result on an empty cursor");
            cursor.apply(player);
            helper.assertTrue(menu.getCarried().is(product) && menu.getCarried().getCount() == 8,
                    "another request merges matching products on the same cursor");
            helper.assertTrue(inventory.countItem(product) == 4, "cursor requests keep backpack output unchanged");

            menu.craftingSlots().forEach(slot -> slot.set(ItemStack.EMPTY));
            table.items().setStackInSlot(0, BottleItem.emptyBottle().copyWithCount(16));
            table.items().setStackInSlot(1, seedOilJug(2000));
            table.items().setStackInSlot(2, seedOilJug(2000));
            new PacketFillAdvancedCrafting(menu.containerId, recipeId, 2, AdvancedCraftingTransfer.Destination.INVENTORY)
                    .apply(player);
            helper.assertTrue(inventory.countItem(product) == 12 && menu.getCarried().getCount() == 8
                            && !table.craftOutput(recipeId).isEmpty(),
                    "a two-craft request adds eight bottles, keeps the cursor intact and leaves a third craft available");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferRejectsConflictingBlueprint(GameTestHelper helper) {
        var level = helper.getLevel();
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            var request = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.CURSOR);
            var recipe = AdvancedCraftingTransfer.find(level, id);
            var blueprint = new ItemStack(item("gt6ce:blueprint"));
            var cells = new ItemStack[9];
            java.util.Arrays.fill(cells, ItemStack.EMPTY);
            cells[8] = new ItemStack(Items.DIAMOND);
            CraftingBlueprintData.writeItem(level, blueprint, cells);
            menu.getSlot(0).set(blueprint);
            var inventory = player.getInventory();
            var bottle = BottleItem.emptyBottle();
            var filledJug = seedOilJug(2000);
            inventory.setItem(9, filledJug.copy());
            inventory.setItem(10, bottle.copyWithCount(4));
            var selection = AdvancedCraftingTransfer.select(recipe, level, player, menu, 1);
            helper.assertTrue(selection.blueprintConflict() && selection.placement() == null,
                    "a blueprint filling an extra grid slot conflicts with the requested recipe");
            request.apply(player);
            helper.assertTrue(menu.craftingSlots().stream().noneMatch(slot -> slot.hasItem()) && menu.getCarried().isEmpty()
                            && ItemStack.matches(inventory.getItem(9), filledJug) && inventory.getItem(10).getCount() == 4,
                    "an incompatible blueprint must leave every ingredient in place");

            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferUsesRearrangedBlueprint(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var level = helper.getLevel();
            var menu = worktable.menu();
            var table = worktable.table();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            var blueprint = new ItemStack(item("gt6ce:blueprint"));
            var jug = seedOilJug(2000);
            var cells = emptyGrid(3, 3).toArray(ItemStack[]::new);
            for (int i = 0; i < 4; i++) cells[i] = BottleItem.emptyBottle();
            cells[8] = jug;
            CraftingBlueprintData.writeItem(level, blueprint, cells);
            menu.getSlot(0).set(blueprint);
            table.items().setStackInSlot(0, BottleItem.emptyBottle().copyWithCount(4));
            table.items().setStackInSlot(1, jug.copy());
            var expected = table.craftOutput(id);
            helper.assertTrue(expected.is(item("gt6ce:seed_oil")) && expected.getCount() == 4,
                    "the worktable should accept the five ingredients in this shapeless blueprint");

            new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL).apply(player);
            helper.assertTrue(ItemStack.matches(menu.craftingSlots().get(8).getItem(), jug)
                            && menu.craftingSlots().stream().filter(slot -> slot.hasItem()).count() == 5,
                    "fill should use the slot assigned to the jug by the blueprint");
            new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.CURSOR).apply(player);
            helper.assertTrue(ItemStack.matches(expected, menu.getCarried()), "the packet should craft the displayed result");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferCompletesPartialBlueprint(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var table = worktable.table();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x1");
            var bottle = BottleItem.emptyBottle();
            var jug = seedOilJug(2000);
            var grid = menu.craftingSlots();
            for (int cell = 0; cell < grid.size(); cell++) {
                grid.forEach(slot -> slot.set(ItemStack.EMPTY));
                grid.get(cell).set(bottle.copy());
                menu.getSlot(0).set(new ItemStack(item("gt6ce:empty_blueprint")));
                menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
                helper.assertTrue(menu.blueprint().is(item("gt6ce:blueprint")), "a player can write a one-cell blueprint");
                grid.get(cell).set(ItemStack.EMPTY);
                table.items().setStackInSlot(0, bottle.copy());
                table.items().setStackInSlot(1, jug.copy());

                new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL).apply(player);
                helper.assertTrue(ItemStack.matches(grid.get(cell).getItem(), bottle)
                                && grid.stream().filter(slot -> slot.hasItem()).count() == 2
                                && table.craftOutput(id).is(item("gt6ce:seed_oil")),
                        "fill the partial blueprint with real inputs at every bottle position, cell " + cell);
            }
            menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            helper.assertTrue(menu.getCarried().is(item("gt6ce:seed_oil")) && menu.getCarried().getCount() == 1,
                    "the filled grid must craft from a normal result click");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferUsesPhysicalSpaceFreedByIngredients(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x1");
            var grid = menu.craftingSlots();
            var inventory = menu.transferInventorySlots();
            var bottle = BottleItem.emptyBottle();
            var jug = seedOilJug(2000);
            var diamond = new ItemStack(Items.DIAMOND);
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            for (int singleSlot : new int[] {0, 1, -1}) {
                grid.forEach(slot -> slot.set(ItemStack.EMPTY));
                grid.get(0).set(jug.copy());
                grid.get(1).set(diamond.copy());
                inventory.forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
                for (int slot = 0; slot < 2; slot++)
                    inventory.get(slot).set(bottle.copyWithCount(slot == singleSlot ? 1 : bottle.getMaxStackSize()));
                var sources = menu.transferInputSources();
                var before = sources.stream().map(slot -> slot.getItem().copy()).toList();

                fill.apply(player);
                if (singleSlot < 0) {
                    for (int slot = 0; slot < sources.size(); slot++)
                        helper.assertTrue(ItemStack.matches(before.get(slot), sources.get(slot).getItem()),
                                "a genuinely full inventory leaves slot " + slot + " unchanged");
                } else {
                    helper.assertTrue(ItemStack.matches(grid.get(0).getItem(), jug)
                                    && ItemStack.matches(grid.get(1).getItem(), bottle)
                                    && ItemStack.matches(inventory.get(singleSlot).getItem(), diamond)
                                    && inventory.get(1 - singleSlot).getItem().getCount() == bottle.getMaxStackSize(),
                            "fill frees the singleton slot for the displaced diamond in either source order");
                }
            }
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillsOrdinaryRecipeAtRecordedCell(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var level = helper.getLevel();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("minecraft", "orange_dye_from_orange_tulip");
            helper.assertTrue(level.getRecipeManager().byKey(id).isPresent(), "the ordinary tulip recipe is installed");
            helper.assertTrue(menu.supportsBlueprintTransfer(), "the current menu advertises blueprint transfer on open");
            var grid = menu.craftingSlots();
            var flower = new ItemStack(Items.ORANGE_TULIP);
            player.getInventory().setItem(0, flower.copy());
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            fill.apply(player);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.ORANGE_TULIP) && grid.stream().noneMatch(slot -> slot.hasItem()),
                    "without a written blueprint ordinary recipes remain on the viewer's native path");

            grid.get(8).set(flower.copy());
            menu.getSlot(0).set(new ItemStack(item("gt6ce:empty_blueprint")));
            menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
            grid.get(8).set(ItemStack.EMPTY);
            helper.assertTrue(ItemStack.matches(CraftingBlueprintData.readItem(level, menu.blueprint())[8], flower),
                    "the written blueprint records the physical ninth cell");
            var ordinary = AdvancedCraftingTransfer.find(level, id, menu.blueprint());
            var finite = AdvancedCraftingTransfer.find(level, ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x1"));
            helper.assertTrue(ordinary != null, "the written blueprint selects the standard tulip recipe");
            helper.assertTrue(finite != null, "the finite-fluid control recipe is installed");
            menu.setData(0, menu.modes());
            helper.assertTrue(!menu.supportsTransfer(ordinary) && menu.supportsTransfer(finite),
                    "a host advertising the earlier transfer protocol supports only finite-fluid requests");
            menu.broadcastChanges();
            fill.apply(player);
            helper.assertTrue(player.getInventory().getItem(0).isEmpty() && ItemStack.matches(grid.get(8).getItem(), flower)
                            && grid.stream().filter(slot -> slot.hasItem()).count() == 1,
                    "the real tulip must fill its ninth-cell ghost");
            menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            helper.assertTrue(menu.getCarried().is(Items.ORANGE_DYE) && menu.getCarried().getCount() == 1,
                    "a normal result click consumes the tulip and crafts orange dye");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillPreservesFormConversionPositions(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var level = helper.getLevel();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "form_conversion/ingot_to_nugget/gold_1");
            var row = level.getRecipeManager().byKey(id).orElseThrow();
//? if >=1.21.1 {
            /*var recipe = (CraftingRecipe) row.value();
*///?} else {
            var recipe = (CraftingRecipe) row;
//?}
            var gold = new ItemStack(Items.GOLD_INGOT);
            player.getInventory().setItem(0, gold.copy());
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            var grid = menu.craftingSlots();
            for (int cell : new int[] {7, 8}) {
                var cells = emptyGrid(3, 3).toArray(ItemStack[]::new);
                cells[cell] = gold.copy();
                var blueprint = new ItemStack(item("gt6ce:blueprint"));
                CraftingBlueprintData.writeItem(level, blueprint, cells);
                menu.getSlot(0).set(blueprint);
                fill.apply(player);
                if (cell == 7)
                    helper.assertTrue(grid.stream().noneMatch(slot -> slot.hasItem()) && ItemStack.matches(player.getInventory().getItem(0), gold),
                            "the other conversion's slot cannot receive the nugget recipe");
            }
            helper.assertTrue(ItemStack.matches(grid.get(8).getItem(), gold) && player.getInventory().getItem(0).isEmpty(),
                    "fill the legal ninth-cell nugget blueprint from player storage");
            menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            helper.assertTrue(ItemStack.matches(menu.getCarried(), recipe.getResultItem(level.registryAccess()))
                            && menu.getCarried().getCount() == 9,
                    "the pinned native conversion consumes the ingot and produces its nine nuggets");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillsGoldBilletsFromFullAndPartialBlueprints(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var level = helper.getLevel();
            var player = worktable.player();
            var grid = menu.craftingSlots();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "form_conversion/ingot_to_billet/gold_2");
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            var gold = new ItemStack(Items.GOLD_INGOT);
            helper.assertTrue(AdvancedCraftingTransfer.find(level, id, menu.blueprint()) == null,
                    "the unmarked worktable uses the viewer's native transfer for gold billets");

            for (boolean full : new boolean[] {true, false}) {
                if (full) grid.get(7).set(gold.copy());
                grid.get(8).set(gold.copy());
                menu.getSlot(0).set(new ItemStack(item("gt6ce:empty_blueprint")));
                menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
                var written = menu.blueprint().copy();
                grid.forEach(slot -> slot.set(ItemStack.EMPTY));
                var transfer = AdvancedCraftingTransfer.find(level, id, written);
                helper.assertTrue(transfer != null, "the written blueprint selects the native gold billet recipe");
                if (full) {
                    helper.assertTrue(menu.supportsTransfer(transfer), "the current host supports gold billet blueprint fills");
                    menu.setData(0, menu.modes() | (1 << 6));
                    helper.assertFalse(menu.supportsTransfer(transfer), "a host with earlier blueprint support cannot fill gold billets");
                    menu.broadcastChanges();
                }
                if (!full) {
                    var preview = worktable.table().preview();
                    helper.assertTrue(preview.is(Items.GOLD_NUGGET) && preview.getCount() == 9,
                            "the ninth-cell blueprint can already produce nine gold nuggets");
                }

                player.getInventory().setItem(0, gold.copy());
                fill.apply(player);
                helper.assertTrue(grid.stream().noneMatch(slot -> slot.hasItem())
                                && ItemStack.matches(player.getInventory().getItem(0), gold),
                        "ghost cells do not supply the second real ingot");

                player.getInventory().setItem(0, gold.copyWithCount(2));
                fill.apply(player);
                helper.assertTrue(ItemStack.matches(grid.get(8).getItem(), gold)
                                && (!full || ItemStack.matches(grid.get(7).getItem(), gold))
                                && grid.stream().filter(slot -> slot.hasItem()).count() == 2
                                && player.getInventory().getItem(0).isEmpty(),
                        "fill the recorded cells and use a free cell when only the ninth was recorded");

                var expected = transfer.recipe().getResultItem(level.registryAccess());
                menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
                helper.assertTrue(ItemStack.matches(menu.getCarried(), expected) && expected.getCount() == 3
                                && grid.stream().noneMatch(slot -> slot.hasItem())
                                && ItemStack.matches(menu.blueprint(), written),
                        "a normal result click consumes both ingots and produces three gold billets without editing the blueprint");
                menu.setCarried(ItemStack.EMPTY);
            }
            helper.succeed();
        }
    }

//? if >=1.21.1 {
    /*@GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillRedistributesDisplacedStacksInEitherOrder(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var fill = prepareTulipBlueprintTransfer(worktable);
            var menu = worktable.menu();
            var grid = menu.craftingSlots();
            var storage = menu.transferInventorySlots();
            var tableSlot = storage.get(0);
            var playerSlot = menu.getSlot(AdvancedCraftingMenu.PLAYER_START);
            var diamonds = new ItemStack(Items.DIAMOND, 64);
            diamonds.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
            var dirt = new ItemStack(Items.DIRT, 64);
            helper.assertTrue(tableSlot.getMaxStackSize(diamonds) == 64 && playerSlot.getMaxStackSize(diamonds) == 99,
                    "table and player storage must have different capacities for the same diamonds");

            for (boolean playerHasSpace : new boolean[] {true, false}) {
                for (boolean dirtFirst : new boolean[] {true, false}) {
                    storage.forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
                    tableSlot.set(ItemStack.EMPTY);
                    if (playerHasSpace) playerSlot.set(ItemStack.EMPTY);
                    grid.get(dirtFirst ? 0 : 2).set(dirt.copy());
                    grid.get(dirtFirst ? 1 : 0).set(diamonds.copy());
                    grid.get(dirtFirst ? 2 : 1).set(diamonds.copyWithCount(35));
                    var sources = menu.transferInputSources();
                    var expected = new ArrayList<>(sources.stream().map(slot -> slot.getItem().copy()).toList());
                    if (playerHasSpace) {
                        expected.subList(0, 3).replaceAll(stack -> ItemStack.EMPTY);
                        expected.set(sources.indexOf(tableSlot), dirt);
                        expected.set(sources.indexOf(playerSlot), diamonds.copyWithCount(99));
                    }

                    fill.apply(worktable.player());
                    for (int i = 0; i < sources.size(); i++) {
                        helper.assertTrue(ItemStack.matches(sources.get(i).getItem(), expected.get(i)),
                                "slot " + i + " differs with player space=" + playerHasSpace + ", dirt first=" + dirtFirst);
                    }
                }
            }
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillRedistributesStackFromHotbarWhenNeeded(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var fill = prepareTulipBlueprintTransfer(worktable);
            var menu = worktable.menu();
            var grid = menu.craftingSlots();
            var storage = menu.transferInventorySlots();
            storage.forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
            var tableSlot = storage.get(0);
            tableSlot.set(ItemStack.EMPTY);
            var hotbar = worktable.player().getInventory();
            hotbar.setItem(0, new ItemStack(Items.DIRT, 63));
            grid.get(0).set(new ItemStack(Items.DIRT));
            var diamonds = new ItemStack(Items.DIAMOND, 64);
            diamonds.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
            grid.get(1).set(diamonds.copy());
            grid.get(2).set(diamonds.copyWithCount(35));

            fill.apply(worktable.player());
            helper.assertTrue(ItemStack.matches(tableSlot.getItem(), new ItemStack(Items.DIRT, 64))
                            && ItemStack.matches(hotbar.getItem(0), diamonds.copyWithCount(99)),
                    "the displaced dirt and hotbar dirt share the table slot, freeing the hotbar for diamonds");
            helper.assertTrue(grid.get(8).getItem().is(Items.ORANGE_TULIP)
                            && grid.stream().filter(slot -> slot.hasItem()).count() == 1,
                    "the flower remains alone at its recorded cell");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void worktableFillRedistributesStacksAcrossMultipleTableSlots(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var fill = prepareTulipBlueprintTransfer(worktable);
            var menu = worktable.menu();
            var grid = menu.craftingSlots();
            var storage = menu.transferInventorySlots();
            storage.forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
            var firstTableSlot = storage.get(0);
            var secondTableSlot = storage.get(1);
            var playerSlot = menu.getSlot(AdvancedCraftingMenu.PLAYER_START);
            List.of(firstTableSlot, secondTableSlot, playerSlot).forEach(slot -> slot.set(ItemStack.EMPTY));
            var diamonds = new ItemStack(Items.DIAMOND, 64);
            diamonds.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
            var emeralds = new ItemStack(Items.EMERALD, 64);
            emeralds.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
            grid.get(0).set(diamonds.copy());
            grid.get(1).set(diamonds.copy());
            grid.get(2).set(emeralds.copy());
            grid.get(3).set(emeralds.copyWithCount(34));

            fill.apply(worktable.player());
            helper.assertTrue(ItemStack.matches(firstTableSlot.getItem(), diamonds)
                            && ItemStack.matches(secondTableSlot.getItem(), diamonds)
                            && ItemStack.matches(playerSlot.getItem(), emeralds.copyWithCount(98)),
                    "the larger diamond group must split across the table, leaving the player slot for emeralds");
            helper.assertTrue(grid.get(8).getItem().is(Items.ORANGE_TULIP)
                            && grid.stream().filter(slot -> slot.hasItem()).count() == 1,
                    "the flower remains alone at its recorded cell");
            helper.succeed();
        }
    }

    private static PacketFillAdvancedCrafting prepareTulipBlueprintTransfer(Worktable worktable) {
        var menu = worktable.menu();
        menu.craftingSlots().get(8).set(new ItemStack(Items.ORANGE_TULIP));
        menu.getSlot(0).set(new ItemStack(item("gt6ce:empty_blueprint")));
        menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, worktable.player());
        var id = ResourceLocation.fromNamespaceAndPath("minecraft", "orange_dye_from_orange_tulip");
        return new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferUsesActualPlayerSlotLimit(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x1");
            var grid = menu.craftingSlots();
            grid.get(0).set(seedOilJug(2000));
            grid.get(1).set(BottleItem.emptyBottle());
            var diamonds = new ItemStack(Items.DIAMOND, 64);
            diamonds.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
            grid.get(2).set(diamonds.copyWithCount(1));
            menu.transferInventorySlots().forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
            var playerSlot = menu.getSlot(AdvancedCraftingMenu.PLAYER_START);
            playerSlot.set(diamonds);
            helper.assertTrue(playerSlot.getMaxStackSize(diamonds) == 99 && grid.get(2).getMaxStackSize(diamonds) == 64,
                    "the real menu provides different stack limits for player and table slots");

            new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL)
                    .apply(worktable.player());
            helper.assertTrue(ItemStack.matches(playerSlot.getItem(), diamonds.copyWithCount(65))
                            && grid.stream().noneMatch(slot -> slot.getItem().is(Items.DIAMOND))
                            && worktable.table().craftOutput(id).is(item("gt6ce:seed_oil")),
                    "the displaced diamond fits in the player's existing stack of 64");
            helper.succeed();
        }
    }
*///?}

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferAccountsForHowManyCellsFreeEachStorageSlot(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var level = helper.getLevel();
            var seedOil = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x1");
            var finite = AdvancedCraftingTransfer.find(level, seedOil).ingredients().stream()
                    .filter(FiniteFluidCraftingIngredient::contains).findFirst().orElseThrow();
            var planks = new Item[] {Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS,
                    Items.JUNGLE_PLANKS, Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS};
            var ingredients = NonNullList.withSize(9, Ingredient.of(planks));
            ingredients.set(0, finite);
            var matches = new AtomicInteger();
            var recipe = new GTShapelessCraftingRecipe(seedOil, "", CraftingBookCategory.MISC,
                    new ItemStack(Items.STICK), ingredients) {
                @Override protected boolean onMatches(CraftingGridView grid, Level level) {
                    matches.incrementAndGet();
                    return super.onMatches(grid, level);
                }
            };
            var transfer = new AdvancedCraftingTransfer.Recipe(recipe, ingredients);
            var inventory = menu.transferInventorySlots();
            inventory.forEach(slot -> slot.set(new ItemStack(Items.COBBLESTONE, 64)));
            inventory.get(0).set(seedOilJug(2000));
            for (int i = 0; i < planks.length; i++) inventory.get(i + 1).set(new ItemStack(planks[i], 2));
            var grid = menu.craftingSlots();
            var displaced = List.of(Items.GOLD_INGOT, Items.DIAMOND, Items.BOOK,
                    Items.REDSTONE, Items.IRON_INGOT, Items.EMERALD);
            for (int i = 0; i < displaced.size(); i++) grid.get(i).set(new ItemStack(displaced.get(i)));
            var sources = menu.transferInputSources();
            var before = sources.stream().map(slot -> slot.getItem().copy()).toList();

            var impossible = AdvancedCraftingTransfer.select(transfer, level, worktable.player(), menu, 1);
            helper.assertTrue(impossible.available().stream().allMatch(Boolean::booleanValue)
                            && impossible.placement() == null && !impossible.blueprintConflict() && matches.get() == 1,
                    "eight plank cells and one vessel can free at most five slots, so no candidate grid needs matching");
            for (int i = 0; i < before.size(); i++) {
                helper.assertTrue(ItemStack.matches(before.get(i), sources.get(i).getItem()),
                        "an impossible transfer leaves slot " + i + " unchanged");
            }

            grid.get(displaced.size() - 1).set(ItemStack.EMPTY);
            helper.assertTrue(AdvancedCraftingTransfer.select(transfer, level, worktable.player(), menu, 1).placement() != null,
                    "five displaced stacks fit when the eight plank ingredients empty four physical stacks");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferPreservesStockedGrid(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var table = worktable.table();
            var player = worktable.player();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            var recipe = AdvancedCraftingTransfer.find(helper.getLevel(), id);
            var bottle = BottleItem.emptyBottle();
            for (var slot : menu.transferInventorySlots()) slot.set(new ItemStack(Items.COBBLESTONE, 64));
            int missingBottle = -1;
            for (int slot = 0; slot < recipe.ingredients().size(); slot++) {
                var ingredient = recipe.ingredients().get(slot);
                if (ingredient.isEmpty()) continue;
                if (ingredient.test(bottle)) {
                    if (missingBottle == -1) missingBottle = slot;
                    else menu.craftingSlots().get(slot).set(bottle.copyWithCount(bottle.getMaxStackSize()));
                } else menu.craftingSlots().get(slot).set(seedOilJug(2000));
            }
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            fill.apply(player);
            int bottlesBefore = 3 * bottle.getMaxStackSize();
            var grid = menu.craftingSlots();
            helper.assertTrue(grid.get(missingBottle).getItem().is(bottle.getItem()) && !table.craftOutput(id).isEmpty()
                            && grid.stream().map(slot -> slot.getItem()).filter(stack -> stack.is(bottle.getItem()))
                                    .mapToInt(ItemStack::getCount).sum() == bottlesBefore,
                    "fill the missing slot from the stocked grid while keeping every excess bottle there");
            new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.CURSOR).apply(player);
            helper.assertTrue(menu.getCarried().is(item("gt6ce:seed_oil")) && menu.getCarried().getCount() == 4
                            && grid.stream().map(slot -> slot.getItem()).filter(stack -> stack.is(bottle.getItem()))
                                    .mapToInt(ItemStack::getCount).sum() == bottlesBefore - 4,
                    "a stocked worktable must craft to the cursor with a full inventory");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void toolShapedTransferUsesWrittenBlueprintAndResultSlot(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var level = helper.getLevel();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "catalog_repairs/slab_bluespruce");
            var saw = GTToolHelper.displayTool(GTToolType.SAW);
            var planks = new ItemStack(item("gt6ce:planks_bluespruce"));
            var product = new ItemStack(item("gt6ce:slab_bluespruce"), 2);
            var grid = menu.craftingSlots();
            helper.assertTrue(AdvancedCraftingTransfer.find(level, id) == null,
                    "a worktable without a blueprint uses ordinary viewer transfer");
            grid.get(7).set(saw.copy());
            grid.get(8).set(planks.copy());
            menu.getSlot(0).set(new ItemStack(item("gt6ce:empty_blueprint")));
            menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
            var written = menu.blueprint().copy();
            grid.forEach(slot -> slot.set(ItemStack.EMPTY));
            var inventory = player.getInventory();
            inventory.setItem(9, saw.copy());
            inventory.setItem(10, planks.copy());

            new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL)
                    .apply(player);
            helper.assertTrue(grid.stream().filter(slot -> slot.hasItem()).count() == 2
                            && ItemStack.matches(grid.get(7).getItem(), saw)
                            && ItemStack.matches(grid.get(8).getItem(), planks)
                            && inventory.getItem(9).isEmpty() && inventory.getItem(10).isEmpty()
                            && ItemStack.matches(menu.getSlot(AdvancedCraftingMenu.RESULT).getItem(), product),
                    "fill must put the saw and plank at the recorded cells 8 and 9 and display two slabs");
            menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            var usedSaw = saw.copy();
            usedSaw.setDamageValue(saw.getDamageValue() + GTToolHelper.craftDamage(saw));
            helper.assertTrue(ItemStack.matches(menu.getCarried(), product)
                            && ItemStack.matches(grid.get(7).getItem(), usedSaw) && grid.get(8).getItem().isEmpty()
                            && ItemStack.matches(menu.blueprint(), written),
                    "a real result click consumes one plank, returns one worn saw and leaves the blueprint intact");
            menu.clicked(AdvancedCraftingMenu.RESULT, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
            helper.assertTrue(ItemStack.matches(menu.getCarried(), product) && ItemStack.matches(grid.get(7).getItem(), usedSaw),
                    "a blueprint ghost cannot supply a second plank or apply extra wear");

            var transfer = AdvancedCraftingTransfer.find(level, id, written);
            helper.assertTrue(transfer != null && menu.supportsTransfer(transfer),
                    "the active host supports the GT shaped blueprint request");
            menu.setData(0, menu.modes() | (1 << 6) | (1 << 7));
            helper.assertFalse(menu.supportsTransfer(transfer), "a host with earlier blueprint support lacks this worktable request");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void toolShapedTransferRetainsInputsOnMirrorOrMissingPlank(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var level = helper.getLevel();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "catalog_repairs/slab_bluespruce");
            var saw = GTToolHelper.displayTool(GTToolType.SAW);
            var planks = new ItemStack(item("gt6ce:planks_bluespruce"));
            var fill = new PacketFillAdvancedCrafting(menu.containerId, id, 1, AdvancedCraftingTransfer.Destination.FILL);
            var inventory = player.getInventory();
            inventory.setItem(9, saw.copy());
            for (boolean mirror : new boolean[] {true, false}) {
                var blueprint = new ItemStack(item("gt6ce:blueprint"));
                var cells = emptyGrid(3, 3).toArray(ItemStack[]::new);
                cells[7] = mirror ? planks : saw;
                cells[8] = mirror ? saw : planks;
                CraftingBlueprintData.writeItem(level, blueprint, cells);
                menu.getSlot(0).set(blueprint);
                var availablePlanks = mirror ? planks.copy() : ItemStack.EMPTY;
                inventory.setItem(10, availablePlanks.copy());
                fill.apply(player);
                helper.assertTrue(menu.craftingSlots().stream().noneMatch(slot -> slot.hasItem())
                                && ItemStack.matches(inventory.getItem(9), saw)
                                && ItemStack.matches(inventory.getItem(10), availablePlanks)
                                && worktable.table().craftOutput(id).isEmpty() && menu.getCarried().isEmpty(),
                        (mirror ? "a forbidden mirror" : "a missing plank") + " leaves all ingredients untouched");
            }
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferBatchRefillsFromPlayerInventory(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var inventory = player.getInventory();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            inventory.setItem(9, seedOilJug(2000));
            inventory.setItem(10, BottleItem.emptyBottle().copyWithCount(8));

            new PacketFillAdvancedCrafting(menu.containerId, id, 2, AdvancedCraftingTransfer.Destination.INVENTORY)
                    .apply(player);
            assertSeedOilBatch(helper, menu, 8, 0, 0, 0);
            helper.assertTrue(inventory.countItem(item("gt6ce:seed_oil")) == 8 && menu.getCarried().isEmpty(),
                    "all eight products go to the requested backpack destination");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferDeliversToCursorAfterCraftingEventMovesItems(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var inventory = worktable.player().getInventory();
            int calls = craftSeedOilBatch(worktable, AdvancedCraftingTransfer.Destination.CURSOR,
                    () -> inventory.setItem(7, menu.getCarried().split(2)));
            assertSeedOilBatch(helper, menu, 2, 6, 0, 0);
            helper.assertTrue(calls == 2 && inventory.getItem(7).is(item("gt6ce:seed_oil"))
                            && inventory.getItem(7).getCount() == 2,
                    "both four-bottle crafts fire once and the two bottles moved by the listener remain in slot 7");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferPreservesInventorySlotReplacedByCraftingEvent(GameTestHelper helper) {
        verifyInventoryDeliveryAfterCraftingEvent(helper, false);
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferSpillsOnceWhenCraftingEventFillsInventory(GameTestHelper helper) {
        verifyInventoryDeliveryAfterCraftingEvent(helper, true);
    }

    private static void verifyInventoryDeliveryAfterCraftingEvent(GameTestHelper helper, boolean fullInventory) {
        try (var worktable = openWorktable(helper)) {
            var inventory = worktable.player().getInventory();
            var product = item("gt6ce:seed_oil");
            var fullStack = new ItemStack(product);
            fullStack.setCount(fullStack.getMaxStackSize());
            var replacement = new ItemStack(Items.COBBLESTONE, 64);
            int calls = craftSeedOilBatch(worktable, AdvancedCraftingTransfer.Destination.INVENTORY, () -> {
                assertSeedOilBatch(helper, worktable.menu(), 4, 0, 0, 0);
                helper.assertTrue(ItemStack.matches(inventory.getItem(0), new ItemStack(product, 4)),
                        "the first craft uses slot 0");
                if (fullInventory) {
                    inventory.setItem(0, fullStack.copy());
                    for (int slot = 1; slot < 36; slot++) inventory.setItem(slot, replacement.copy());
                } else {
                    inventory.setItem(7, inventory.getItem(0));
                    inventory.setItem(0, replacement.copy());
                }
            });
            var ground = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(worktable.player().blockPosition()).inflate(2), entity -> entity.getItem().is(product));
            assertSeedOilBatch(helper, worktable.menu(), fullInventory ? fullStack.getCount() : 8, 0, 0, 0);
            helper.assertTrue(calls == 2 && ItemStack.matches(inventory.getItem(0), fullInventory ? fullStack : replacement),
                    "both crafts fire once and the listener's target slot change remains intact");
            if (fullInventory) {
                helper.assertTrue(ground.size() == 1 && ground.get(0).getItem().getCount() == 4,
                        "the second craft drops one stack of four bottles when the inventory is full");
            } else {
                helper.assertTrue(ground.isEmpty() && ItemStack.matches(inventory.getItem(1), new ItemStack(product, 4))
                                && ItemStack.matches(inventory.getItem(7), new ItemStack(product, 4)),
                        "the second craft uses slot 1 and the first craft remains in slot 7");
            }
            helper.succeed();
        }
    }

    private static int craftSeedOilBatch(Worktable worktable, AdvancedCraftingTransfer.Destination destination,
            Runnable duringSecondCraft) {
        var player = worktable.player();
        var inventory = player.getInventory();
        inventory.setItem(9, seedOilJug(2000));
        inventory.setItem(10, BottleItem.emptyBottle().copyWithCount(8));
        var calls = new AtomicInteger();
        Consumer<PlayerEvent.ItemCraftedEvent> listener = event -> {
            if (event.getEntity() == player && calls.incrementAndGet() == 2) duringSecondCraft.run();
        };
//? if >=1.21.1 {
/*        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, listener);
*///?} else {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(listener);
//?}
        try {
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            new PacketFillAdvancedCrafting(worktable.menu().containerId, id, 2, destination).apply(player);
        } finally {
            bus.unregister(listener);
        }
        return calls.get();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferBatchStopsWithAFullCursor(GameTestHelper helper) {
        try (var worktable = openWorktable(helper)) {
            var menu = worktable.menu();
            var player = worktable.player();
            var inventory = player.getInventory();
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            inventory.setItem(9, seedOilJug(2000));
            inventory.setItem(10, BottleItem.emptyBottle().copyWithCount(8));
            var product = new ItemStack(item("gt6ce:seed_oil"));
            menu.setCarried(product.copyWithCount(product.getMaxStackSize() - 4));

            new PacketFillAdvancedCrafting(menu.containerId, id, 2, AdvancedCraftingTransfer.Destination.CURSOR)
                    .apply(player);
            assertSeedOilBatch(helper, menu, 0, product.getMaxStackSize(), 4, 1000);
            helper.assertTrue(ItemStack.matches(inventory.getItem(10), BottleItem.emptyBottle().copyWithCount(4)),
                    "empty bottles for the blocked round stay in their original backpack slot");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferKeepsPlayerInputsWhenConnectedRemainderDoesNotFit(GameTestHelper helper) {
        verifyConnectedRefill(helper, false);
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferUsesConnectedSourceWhenRemainderFits(GameTestHelper helper) {
        verifyConnectedRefill(helper, true);
    }

    private static void verifyConnectedRefill(GameTestHelper helper, boolean remainderRoom) {
        try (var worktable = openWorktable(helper)) {
            var level = helper.getLevel();
            var menu = worktable.menu();
            var table = worktable.table();
            var player = worktable.player();
            var inventory = player.getInventory();
            var chestPos = table.getBlockPos().east();
            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
            var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
            chest.setItem(0, seedOilJug(1000));
            int returnSlot = AdvancedCraftingTableBlockEntity.INPUTS[0];
            for (int slot : AdvancedCraftingTableBlockEntity.INPUTS)
                if (!remainderRoom || slot != returnSlot)
                    table.items().setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
            inventory.setItem(9, seedOilJug(2000));
            inventory.setItem(10, BottleItem.emptyBottle().copyWithCount(8));
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            new PacketFillAdvancedCrafting(menu.containerId, id, 2, AdvancedCraftingTransfer.Destination.INVENTORY)
                    .apply(player);

            var bottle = BottleItem.emptyBottle();
            var jug = item("gt6ce:fluid_jug");
            helper.assertTrue(inventory.countItem(item("gt6ce:seed_oil")) == (remainderRoom ? 8 : 4)
                            && ItemStack.matches(inventory.getItem(10), remainderRoom ? ItemStack.EMPTY : bottle.copyWithCount(4))
                            && menu.craftingSlots().stream().noneMatch(slot -> slot.getItem().is(bottle.getItem()))
                            && menu.getCarried().isEmpty(),
                    "Only an executable refill may move the second round's bottles from the player");
            helper.assertTrue(menu.craftingSlots().stream().filter(slot -> slot.getItem().is(jug)).count() == 1
                            && menu.craftingSlots().stream().filter(slot -> slot.getItem().is(jug))
                                    .mapToInt(slot -> StackCompat.fluidContained(slot.getItem()).getAmount()).sum() == 1000
                            && inventory.countItem(jug) == 0,
                    "The player's original jug remains on the worktable with 1000 mB");
            if (remainderRoom) {
                var returned = table.items().getStackInSlot(returnSlot);
                helper.assertTrue(chest.getItem(0).isEmpty() && returned.is(jug) && returned.getCount() == 1
                                && StackCompat.fluidContained(returned).isEmpty(),
                        "Connected input retains priority and its empty jug returns to the available table slot");
            } else {
                helper.assertTrue(ItemStack.matches(chest.getItem(0), seedOilJug(1000))
                                && ItemStack.matches(table.items().getStackInSlot(returnSlot), new ItemStack(Items.COBBLESTONE, 64)),
                        "A rejected refill leaves the connected jug and filled storage intact");
            }
            helper.succeed();
        }
    }

    private static void assertSeedOilBatch(GameTestHelper helper, AdvancedCraftingMenu menu, int expectedStored,
            int expectedCarried, int expectedBottles, int expectedOil) {
        var product = item("gt6ce:seed_oil");
        var emptyBottle = BottleItem.emptyBottle().getItem();
        var jug = item("gt6ce:fluid_jug");
        var stacks = menu.transferInputSources().stream().map(net.minecraft.world.inventory.Slot::getItem).toList();
        int stored = stacks.stream().filter(stack -> stack.is(product)).mapToInt(ItemStack::getCount).sum();
        int carried = menu.getCarried().is(product) ? menu.getCarried().getCount() : 0;
        int bottles = stacks.stream().filter(stack -> stack.is(emptyBottle)).mapToInt(ItemStack::getCount).sum();
        int jugs = stacks.stream().filter(stack -> stack.is(jug)).mapToInt(ItemStack::getCount).sum();
        int oil = stacks.stream().filter(stack -> stack.is(jug))
                .mapToInt(stack -> StackCompat.fluidContained(stack).getAmount()).sum();
        helper.assertTrue(stored == expectedStored && carried == expectedCarried
                        && bottles == expectedBottles && jugs == 1 && oil == expectedOil,
                "inventory and grid products=" + stored + ", cursor products=" + carried + ", empty bottles=" + bottles
                        + ", jugs=" + jugs + ", remaining seed oil=" + oil + " mB");
    }

    private record Worktable(net.minecraft.server.level.ServerPlayer player, AdvancedCraftingTableBlockEntity table,
            AdvancedCraftingMenu menu) implements AutoCloseable {
        @Override public void close() {
            player.closeContainer();
            player.discard();
        }
    }

    private static Worktable openWorktable(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "advanced_crafting_table"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        var player = MultiblockBehaviorApiTests.menuPlayer(helper);
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        var menu = new AdvancedCraftingMenu(1, player.getInventory(), table);
        player.containerMenu = menu;
        return new Worktable(player, table, menu);
    }

    private static ResourceLocation transferId() {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "test/finite_transfer");
    }

    private static ItemStack seedOilJug(int amount) {
        var jug = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        var oil = GTDrinks.fluidForField("Oil_Seed");
        if (jug.fill(new FluidStack(oil, amount), FluidCompat.EXECUTE) != amount)
            throw new AssertionError("jug could not hold " + amount + " mB of seed oil");
        return jug.getContainer();
    }

    private static NonNullList<Ingredient> overlappingJugIngredients() {
//? if >=1.21.1 {
        /*var finite = new FiniteBottleFillingRecipe.ContainerIngredient("Oil_Seed").toVanilla();
*///?} else {
        var finite = FiniteBottleFillingRecipe.container("Oil_Seed");
//?}
        return NonNullList.of(Ingredient.EMPTY, finite, Ingredient.of(item("gt6ce:fluid_jug")));
    }

    private static gregtech.engine.recipe.Recipe autocraft(GameTestHelper helper, ItemStack... inputs) {
        var pattern = emptyGrid(3, 3).toArray(ItemStack[]::new);
        System.arraycopy(inputs, 0, pattern, 0, inputs.length);
        var blueprint = new ItemStack(item("gt6ce:blueprint"));
        CraftingBlueprintData.writeItem(helper.getLevel(), blueprint, pattern);
        return AutocraftingRecipes.find(helper.getLevel(), null, blueprint, List.of(inputs), List.of());
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void creosoteIngredientUsesPayloadAndReturnsMatchedVessel(GameTestHelper helper) {
        var recipe = allRecipes(helper).stream().map(Found::recipe)
                .filter(CreosoteAxleRecipe.class::isInstance).map(CreosoteAxleRecipe.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("missing creosote axle"));
        var ingredients = recipe.getIngredients();
        int vesselSlot = -1;
        for (int i = 0; i < ingredients.size(); i++)
            if (CraftingRecipeCompat.customIngredientOf(ingredients.get(i)) instanceof FiniteFluidCraftingIngredient) {
                vesselSlot = i;
                break;
            }
        helper.assertTrue(vesselSlot >= 0, "creosote axle should have a finite fluid ingredient");
        var filled = fillFromRecipe(recipe);
        var oil = GTFluids.stillFluid("Oil_Creosote");
        var valid = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        var wrong = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        helper.assertTrue(valid.fill(new FluidStack(oil, 2000), FluidCompat.EXECUTE) == 2000,
                "jug should hold enough creosote for two crafts");
        helper.assertTrue(wrong.fill(new FluidStack(Fluids.WATER, 2000), FluidCompat.EXECUTE) == 2000,
                "same vessel item should also accept water");
        var ingredient = ingredients.get(vesselSlot);
        helper.assertFalse(ingredient.test(wrong.getContainer()), "water in the same vessel item is not creosote");
        helper.assertTrue(ingredient.test(valid.getContainer()), "the matching rule accepts excess creosote");
        filled.items().set(vesselSlot, valid.getContainer());
        helper.assertTrue(matches(helper, recipe, filled.width(), filled.height(), filled.items()),
                "axle should accept the partially drainable jug");
        var remainder = remainders(recipe, filled.width(), filled.height(), filled.items()).get(vesselSlot);
        var fluid = StackCompat.fluidContained(remainder);
        helper.assertTrue(remainder.is(valid.getContainer().getItem()) && fluid.getFluid() == oil
                        && fluid.getAmount() == 1000,
                "axle should drain exactly 1000 mB and keep the vessel in its matched slot");
        helper.succeed();
    }

    // Checks the restored file/casing hand rows (lens, sticks, arrow heads, stone gears and
    // machine casings) exist for at least one material.
    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void restoredHandFileAndCasingRowsExist(GameTestHelper helper) {
        var ids = allRecipes(helper).stream().map(found -> found.id().toString()).toList();
        for (var prefix : List.of(
                "gt6ce:hand_material/craft/lens/",
                "gt6ce:hand_material/craft/stick_ingot/",
                "gt6ce:hand_material/craft/stick_billet/",
                "gt6ce:hand_material/craft/arrow_head_chipped/",
                "gt6ce:hand_material/craft/arrow_head_rock/",
                "gt6ce:hand_material/craft/gear_stone_rock/",
                "gt6ce:hand_material/craft/gear_stone_stick/",
                "gt6ce:hand_material/craft/casing_machine/plate/",
                "gt6ce:hand_material/craft/casing_machine/plate_double/",
                "gt6ce:hand_material/craft/casing_machine/plate_quadruple/",
                "gt6ce:hand_material/craft/casing_machine/plate_dense/"))
            helper.assertTrue(ids.stream().anyMatch(id -> id.startsWith(prefix)), "missing " + prefix);
        helper.succeed();
    }

    // Runs all rows of one level, collecting every failure before aborting the test.
    private static void runLevel(GameTestHelper helper, String level, RowCheck check) {
        var rows = loadRows();
        var failures = new ArrayList<String>();
        var count = 0;
        for (var row : rows) {
            if (!row.level().equals(level)) continue;
            count++;
            try {
                check.run(helper, row);
            } catch (RuntimeException | AssertionError failure) {
                failures.add(label(row) + ": " + failure.getMessage());
            }
        }
        if (count == 0) helper.fail("no " + level + " cases");
        if (!failures.isEmpty()) helper.fail(String.join("\n", failures));
    }

    // Matches and assembles a runtime case from its setup description.
    private static void checkRuntime(GameTestHelper helper, Row row) {
        var found = resolve(helper, row);
        assertType(helper, row, found.recipe());
        if (row.setup().startsWith("reject@")) {
            var spec = row.setup().substring("reject@".length()).split("/");
            var slots = parseSlots(spec[0]);
            var dims = parseDims(spec[1]);
            var input = firstIngredient(found.recipe());
            var items = emptyGrid(dims[0], dims[1]);
            for (var slot : slots) items.set(slot, input.copy());
            helper.assertFalse(
                    matches(helper, found.recipe(), dims[0], dims[1], items),
                    label(row) + " should reject extra occupied slots");
            return;
        }
        int width;
        int height;
        List<ItemStack> items;
        if (row.setup().startsWith("one@")) {
            var spec = row.setup().substring("one@".length()).split("/");
            var slot = Integer.parseInt(spec[0]);
            var dims = parseDims(spec[1]);
            width = dims[0];
            height = dims[1];
            items = emptyGrid(width, height);
            // An optional item id pins the slot to the vanilla stack a row is about.
            items.set(slot, spec.length > 2 ? new ItemStack(item(spec[2])) : firstIngredient(found.recipe()));
        } else if (row.setup().equals("fill")) {
            var filled = fillFromRecipe(found.recipe());
            width = filled.width();
            height = filled.height();
            items = filled.items();
        } else {
            throw new AssertionError("unknown setup " + row.setup());
        }
        helper.assertTrue(matches(helper, found.recipe(), width, height, items), label(row) + " should match");
        var result = assemble(helper, found.recipe(), width, height, items);
        helper.assertFalse(result.isEmpty(), label(row) + " assembled an empty result");
        if (row.resultCount() > 0) {
            helper.assertTrue(
                    result.getCount() == row.resultCount(),
                    label(row) + " count " + result.getCount() + " != " + row.resultCount());
        }
        if (!row.resultItem().isEmpty()) {
            helper.assertTrue(result.getItem() == item(row.resultItem()), label(row) + " result " + result.getItem());
        }
    }

    // Resolves an exact recipe id or the lowest eligible recipe id with the prefix.
    private static Found resolve(GameTestHelper helper, Row row) {
        if (row.recipe().startsWith("prefix:")) {
            var prefix = row.recipe().substring("prefix:".length());
            return allRecipes(helper).stream()
                    .filter(found -> found.id().getNamespace().equals("gt6ce")
                            && found.id().getPath().startsWith(prefix))
                    .filter(found -> row.type().isEmpty() || serializerId(found.recipe()).equals(row.type()))
                    .filter(found -> hasIngredient(found.recipe()))
                    .min(Comparator.comparing(Found::id))
                    .orElseThrow(() -> new AssertionError(label(row) + " no recipe for prefix " + prefix));
        }
        var id = ResourceLocation.tryParse(row.recipe());
        if (id == null) throw new AssertionError(label(row) + " has a bad recipe id");
        return new Found(id, byKey(helper, id).orElseThrow(() -> new AssertionError(label(row) + " is missing")));
    }

    // Asserts the registered serializer id when the row requires one.
    private static void assertType(GameTestHelper helper, Row row, Recipe<?> recipe) {
        if (row.type().isEmpty()) return;
        var actual = serializerId(recipe);
        helper.assertTrue(
                actual.equals(row.type()), label(row) + " type " + actual + " != " + row.type());
    }

    // Reads recipes with their ids on the active loader.
    private static List<Found> allRecipes(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
//? if >=1.21.1 {
        /*return manager.getRecipes().stream()
                .map(holder -> new Found(holder.id(), holder.value()))
                .toList();
*///?} else {
        return manager.getRecipes().stream()
                .map(recipe -> new Found(recipe.getId(), recipe))
                .toList();
//?}
    }

    // Looks up one recipe by id on the active loader.
    private static Optional<Recipe<?>> byKey(GameTestHelper helper, ResourceLocation id) {
        var manager = helper.getLevel().getRecipeManager();
//? if >=1.21.1 {
        /*return manager.byKey(id).map(holder -> (Recipe<?>) holder.value());
*///?} else {
        return manager.byKey(id).map(recipe -> (Recipe<?>) recipe);
//?}
    }

    // Returns the serializer key or an empty string when unregistered.
    private static String serializerId(Recipe<?> recipe) {
        var id = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        return id == null ? "" : id.toString();
    }

    // Returns shaped width/height for vanilla and GT shaped recipes.
    private static int[] dimensions(Recipe<?> recipe) {
        if (recipe instanceof ToolShapedRecipe tool) return new int[] {tool.getWidth(), tool.getHeight()};
        if (recipe instanceof ShapedRecipe shaped) return new int[] {shaped.getWidth(), shaped.getHeight()};
        return null;
    }

    // Builds a grid with one item per recipe ingredient.
    private static Filled fillFromRecipe(Recipe<?> recipe) {
        var dims = dimensions(recipe);
        var ingredients = recipe.getIngredients();
        var width = dims == null ? 3 : dims[0];
        var height = dims == null ? 3 : dims[1];
        var items = emptyGrid(width, height);
        for (int index = 0; index < ingredients.size() && index < items.size(); index++) {
            var choices = ingredients.get(index).getItems();
            if (choices.length > 0) items.set(index, craftableTool(choices[0].copyWithCount(1)));
        }
        return new Filled(width, height, items);
    }

    // A bare GT tool item carries no head or handle stats, so a grid built from it never passes the
    // tool check. Give it the stats a crafted tool has.
    private static ItemStack craftableTool(ItemStack stack) {
        if (stack.getItem() instanceof GTToolItem tool
                && tool.toolType().requiresHeadAssembly()
                && !GTToolHelper.isUsable(stack))
            return GTToolHelper.write(stack, GT6Materials.Compounds.VanadiumSteel, GT6Materials.Woods.Spruce);
        return stack;
    }

    // Returns the first bound item of a recipe or fails clearly.
    private static ItemStack firstIngredient(Recipe<?> recipe) {
        for (var ingredient : recipe.getIngredients()) {
            var choices = ingredient.getItems();
            if (choices.length > 0) return choices[0].copyWithCount(1);
        }
        throw new AssertionError("recipe has no bound ingredient");
    }

    // Returns whether at least one ingredient resolves to an item.
    private static boolean hasIngredient(Recipe<?> recipe) {
        for (var ingredient : recipe.getIngredients()) {
            if (ingredient.getItems().length > 0) return true;
        }
        return false;
    }

    // Matches a recipe against the active loader's crafting grid type.
    private static boolean matches(
            GameTestHelper helper, Recipe<?> recipe, int width, int height, List<ItemStack> items) {
//? if >=1.21.1 {
        /*var input = CraftingInput.ofPositioned(width, height, items).input();
        return ((CraftingRecipe) recipe).matches(input, helper.getLevel());
*///?} else {
        var container = container(width, height);
        for (int index = 0; index < items.size(); index++) container.setItem(index, items.get(index));
        return ((CraftingRecipe) recipe).matches(container, helper.getLevel());
//?}
    }

    private static NonNullList<ItemStack> remainders(CraftingRecipe recipe, int width, int height, List<ItemStack> items) {
//? if >=1.21.1 {
        /*return recipe.getRemainingItems(CraftingInput.ofPositioned(width, height, items).input());
*///?} else {
        var grid = container(width, height);
        for (int slot = 0; slot < items.size(); slot++) grid.setItem(slot, items.get(slot));
        return recipe.getRemainingItems(grid);
//?}
    }

    // Assembles a recipe against the active loader's crafting grid type.
    private static ItemStack assemble(
            GameTestHelper helper, Recipe<?> recipe, int width, int height, List<ItemStack> items) {
//? if >=1.21.1 {
        /*var input = CraftingInput.ofPositioned(width, height, items).input();
        return ((CraftingRecipe) recipe).assemble(input, helper.getLevel().registryAccess());
*///?} else {
        var container = container(width, height);
        for (int index = 0; index < items.size(); index++) container.setItem(index, items.get(index));
        return ((CraftingRecipe) recipe).assemble(container, helper.getLevel().registryAccess());
//?}
    }

    // Creates a 1.20 crafting container without opening a real menu.
    //? if <1.21.1 {
    private static TransientCraftingContainer container(int width, int height) {
        var menu = new AbstractContainerMenu(MenuType.CRAFTING, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        return new TransientCraftingContainer(menu, width, height);
    }
    //?}

    // Creates an empty mutable grid of the requested size.
    private static List<ItemStack> emptyGrid(int width, int height) {
        var items = new ArrayList<ItemStack>(width * height);
        for (int index = 0; index < width * height; index++) items.add(ItemStack.EMPTY);
        return items;
    }

    // Parses a WxH grid descriptor.
    private static int[] parseDims(String text) {
        var parts = text.split("x");
        if (parts.length != 2) throw new AssertionError("bad grid size " + text);
        return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
    }

    // Parses a comma-separated slot list.
    private static int[] parseSlots(String text) {
        var parts = text.split(",");
        var slots = new int[parts.length];
        for (int index = 0; index < parts.length; index++) slots[index] = Integer.parseInt(parts[index]);
        return slots;
    }

    // Resolves a required item id or fails clearly.
    private static Item item(String id) {
        var parsed = ResourceLocation.tryParse(id);
        if (parsed == null) throw new AssertionError("bad item id " + id);
        return BuiltInRegistries.ITEM
                .getOptional(parsed)
                .orElseThrow(() -> new AssertionError("missing item " + id));
    }

    // Loads the tab-separated case table from test resources.
    private static List<Row> loadRows() {
        var stream = CraftingRecipeIssueSmokeTests.class.getResourceAsStream("/gregtech/gametest/crafting-issue-cases.tsv");
        if (stream == null) throw new IllegalStateException("missing GameTest case table");
        var rows = new ArrayList<Row>();
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var columns = line.split("\t", -1);
                if (columns.length != 9) throw new IllegalStateException("bad case row: " + line);
                rows.add(new Row(
                        columns[0],
                        columns[1],
                        columns[2],
                        value(columns[3]),
                        value(columns[4]),
                        value(columns[5]),
                        number(columns[6]),
                        value(columns[7]),
                        value(columns[8])));
            }
        } catch (IOException failure) {
            throw new IllegalStateException("cannot read GameTest case table", failure);
        }
        return List.copyOf(rows);
    }

    // Treats a dash as an empty cell.
    private static String value(String text) {
        return text == null || text.equals("-") ? "" : text;
    }

    // Parses an optional count cell.
    private static int number(String text) {
        var value = value(text);
        return value.isEmpty() ? 0 : Integer.parseInt(value);
    }

    // Prefixes a failure message with the issue and recipe row.
    private static String label(Row row) {
        return "#" + row.issue() + " " + row.recipe();
    }

    // One case table row.
    private record Row(
            String issue,
            String recipe,
            String level,
            String type,
            String pattern,
            String resultItem,
            int resultCount,
            String setup,
            String notes) {}

    // One resolved recipe and its id.
    private record Found(ResourceLocation id, Recipe<?> recipe) {}

    // One filled crafting grid.
    private record Filled(int width, int height, List<ItemStack> items) {}

    // A level-specific row assertion.
    @FunctionalInterface
    private interface RowCheck {
        void run(GameTestHelper helper, Row row);
    }
}

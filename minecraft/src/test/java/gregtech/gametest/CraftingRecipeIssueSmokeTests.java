package gregtech.gametest;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.food.GTDrinks;
import gregtech.content.item.BottleItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.recipe.ToolShapedRecipe;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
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
            helper.succeed();
        }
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
            var slots = menu.transferInputSources().stream().map(slot -> slot.getItem()).toList();
            var jugs = slots.stream().filter(stack -> stack.is(item("gt6ce:fluid_jug"))).toList();
            var emptyBottle = BottleItem.emptyBottle();
            helper.assertTrue(ItemStack.matches(menu.getCarried(), product.copyWithCount(product.getMaxStackSize()))
                            && slots.stream().noneMatch(stack -> stack.is(product.getItem())),
                    "Only the first four bottles fit on the cursor");
            helper.assertTrue(jugs.size() == 1 && jugs.get(0).getCount() == 1
                            && StackCompat.fluidContained(jugs.get(0)).getAmount() == 1000,
                    "The second batch leaves its 1000 mB in the original jug");
            helper.assertTrue(ItemStack.matches(inventory.getItem(10), emptyBottle.copyWithCount(4))
                            && slots.stream().filter(stack -> stack.is(emptyBottle.getItem()))
                                    .mapToInt(ItemStack::getCount).sum() == 4,
                    "The four unused bottles remain in their original backpack slot");
            helper.succeed();
        }
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void finiteTransferKeepsPlayerInputsWhenConnectedRemainderDoesNotFit(GameTestHelper helper) {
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
                table.items().setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
            inventory.setItem(9, seedOilJug(2000));
            inventory.setItem(10, BottleItem.emptyBottle().copyWithCount(8));
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "bottles/seed_oil_x4");
            new PacketFillAdvancedCrafting(menu.containerId, id, 2, AdvancedCraftingTransfer.Destination.INVENTORY)
                    .apply(player);

            var bottle = BottleItem.emptyBottle();
            var jug = item("gt6ce:fluid_jug");
            helper.assertTrue(inventory.countItem(item("gt6ce:seed_oil")) == 4
                            && ItemStack.matches(inventory.getItem(10), bottle.copyWithCount(4))
                            && menu.craftingSlots().stream().noneMatch(slot -> slot.getItem().is(bottle.getItem()))
                            && menu.getCarried().isEmpty(),
                    "Only an executable refill may move the second round's bottles from the player");
            helper.assertTrue(menu.craftingSlots().stream().filter(slot -> slot.getItem().is(jug)).count() == 1
                            && menu.craftingSlots().stream().filter(slot -> slot.getItem().is(jug))
                                    .mapToInt(slot -> StackCompat.fluidContained(slot.getItem()).getAmount()).sum() == 1000
                            && inventory.countItem(jug) == 0,
                    "The player's original jug remains on the worktable with 1000 mB");
            helper.assertTrue(ItemStack.matches(chest.getItem(0), seedOilJug(1000))
                            && ItemStack.matches(table.items().getStackInSlot(returnSlot), new ItemStack(Items.COBBLESTONE, 64)),
                    "A rejected refill leaves the connected jug and filled storage intact");
            helper.succeed();
        }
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
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        var menu = new AdvancedCraftingMenu(1, player.getInventory(), table);
        player.containerMenu = menu;
        return new Worktable(player, table, menu);
    }

    private static ItemStack seedOilJug(int amount) {
        var jug = StackCompat.fluidHandlerOrThrow(new ItemStack(item("gt6ce:fluid_jug")));
        var oil = GTDrinks.fluidForField("Oil_Seed");
        if (jug.fill(new FluidStack(oil, amount), FluidCompat.EXECUTE) != amount)
            throw new AssertionError("jug could not hold " + amount + " mB of seed oil");
        return jug.getContainer();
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

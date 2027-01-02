package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.OreBlock;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * Converts vanilla furnace/blast furnace smelting recipes into GT6 oven recipes on server start, and
 * pushes the GT furnace rows back into the vanilla furnace.
 * <p>
 * GT6 {@code Loader_Recipes_Furnace} also rewrites the vanilla recipes themselves: any
 * recipe whose result carries an ore-dict material flagged {@code TD.Processing.NEVER_FURNACE}
 * (Iron, Wrought Iron, Steel, Titanium, Tungsten) is <em>un-smelted</em> 鈥?the result is replaced by
 * {@code scrapGt} of that material, because those metals have to be melted in a crucible instead.
 * Without that rewrite a vanilla furnace smelts iron ore straight into iron ingots, which is exactly
 * the step GT6 removed; this loader performs the same substitution through
 * {@link RecipeManager#replaceRecipes(Iterable)}.
 * </p>
 * <p>
 * The other direction is GT6 {@code RM.add_smelting} ({@code RM}): it writes into the
 * <em>vanilla</em> furnace recipe list, which is how dust, piles, gems, rocks and crushed ore melt
 * back into their metal. The port keeps those rows in {@link MachineRecipeMaps#Furnace} (the Oven's
 * table), so this loader mirrors them into the vanilla recipe manager as well 鈥?otherwise the
 * vanilla furnace would refuse the port's own ore forms. Rows are inserted with the vanilla cooking
 * time and replace any existing recipe for the same input, matching the 1.7.10 map semantics of
 * {@code FurnaceRecipes.func_151394_a}.
 * </p>
 */
public final class OvenRecipeBridge {
    private OvenRecipeBridge() {}

    static void clearReport() {
        ADDED_TO_VANILLA.clear();
    }

    static void mirror(RecipeManager manager, RegistryAccess access) {
        mirror(manager, access, MachineRecipeMaps.Furnace, true);
    }

    static void mirror(RecipeManager manager, RegistryAccess access, RecipeMap furnace, boolean includeClayMolds) {
        List<RecipeLookupCompat.RecipeEntry> rewritten = new ArrayList<>();
        var replacements = cookingReplacementInputs(furnace);
        int mirrored = 0;
        int unsmelted = 0;
        int dropped = 0;

        for (var entry : RecipeLookupCompat.entries(manager)) {
            Recipe<?> recipe = entry.recipe();
            // GT6 imprint listeners only create a row when its optional form actually exists.
            // NeoForge represents unresolved tags as a barrier stack; length alone is insufficient.
            var recipeId = entry.id();
            if (recipeId.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                    && recipeId.getPath().startsWith("clay_molds/imprint_")
                    && recipe.getIngredients().stream()
                            .anyMatch(input -> input != Ingredient.EMPTY
                                    && java.util.Arrays.stream(input.getItems())
                                            .noneMatch(stack -> !stack.isEmpty()
                                                    && !stack.is(net.minecraft.world.item.Items.BARRIER)))) continue;
            ItemStack result = resultOf(recipe, access);
            boolean cooking = recipe.getType() == RecipeType.SMELTING || recipe.getType() == RecipeType.BLASTING;
            var inputStack = cooking ? firstInput(recipe) : ItemStack.EMPTY;
            boolean retained = cooking && isRetainedVanillaSmelting(recipeId, recipe, result);
            // GT6 Loader_Recipes_Furnace removes every cooking row whose input and output both
            // carry GT material data; the listener rows add the proper ones back below. Without this a
            // vanilla furnace turns ore blocks straight into ingots, the step GT6 deliberately removed.
            // Recipes this mod authors itself already encode the proper conversions (stone firing,
            // ceramic and mold firing), so only foreign rows are subject to the removal.
            if (cooking
                    && !retained
                    && !recipeId.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                    && replacements.contains(inputStack.getItem())
                    && oreDicted(inputStack)
                    && oreDicted(result)) {
                dropped++;
                continue;
            }
            boolean vanillaRawIron = retained && inputStack.is(net.minecraft.world.item.Items.RAW_IRON);
            boolean neverFurnace = cooking && (MachineRecipeMaps.isNeverFurnace(result) || vanillaRawIron);

            if (neverFurnace) {
                ItemStack scrap = vanillaRawIron
                        ? MachineRecipeMaps.vanillaRawIronOutput()
                        : MachineRecipeMaps.neverFurnaceOutput(result);
                if (recipe instanceof AbstractCookingRecipe cookingRecipe) {
                    rewritten.add(RecipeLookupCompat.entry(recipeId, unSmelt(recipeId, cookingRecipe, scrap)));
                    unsmelted++;
                }
                if (recipe.getType() == RecipeType.SMELTING) {
                    // Every option of the ingredient mirrors; taking only the display sample left
                    // the remaining accepted inputs unable to smelt in the GT oven.
                    var seen = new java.util.HashSet<Item>();
                    for (var candidate : smeltingInputs(recipe, recipeId)) {
                        ItemStack input = candidate.copyWithCount(1);
                        if (!input.isEmpty()
                                && seen.add(input.getItem())
                                && gregtech.content.recipe.FurnaceSmeltingRecipes.cooking(input.getItem())
                                        .isEmpty()
                                && replaceSmelting(furnace, input, scrap)) mirrored++;
                    }
                }
                continue;
            }

            rewritten.add(entry);
            if (recipe.getType() == RecipeType.SMELTING) {
                // Vanilla glass has one ingredient containing both sand variants. Mirroring only
                // its first stack restores the furnace recipe but still strands red sand in the GT oven.
                var inputs = smeltingInputs(recipe, recipeId);
                var seen = new java.util.HashSet<Item>();
                for (var candidate : inputs) {
                    ItemStack input = candidate.copyWithCount(1);
                    if (!input.isEmpty()
                            && seen.add(input.getItem())
                            && !result.isEmpty()
                            && gregtech.content.recipe.FurnaceSmeltingRecipes.cooking(input.getItem())
                                    .isEmpty()
                            && replaceSmelting(furnace, input, result)) mirrored++;
                }
            }
        }

        int fuelled = mirrorIntoFurnace(rewritten, access, furnace, includeClayMolds);
        RecipeLookupCompat.replaceUnique(manager, rewritten);
        LogUtils.getLogger()
                .info(
                        "Converted {} vanilla smelting recipes to GT6 oven recipes; {} un-smelted"
                                + " (NEVER_FURNACE materials yield scrap instead); {} material rows dropped; {} GT"
                                + " furnace rows added to the vanilla furnace.",
                        mirrored,
                        unsmelted,
                        dropped,
                        fuelled);
    }

    /**
     * Adds the GT furnace table's rows to the vanilla smelting list. GT6 {@code RM.add_smelting}
     * writes straight into {@code FurnaceRecipes}, a map keyed by input, so a GT row replaces a
     * vanilla one there. Source material listeners keep that priority, quantity, experience and
     * smoker/blast selection; other GT rows keep existing datapack choices.
     *
     * @return how many recipes were added
     */
    private static int mirrorIntoFurnace(
            List<RecipeLookupCompat.RecipeEntry> recipes,
            RegistryAccess access,
            RecipeMap furnace,
            boolean includeClayMolds) {
        preferMaterialRows(recipes, furnace);
        java.util.Set<Item> covered = new java.util.HashSet<>();
        for (var entry : recipes) {
            Recipe<?> recipe = entry.recipe();
            if (recipe.getType() != RecipeType.SMELTING) continue;
            for (var ingredient : recipe.getIngredients()) {
                for (ItemStack stack : ingredient.getItems()) covered.add(stack.getItem());
            }
        }
        int added = 0;
        var ordered = new ArrayList<>(furnace.recipeRows);
        ordered.sort(java.util.Comparator.comparing(
                        (gregtech.engine.recipe.Recipe row) -> sortKey(firstStack(row.itemInputs), access))
                .thenComparing(row -> sortKey(firstStack(row.itemOutputs), access)));
        for (gregtech.engine.recipe.Recipe gt : ordered) {
            if (!gt.enabled || gt.hidden) continue;
            if (hasFluidInput(gt)) continue; // the vanilla furnace has no fluid tank
            ItemStack input = firstStack(gt.itemInputs);
            ItemStack output = firstStack(gt.itemOutputs);
            if (input.isEmpty() || output.isEmpty() || input.getCount() != 1) continue;
            var ingredient = cookingIngredient(input);
            if (ingredient == null) continue;
            if (!covered.add(input.getItem())) continue; // the vanilla list already covers this input
            var cooking = gregtech.content.recipe.FurnaceSmeltingRecipes.cooking(input.getItem());
            float experience = cooking.map(data -> data.experience()).orElse(0.0F);
            var category = cooking.map(data -> data.food()).orElse(false)
                    ? CookingBookCategory.FOOD
                    : CookingBookCategory.MISC;
            var itemId = Mc.itemId(input.getItem());
            var id = ResourceLocation.fromNamespaceAndPath(
                    GregTechIdentity.REGISTRY_NAMESPACE, "furnace/" + itemId.getNamespace() + "/" + itemId.getPath());
            // vanilla furnace cooking time, as in GT6's FurnaceRecipes registration
            recipes.add(RecipeLookupCompat.entry(
                    id, RecipeLookupCompat.smelting(id, "", category, ingredient, output.copy(), experience, 200)));
            ADDED_TO_VANILLA.add(input);
            added++;
        }
        if (includeClayMolds) mirrorClayMoldBlasting(recipes);
        mirrorMaterialCooking(recipes, furnace);
        return added;
    }

    /** A native ore's host can be invalid even when the item matches the furnace row. */
    private static @org.jetbrains.annotations.Nullable Ingredient cookingIngredient(ItemStack input) {
        if (input.getItem() instanceof BlockItem item && item.getBlock() instanceof OreBlock) {
            var ore = NativeOreIngredient.resolve(Mc.itemId(item));
            return ore == null ? null : ore.asIngredient();
        }
        return Ingredient.of(input);
    }

    /** Original MTE firing enables blast furnace as well as ordinary furnace (F,F,T). */
    private static void mirrorClayMoldBlasting(List<RecipeLookupCompat.RecipeEntry> recipes) {
        var covered = new java.util.HashSet<Item>();
        for (var entry : recipes) {
            var recipe = entry.recipe();
            if (recipe.getType() != RecipeType.BLASTING) continue;
            for (var ingredient : recipe.getIngredients())
                for (var stack : ingredient.getItems()) covered.add(stack.getItem());
        }
        int added = 0;
        for (var raw : gregtech.content.recipe.ClayMoldCatalog.RAW) {
            var input = gregtech.content.recipe.ClayMoldRecipes.input(raw);
            if (!covered.add(input.getItem())) continue;
            var output = gregtech.content.recipe.ClayMoldRecipes.output(raw);
            var id = ResourceLocation.fromNamespaceAndPath(
                    GregTechIdentity.REGISTRY_NAMESPACE, "clay_molds/blast_" + raw.id());
            recipes.add(RecipeLookupCompat.entry(
                    id,
                    RecipeLookupCompat.blasting(
                            id, "", CookingBookCategory.MISC, Ingredient.of(input), output, 0.0F, 100)));
            added++;
        }
        LogUtils.getLogger().info("[gregtech] Original clay mold blast firing: {} rows", added);
    }

    /** RM.add_smelting overwrites the same source input; split mixed ingredients so unrelated choices survive. */
    private static void preferMaterialRows(List<RecipeLookupCompat.RecipeEntry> recipes, RecipeMap furnace) {
        var source = new java.util.HashSet<Item>();
        for (var row : furnace.recipeRows) {
            if (!row.enabled || row.hidden) continue;
            var input = firstStack(row.itemInputs);
            if (input.is(net.minecraft.world.item.Items.COBBLESTONE) || input.is(net.minecraft.world.item.Items.STONE))
                continue;
            if (!input.isEmpty()
                    && input.getCount() == 1
                    && gregtech.content.recipe.FurnaceSmeltingRecipes.cooking(input.getItem())
                            .isPresent()) source.add(input.getItem());
        }
        List<RecipeLookupCompat.RecipeEntry> filtered = new ArrayList<>();
        for (var entry : recipes) {
            var recipe = entry.recipe();
            if (!(recipe instanceof AbstractCookingRecipe row)
                    || (recipe.getType() != RecipeType.SMELTING
                            && recipe.getType() != RecipeType.SMOKING
                            && recipe.getType() != RecipeType.BLASTING)) {
                filtered.add(entry);
                continue;
            }
            var choices = row.getIngredients().isEmpty()
                    ? new ItemStack[0]
                    : row.getIngredients().get(0).getItems();
            var remaining = java.util.Arrays.stream(choices)
                    .filter(stack -> !source.contains(stack.getItem()))
                    .toArray(ItemStack[]::new);
            if (remaining.length == choices.length) {
                filtered.add(entry);
                continue;
            }
            if (remaining.length == 0) continue;
            var id = entry.id();
            var excluded = java.util.Arrays.stream(choices)
                    .filter(stack -> source.contains(stack.getItem()))
                    .toArray(ItemStack[]::new);
            var ingredient =
                    RecipeLookupCompat.differenceIngredient(row.getIngredients().get(0), Ingredient.of(excluded));
            var result = row.getResultItem(RegistryAccess.EMPTY).copy();
            Recipe<?> replacement = recipe.getType() == RecipeType.SMOKING
                    ? RecipeLookupCompat.smoking(
                            id,
                            row.getGroup(),
                            row.category(),
                            ingredient,
                            result,
                            row.getExperience(),
                            row.getCookingTime())
                    : recipe.getType() == RecipeType.BLASTING
                            ? RecipeLookupCompat.blasting(
                                    id,
                                    row.getGroup(),
                                    row.category(),
                                    ingredient,
                                    result,
                                    row.getExperience(),
                                    row.getCookingTime())
                            : RecipeLookupCompat.smelting(
                                    id,
                                    row.getGroup(),
                                    row.category(),
                                    ingredient,
                                    result,
                                    row.getExperience(),
                                    row.getCookingTime());
            filtered.add(RecipeLookupCompat.entry(id, replacement));
        }
        recipes.clear();
        recipes.addAll(filtered);
    }

    /** Source Listener_Furnace_Smelting sends food to smokers and other source materials to blast furnaces. */
    private static void mirrorMaterialCooking(List<RecipeLookupCompat.RecipeEntry> recipes, RecipeMap furnace) {
        var smoked = new java.util.HashSet<Item>();
        var blasted = new java.util.HashSet<Item>();
        for (var entry : recipes) {
            var recipe = entry.recipe();
            if (recipe.getType() != RecipeType.SMOKING && recipe.getType() != RecipeType.BLASTING) continue;
            var covered = recipe.getType() == RecipeType.SMOKING ? smoked : blasted;
            for (var ingredient : recipe.getIngredients())
                for (var stack : ingredient.getItems()) covered.add(stack.getItem());
        }
        int added = 0;
        for (var row : furnace.recipeRows) {
            if (!row.enabled || row.hidden) continue;
            if (hasFluidInput(row)) continue; // the vanilla smoker/blast furnace has no fluid tank
            var input = firstStack(row.itemInputs);
            var output = firstStack(row.itemOutputs);
            if (input.isEmpty() || output.isEmpty() || input.getCount() != 1) continue;
            var metadata = gregtech.content.recipe.FurnaceSmeltingRecipes.cooking(input.getItem());
            if (metadata.isEmpty()) continue;
            var data = metadata.get();
            var covered = data.food() ? smoked : blasted;
            var ingredient = cookingIngredient(input);
            if (ingredient == null) continue;
            if (!covered.add(input.getItem())) continue;
            var itemId = Mc.itemId(input.getItem());
            var id = ResourceLocation.fromNamespaceAndPath(
                    GregTechIdentity.REGISTRY_NAMESPACE,
                    "material_cooking/" + (data.food() ? "smoking/" : "blasting/") + itemId.getNamespace() + "/"
                            + itemId.getPath());
            Recipe<?> recipe = data.food()
                    ? RecipeLookupCompat.smoking(
                            id, "", CookingBookCategory.FOOD, ingredient, output.copy(), data.experience(), 100)
                    : RecipeLookupCompat.blasting(
                            id, "", CookingBookCategory.MISC, ingredient, output.copy(), data.experience(), 100);
            recipes.add(RecipeLookupCompat.entry(id, recipe));
            added++;
        }
        LogUtils.getLogger().info("[gregtech] Original material smoker/blast rows: {}", added);
    }

    private static final List<ItemStack> ADDED_TO_VANILLA = new ArrayList<>();

    /** The inputs whose GT furnace row was mirrored into the vanilla furnace, for tests and reports. */
    public static List<ItemStack> addedToVanillaFurnace() {
        return java.util.Collections.unmodifiableList(ADDED_TO_VANILLA);
    }

    private static String sortKey(ItemStack stack, RegistryAccess access) {
        return stack.isEmpty()
                ? ""
                : gregtech.bridge.stack.NbtCompat.saveItem(stack, access).toString();
    }

    private static ItemStack firstStack(ItemStack[] stacks) {
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                return stack.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    /** A row that consumes a fluid cannot live in the vanilla furnace or smoker/blast furnace. */
    private static boolean hasFluidInput(gregtech.engine.recipe.Recipe row) {
        for (var fluid : row.fluidInputs) if (fluid != null && !fluid.isEmpty()) return true;
        return false;
    }

    /** Replaces a cooking recipe's result, keeping id, ingredient, experience and time. */
    private static Recipe<?> unSmelt(ResourceLocation id, AbstractCookingRecipe recipe, ItemStack result) {
        Ingredient ingredient = recipe.getIngredients().isEmpty()
                ? Ingredient.EMPTY
                : recipe.getIngredients().get(0);
        if (recipe instanceof BlastingRecipe) {
            return RecipeLookupCompat.blasting(
                    id,
                    recipe.getGroup(),
                    recipe.category(),
                    ingredient,
                    result,
                    recipe.getExperience(),
                    recipe.getCookingTime());
        }
        return RecipeLookupCompat.smelting(
                id,
                recipe.getGroup(),
                recipe.category(),
                ingredient,
                result,
                recipe.getExperience(),
                recipe.getCookingTime());
    }

    private static ItemStack resultOf(Recipe<?> recipe, RegistryAccess access) {
        try {
            return recipe.getResultItem(access);
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    /** Modern composition data also covers sand and clay, but no material listener replaces these rows. */
    private static boolean isRetainedVanillaSmelting(
            net.minecraft.resources.ResourceLocation id, Recipe<?> recipe, ItemStack output) {
        if (!id.getNamespace().equals("minecraft")
                || (recipe.getType() != RecipeType.SMELTING && recipe.getType() != RecipeType.BLASTING)
                || recipe.getIngredients().size() != 1) return false;
        var inputs = recipe.getIngredients().get(0).getItems();
        if (inputs.length == 0) return false;
        // Re-applying the bridge must also retain its own exact iron-scrap rewrite.
        var ironScrap = MachineRecipeMaps.vanillaRawIronOutput();
        if (!ironScrap.isEmpty()
                && output.getCount() == ironScrap.getCount()
                && StackCompat.sameItem(output, ironScrap)
                && java.util.Arrays.stream(inputs).allMatch(stack -> stack.is(net.minecraft.world.item.Items.RAW_IRON)))
            return true;
        if (recipe instanceof AbstractCookingRecipe cookingRecipe
                && cookingRecipe.category() == CookingBookCategory.FOOD) return true;
        if (output.getCount() != 1) return false;
        // Modern raw-metal items are not GT oreRaw aliases. Keep their ordinary cooking entry;
        // the existing NEVER_FURNACE output policy below still turns iron into scrap.
        var raw = output.is(net.minecraft.world.item.Items.COPPER_INGOT)
                ? net.minecraft.world.item.Items.RAW_COPPER
                : output.is(net.minecraft.world.item.Items.GOLD_INGOT)
                        ? net.minecraft.world.item.Items.RAW_GOLD
                        : output.is(net.minecraft.world.item.Items.IRON_INGOT)
                                ? net.minecraft.world.item.Items.RAW_IRON
                                : null;
        if (raw != null) return java.util.Arrays.stream(inputs).allMatch(stack -> stack.is(raw));
        // Ancient debris has no GT material furnace row (MELTING without FURNACE). Dropping the
        // vanilla debris -> scrap rows would strand both the scrap and the netherite ingot recipe.
        if (output.is(net.minecraft.world.item.Items.NETHERITE_SCRAP))
            return java.util.Arrays.stream(inputs)
                    .allMatch(stack -> stack.is(net.minecraft.world.item.Items.ANCIENT_DEBRIS));
        if (recipe.getType() != RecipeType.SMELTING) return false;
        if (output.is(net.minecraft.world.item.Items.STONE))
            return java.util.Arrays.stream(inputs)
                    .allMatch(stack -> stack.is(net.minecraft.world.item.Items.COBBLESTONE));
        if (output.is(net.minecraft.world.item.Items.SMOOTH_STONE))
            return java.util.Arrays.stream(inputs).allMatch(stack -> stack.is(net.minecraft.world.item.Items.STONE));
        if (output.is(net.minecraft.world.item.Items.TERRACOTTA))
            return java.util.Arrays.stream(inputs).allMatch(stack -> stack.is(net.minecraft.world.item.Items.CLAY));
        if (output.is(net.minecraft.world.item.Items.BRICK))
            return java.util.Arrays.stream(inputs)
                    .allMatch(stack -> stack.is(net.minecraft.world.item.Items.CLAY_BALL));
        if (output.is(net.minecraft.world.item.Items.GLASS))
            return java.util.Arrays.stream(inputs)
                    .allMatch(stack -> stack.is(net.minecraft.world.item.Items.SAND)
                            || stack.is(net.minecraft.world.item.Items.RED_SAND));
        return false;
    }

    /** Only material rules may delete or replace a foreign cooking row; descriptive data stays descriptive. */
    private static boolean oreDicted(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return gregtech.engine.material.ItemMaterialRegistry.hasMaterialProcessingRule(stack);
    }

    /** Rows imported during this pass must not displace later smelting or blasting recipes. */
    private static Set<Item> cookingReplacementInputs(RecipeMap furnace) {
        var inputs = new HashSet<Item>();
        for (var row : furnace.recipeRows) {
            if (!row.enabled || row.hidden || hasFluidInput(row)) continue;
            ItemStack candidate = firstStack(row.itemInputs);
            ItemStack output = firstStack(row.itemOutputs);
            if (!candidate.isEmpty() && candidate.getCount() == 1 && !output.isEmpty()) inputs.add(candidate.getItem());
        }
        return inputs;
    }

    private static boolean replaceSmelting(RecipeMap furnace, ItemStack input, ItemStack output) {
        if (furnace == MachineRecipeMaps.Furnace) return MachineRecipeMaps.replaceSmelting(input, output);
        if (input == null || input.isEmpty() || output == null || output.isEmpty()) return false;
        var pool = furnace.recipesByInputItem.get(input.getItem());
        if (pool != null) {
            var plain = new ArrayList<gregtech.engine.recipe.Recipe>();
            for (var row : pool) {
                if (!hasFluidInput(row)) plain.add(row);
            }
            if (!plain.isEmpty()) furnace.removeAll(plain);
        }
        return furnace.register(RecipeBuilder.of(16, 16)
                        .itemInputs(input)
                        .itemOutputs(MachineRecipeMaps.neverFurnaceOutput(output))
                        .optimize(true))
                != null;
    }

    /**
     * Every accepted input of a smelting row. A custom ingredient that resolves to no concrete
     * stack cannot be mirrored into the oven's stack-keyed table; report it instead of importing
     * its display sample as if it were the real match.
     */
    private static ItemStack[] smeltingInputs(Recipe<?> recipe, net.minecraft.resources.ResourceLocation id) {
        if (recipe.getIngredients().isEmpty()) return new ItemStack[0];
        var items = recipe.getIngredients().get(0).getItems();
        var resolved = java.util.Arrays.stream(items)
                .filter(stack -> !stack.isEmpty() && !stack.is(net.minecraft.world.item.Items.BARRIER))
                .toArray(ItemStack[]::new);
        if (resolved.length != items.length)
            com.mojang.logging.LogUtils.getLogger()
                    .info(
                            "[gregtech] Smelting input of {} has {} unresolved option(s); not mirrored",
                            id,
                            items.length - resolved.length);
        return resolved;
    }

    private static ItemStack firstInput(Recipe<?> recipe) {
        var ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) return ItemStack.EMPTY;
        var items = ingredients.get(0).getItems();
        if (items.length == 0) return ItemStack.EMPTY;
        ItemStack stack = items[0].copy();
        stack.setCount(1);
        return stack;
    }
}

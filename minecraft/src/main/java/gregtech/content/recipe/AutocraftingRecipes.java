/*
 * Adapted from GregTech-6 Team's RecipeMapAutocrafting (2024), LGPL-3.0-or-later.
 */
package gregtech.content.recipe;

import gregtech.engine.recipe.AutocraftableCraftingRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.data.UsbDataCable;
import gregtech.content.data.UsbDataMedia;
import gregtech.content.tool.CraftingToolDefinitions;
import gregtech.engine.stack.StackCompat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.*;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

public final class AutocraftingRecipes {

    private AutocraftingRecipes() {
    }
    public static final TagKey<Item> BLUEPRINTS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("gt6ce",
            "autocrafter/blueprints"));
    public static final TagKey<Item> INFINITE = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("gt6ce",
            "autocrafter/infinite"));

    private record Candidate(ResourceLocation id, CraftingRecipe recipe, int occupiedSlots) {}

    private static final class Cache {
        private final List<Candidate> recipes;
        private final Map<Integer, List<Candidate>> byOccupiedSlots = new HashMap<>();
        final Map<ResourceLocation, Boolean> permissions = new HashMap<>();

        Cache(RecipeManager manager) {
            var ordered = new ArrayList<Candidate>();
            for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
                /*var recipe = entry.value();
                var id = entry.id();
*///?} else {
                var recipe = entry;
                var id = entry.getId();
//?}
                ordered.add(new Candidate(id, recipe, occupiedSlots(recipe)));
            }
            recipes = List.copyOf(ordered);
        }

        List<Candidate> candidates(int occupiedSlots) {
            // Native order still decides overlaps, including custom recipes without a known size.
            return byOccupiedSlots.computeIfAbsent(occupiedSlots, size -> recipes.stream()
                    .filter(candidate -> candidate.occupiedSlots() < 0 || candidate.occupiedSlots() == size)
                    .toList());
        }
    }

    private static int occupiedSlots(CraftingRecipe recipe) {
        var recipeClass = recipe.getClass();
        if (recipeClass == ShapelessRecipe.class || recipeClass == ToolShapelessRecipe.class
                || recipeClass == FiniteBottleFillingRecipe.class)
            return recipe.getIngredients().size();
        if (recipeClass != ShapedRecipe.class && recipeClass != ToolShapedRecipe.class) return -1;
        int count = 0;
        for (var ingredient : recipe.getIngredients()) {
            // An unknown predicate can accept an empty slot, so only native ingredients constrain the count.
//? if >=1.21.1 {
            /*if (ingredient.isCustom()) return -1;
*///?} else {
            if (ingredient.getClass() != Ingredient.class) return -1;
//?}
            if (!ingredient.isEmpty()) count++;
        }
        return count;
    }

    private static final Map<RecipeManager, Cache> CACHES = Collections.synchronizedMap(new WeakHashMap<>());

    public static void invalidate(RecipeManager manager) {
        CACHES.remove(manager);
    }

    private static String id(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE) ? id.getPath() : "";
    }

    public static boolean isProgram(ItemStack stack) {
        return !stack.isEmpty() && (id(stack).equals("blueprint") || UsbDataMedia.stickTier(stack) >= 1
                || UsbDataMedia.cableTier(stack) >= 1 || stack.is(BLUEPRINTS));
    }

    private static boolean infinite(ItemStack stack) {
        return CraftingToolDefinitions.infinite(id(stack)) || stack.is(INFINITE);
    }

    public static ItemStack[] blueprint(Level level, BlockEntity machine, ItemStack program) {
        if (!isProgram(program)) return new ItemStack[0];
        var root = CraftingBlueprintData.itemData(program);
        if (id(program).equals("blueprint")
                || root.contains(AutocraftingRules.BLUEPRINT_KEY, 10)
                || root.contains(AutocraftingRules.LEGACY_KEY, 9))
            return CraftingBlueprintData.read(level, root);
        if (UsbDataMedia.cableTier(program) >= 1) {
            var data = UsbDataCable.readAdjacentMatching(machine, program, 1, file -> CraftingBlueprintData.read(level, file).length > 0);
            return CraftingBlueprintData.read(level, data);
        }
        // USB 1.0 and its source higher-tier substitutes keep the grid in gt.usb.data.
        var data = root.contains("gt.usb.data", 10) ? root.getCompound("gt.usb.data") : null;
        return CraftingBlueprintData.read(level, data);
    }

    public static boolean containsInput(Level level, BlockEntity machine, ItemStack program, ItemStack stack) {
        for (ItemStack cell : blueprint(level, machine, program))
        if (StackCompat.sameItem(cell, stack)) return true;
        return false;
    }

    private static boolean permitted(Level level, Cache cache, ResourceLocation id, CraftingRecipe recipe) {
        if (recipe instanceof AutocraftableCraftingRecipe gt && !gt.isAutocraftableByGT()) return false;
        if (!(recipe instanceof AutocraftableCraftingRecipe)
                && !ConfiguredRecipeRules.keepVanillaStorageBlockRecipe(id)
                && gregtech.content.recipe.FormConversionCraftingRecipeInjector.disallowsPlainRecipe(id, recipe,
                        level.registryAccess())) return false;
        return cache.permissions.computeIfAbsent(id, unused -> {
            if (level.getServer() == null) return true;
//? if >=1.21.1 {
            /*var location = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "recipe/" + id.getPath() + ".json");
*///?} else {
            var location = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "recipes/" + id.getPath() + ".json");
//?}
            var resource = level.getServer().getResourceManager().getResource(location);
            if (resource.isEmpty()) return true;
            try (var reader = resource.get().openAsReader()) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                return !json.has("gregtech_autocraftable") || json.get("gregtech_autocraftable").getAsBoolean();
            } catch (java.io.IOException | RuntimeException error) {
                return false;
            }
        });
    }

    public static Recipe find(Level level, BlockEntity machine, ItemStack program,
            List<ItemStack> available, List<FluidStack> fluids) {
        if (level == null || level.isClientSide || available.isEmpty()) return null;
        return plan(level, level.getRecipeManager(), blueprint(level, machine, program));
    }

    static Recipe plan(Level level, RecipeManager manager, ItemStack[] pattern) {
        var grouped = AutocraftingRules.inputs(Arrays.asList(pattern), ItemStack::isEmpty,
                s -> s.getItem() instanceof gregtech.content.item.GTToolItem
                || s.getItem() instanceof gregtech.content.item.ElectricToolItem,
                StackCompat::sameItem, AutocraftingRecipes::infinite);
        if (grouped == null || grouped.isEmpty()) return null;
        var owner = new AbstractContainerMenu(null, 0) {

            public boolean stillValid(Player player) {
                return false;
            }

            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }
        };
        var grid = new TransientCraftingContainer(owner, 3, 3);
        int occupied = 0;
        for (int i = 0; i < pattern.length; i++) {
            if (pattern[i].isEmpty()) continue;
            grid.setItem(i, pattern[i].copy());
            occupied++;
        }
        var cache = CACHES.computeIfAbsent(manager, Cache::new);
//? if >=1.21.1 {
        /*var craftingInput = grid.asCraftInput();
*///?} else {
        var craftingInput = grid;
//?}
        CraftingRecipe chosen = null;
        for (var candidate : cache.candidates(occupied)) {
            var recipe = candidate.recipe();
            if (!recipe.matches(craftingInput, level) || !permitted(level, cache, candidate.id(), recipe)) continue;
            chosen = recipe;
            break;
        }
        if (chosen == null) return null;
        ItemStack product = chosen.assemble(craftingInput, level.registryAccess());
        if (product.isEmpty()) return null;
        var outputs = new ArrayList<AutocraftingRules.Amount<ItemStack>>();
        outputs.add(new AutocraftingRules.Amount<>(product, product.getCount()));
        var remaining = chosen.getRemainingItems(craftingInput);
        for (int slot = 0; slot < remaining.size(); slot++) {
            var container = remaining.get(slot);
            if (!container.isEmpty() && !infinite(craftingInput.getItem(slot)))
                outputs.add(new AutocraftingRules.Amount<>(container, container.getCount()));
        }
        var plan = AutocraftingRules.optimize(grouped, outputs, StackCompat::sameItem);
        if (plan.outputs().isEmpty()) return null;
        var inputs = new ArrayList<ItemStack>();
        var catalysts = new ArrayList<Integer>();
        for (var input : plan.inputs()) {
            if (input.count() == 0 || input.retained()) catalysts.add(inputs.size());
            inputs.add(input.sample().copyWithCount(Math.max(1, input.count())));
        }
        ItemStack[] products = plan.outputs().stream().map(v -> v.sample().copyWithCount(v.count())).toArray(ItemStack[]::new);
        Recipe result = new Recipe(inputs.toArray(ItemStack[]::new), products, null, null, null,
                plan.duration(), AutocraftingRules.POWER, 0);
        result.exactItemInputs = true;
        result.explicitCatalystsOnly = true;
        result.withCatalystInputs(catalysts.stream().mapToInt(Integer::intValue).toArray());
        return result;
    }
}

/*
 * Adapted from GregTech-6 Team's RecipeMapAutocrafting (2024), LGPL-3.0-or-later.
 */
package gregtech.content.recipe;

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

    public static Recipe find(Level level, BlockEntity machine, ItemStack program,
            List<ItemStack> available, List<FluidStack> fluids) {
        if (level == null || level.isClientSide || available.isEmpty()) return null;
        ItemStack[] pattern = blueprint(level, machine, program);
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
        for (int i = 0; i < pattern.length; i++) grid.setItem(i, pattern[i].copy());
        var manager = level.getRecipeManager();
//? if >=1.21.1 {
        /*var craftInput = grid.asCraftInput();
        var chosen = manager.getRecipeFor(RecipeType.CRAFTING, craftInput, level)
                .map(RecipeHolder::value)
                .orElse(null);
*///?} else {
        var chosen = manager.getRecipeFor(RecipeType.CRAFTING, grid, level).orElse(null);
//?}
        if (chosen == null) return null;
//? if >=1.21.1 {
        /*ItemStack product = chosen.assemble(craftInput, level.registryAccess());
*///?} else {
        ItemStack product = chosen.assemble(grid, level.registryAccess());
//?}
        if (product.isEmpty()) return null;
        var outputs = new ArrayList<AutocraftingRules.Amount<ItemStack>>();
        outputs.add(new AutocraftingRules.Amount<>(product, product.getCount()));
        // The matched recipe owns its leftovers; GT recipes may return containers the items alone cannot.
//? if >=1.21.1 {
        /*var remaining = chosen.getRemainingItems(craftInput);
*///?} else {
        var remaining = chosen.getRemainingItems(grid);
//?}
        for (ItemStack container : remaining) {
            if (container.isEmpty()) continue;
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

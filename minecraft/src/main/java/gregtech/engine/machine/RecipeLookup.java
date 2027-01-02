package gregtech.engine.machine;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.UsbDataCable;
import gregtech.content.data.UsbDataMedia;
import gregtech.content.recipe.GTMaterialDataRecipes;
import gregtech.engine.machine.RecipeProcessor.Evaluation;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Recipe lookup for a basic machine, including the printer/replicator USB-cable fallback.
 */
public final class RecipeLookup {
    private RecipeLookup() {}

    /**
     * Whether a null {@link #find} answer is final while the inputs and the map's lookup revision
     * stay unchanged. Dynamic, contextual, USB-reading and live-predicate maps are never final.
     */
    public static boolean staticAnswerFinal(RecipeMap map) {
        if (map == null || !map.hasOnlyStaticLookup() || map.hasLiveItemPredicates()) return false;
        if (map == MachineRecipeMaps.Printer || map == MachineRecipeMaps.Replicator) return false;
        return true;
    }

    @Nullable
    static Evaluation find(
            BlockEntity owner,
            RecipeMap map,
            MachineInventory inventory,
            ItemStack autocraftingProgram,
            boolean searchOutputTanks,
            RecipeProcessor processor) {
        var items = inventory.matchingInputItems();
        boolean emptyOutputs = !map.requiresOutputs || !inventory.hasItemOutput();
        // A refused cost is not a negative lookup. Keep the first refusal if no variant fits,
        // and don't drain output tanks or follow the USB cable instead of a matched input.
        Evaluation[] refused = {null};
        int sides = searchOutputTanks && inventory.tanksOutput().length > 0 ? 2 : 1;
        for (int side = 0; side < sides; side++) {
            boolean outputTanks = side == 1;
            var fluids = outputTanks ? inventory.outputTankFluids() : inventory.inputFluids();
            var result =
                    map.planRecipe(items, fluids, emptyOutputs, owner.getLevel(), owner, autocraftingProgram, row -> {
                        var evaluation = processor.evaluate(row, outputTanks, fluids);
                        if (evaluation == null || evaluation.cost() != null) return evaluation;
                        if (refused[0] == null) refused[0] = evaluation;
                        return null;
                    });
            if (result != null) return result;
            if (refused[0] != null) return refused[0];
        }
        var port = usbPort(owner, map, inventory);
        return port == null ? null : processor.evaluate(port, false, inventory.inputFluids());
    }

    /** GT6's replicator accepts a USB cable in place of a retained stick. */
    @Nullable
    private static Recipe usbPort(BlockEntity owner, RecipeMap map, MachineInventory inventory) {
        if (map != MachineRecipeMaps.Replicator) return null;
        int requiredTier = gregtech.content.data.UsbDataRules.SCANNER_TIER;
        for (int slot = 0; slot < map.itemInputSlots; slot++) {
            ItemStack cable = inventory.items().getStackInSlot(slot);
            if (UsbDataMedia.cableTier(cable) < requiredTier) continue;
            CompoundTag data = UsbDataCable.readAdjacent(owner, cable, requiredTier);
            if (data == null) continue;
            Recipe fromPort = GTMaterialDataRecipes.replicatorFromPort(cable, data);
            if (fromPort != null) return fromPort;
        }
        return null;
    }
}

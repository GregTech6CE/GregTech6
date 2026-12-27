package gregtech.compat.common;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.GregTechTags;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.tool.ElectricToolAssembly;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Shared viewer subtype logic, full-charge lookup normalization, and active-recipe gates for
 * modular electric tools.
 */
public final class ElectricToolModularCatalog {
    private ElectricToolModularCatalog() {}

    /**
     * Default viewer subtype distinguishing bare empty chassis ({@code "empty"}), unpowered headed
     * tools ({@code "headed_unpowered"}), and powered usable headed tools
     * ({@code "headed_powered"}), so EMI/JEI {@code +} transfer accepts any usable headed tool
     * material while rejecting 0 EU tools that cannot craft.
     */
    public static String viewerSubtype(ItemStack stack) {
        if (!(stack.getItem() instanceof ElectricToolItem electric)) return "";
        if (!electric.hasHead(stack)) return "empty";
        return electric.isPoweredUsable(stack) ? "headed_powered" : "headed_unpowered";
    }

    /**
     * Returns a fully charged lookup twin when {@code stack} is a headed electric tool that is
     * currently unpowered or worn out ({@code !isPoweredUsable}), so {@code R}/{@code U} recipe
     * queries on a 0 EU tool intuitively show the same crafting sources and uses as a charged tool
     * while {@link #viewerSubtype} still prevents {@code +} from filling a dead tool into grids.
     *
     * <p>Returns {@link ItemStack#EMPTY} for empty chassis, non-electric items, and already
     * powered usable tools (which already share the {@code "headed_powered"} subtype).</p>
     */
    public static ItemStack chargedLookupStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ElectricToolItem electric)) {
            return ItemStack.EMPTY;
        }
        if (!electric.hasHead(stack) || electric.isPoweredUsable(stack)) {
            return ItemStack.EMPTY;
        }
        var material = electric.headMaterial(stack);
        if (!ElectricToolAssembly.validMaterial(material)) {
            return ItemStack.EMPTY;
        }
        ItemStack charged;
        var battery = electric.batteryItem(stack);
        if (battery != null) {
            charged = electric.assembledCharged(material, battery);
        } else {
            long capacity = electric.getEnergyCapacity(stack, GregTechTags.Energy.EU);
            long resolvedCapacity = capacity > 0 ? capacity : electric.defaultCapacity();
            if (resolvedCapacity <= 0) {
                return ItemStack.EMPTY;
            }
            charged = electric.assembledCharged(material, resolvedCapacity);
        }
        if (electric.monkeyWrenchMode(stack)) {
            StackData.putBoolean(charged, "gt.monkey_wrench", true);
        }
        return charged;
    }

    public static boolean isModularActive(@Nullable RecipeManager manager) {
        if (manager == null) return true;
        return RecipeLookupCompat.byKey(manager, ElectricToolAssembly.MODULAR_RECIPE_ID)
                instanceof ElectricToolModularRecipe;
    }

    public static boolean isDirectActive(@Nullable RecipeManager manager) {
        if (manager == null) return true;
        return RecipeLookupCompat.byKey(manager, ElectricToolAssembly.DIRECT_RECIPE_ID)
                instanceof ElectricToolDirectAssemblyRecipe;
    }
}

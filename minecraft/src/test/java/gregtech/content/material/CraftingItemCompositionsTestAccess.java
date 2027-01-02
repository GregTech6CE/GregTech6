package gregtech.content.material;

import gregtech.engine.material.ItemComposition;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeManager;

/** Test-only access to the package-private derivation seam on {@link CraftingItemCompositions}. */
public final class CraftingItemCompositionsTestAccess {
    private CraftingItemCompositionsTestAccess() {}

    public static Map<Item, ItemComposition> derive(
            RecipeManager manager,
            RegistryAccess access,
            Set<Item> trackedItems,
            Map<Item, Item> aliases,
            Function<Item, Optional<ItemComposition>> baseCompositions) {
        return CraftingItemCompositions.derive(manager, access, trackedItems, aliases, baseCompositions);
    }
}

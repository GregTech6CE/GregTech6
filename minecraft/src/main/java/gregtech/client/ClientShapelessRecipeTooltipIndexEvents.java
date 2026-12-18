package gregtech.client;

import gregtech.content.recipe.ShapelessRecipeTooltipIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.RecipeManager;

/** Rebuilds the shapeless tooltip index from the client's synced recipes. */
public final class ClientShapelessRecipeTooltipIndexEvents {
    private ClientShapelessRecipeTooltipIndexEvents() {}

    public static void onRecipesUpdated(RecipeManager recipes) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            ShapelessRecipeTooltipIndex.rebuild(
                    mc.getConnection() != null ? recipes : null,
                    mc.getConnection() != null ? mc.getConnection().registryAccess() : null);
        }
    }
}

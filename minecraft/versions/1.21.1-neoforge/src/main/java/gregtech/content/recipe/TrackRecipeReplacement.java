package gregtech.content.recipe;

import java.util.List;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Removes the vanilla shaped rail rows that the GT track family replaces and adds the runtime track recipes. */
public final class TrackRecipeReplacement {
    private static final Set<net.minecraft.world.item.Item> REPLACED =
            Set.of(Items.RAIL, Items.POWERED_RAIL, Items.DETECTOR_RAIL, Items.ACTIVATOR_RAIL);

    private TrackRecipeReplacement() {}

    static void apply(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        int before = recipes.size();
        recipes.removeIf(holder -> !holder.id().getNamespace().equals("gt6ce")
                && (holder.id().getNamespace().equals("minecraft")
                                ? gregtech.GregTechConfig.Rule.REPLACE_VANILLA_RECIPES
                                : gregtech.GregTechConfig.Rule.REPLACE_MOD_RECIPES)
                        .enabled()
                && holder.value() instanceof ShapedRecipe
                && REPLACED.contains(holder.value().getResultItem(access).getItem()));
        int removed = before - recipes.size();
        if (removed > 0) {
            com.mojang.logging.LogUtils.getLogger()
                    .info("[gregtech] Replaced {} conflicting shaped rail recipes", removed);
        }
        NeoRuntimeCraftingContributors.addTracks(recipes);
    }
}

package gregtech.content.recipe;

import gregtech.GregTech;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge lifecycle adapter; the publication sequence itself lives in {@link RecipePublication}. */
@Mod.EventBusSubscriber(modid = GregTech.MODID)
public final class RuntimeRecipeLifecycle {
    static {
        RecipePublication.register((manager, access) -> {
            List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
            BottleFillingRecipeInjector.apply(recipes, access);
            ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
            FormConversionRuntimeInjector.apply(recipes, access);
            HandToolCraftingRecipeInjector.apply(recipes, access);
            StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
            ToolCraftingRecipeInjector.apply(recipes, access);
            TrackRecipeInjector.apply(recipes, access);
            WoodCraftingRuntimeInjector.apply(recipes, access);
            BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
            var unique = new LinkedHashMap<ResourceLocation, Recipe<?>>(recipes.size());
            for (var recipe : recipes) unique.putIfAbsent(recipe.getId(), recipe);
            var deduped = new ArrayList<Recipe<?>>(unique.values());
            int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                    deduped, access, entry -> ((Recipe<?>) entry).getId(), entry -> (Recipe<?>) entry);
            RecipePublication.logDuplicates(duplicates);
            manager.replaceRecipes(deduped);
        });
    }

    private RuntimeRecipeLifecycle() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void started(ServerStartedEvent event) {
        RecipePublication.publish(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void syncing(OnDatapackSyncEvent event) {
        RecipePublication.publish(event.getPlayerList().getServer());
    }

    /** Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates. */
    public static void replaceGenerated(RecipeManager manager, Collection<Recipe<?>> recipes) {
        Map<ResourceLocation, Recipe<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var recipe : recipes) unique.putIfAbsent(recipe.getId(), recipe);
        manager.replaceRecipes(unique.values());
    }
}

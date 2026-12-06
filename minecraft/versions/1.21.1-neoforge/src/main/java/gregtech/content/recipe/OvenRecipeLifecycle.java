package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** NeoForge lifecycle adapter; the publication sequence itself lives in {@link RecipePublication}. */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class OvenRecipeLifecycle {
    static {
        RecipePublication.register((manager, access) -> {
            List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
            contributeAll(recipes, access);
            var unique = new LinkedHashMap<ResourceLocation, RecipeHolder<?>>(recipes.size());
            for (var holder : recipes) unique.putIfAbsent(holder.id(), holder);
            var deduped = new ArrayList<RecipeHolder<?>>(unique.values());
            int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                    deduped,
                    access,
                    entry -> ((RecipeHolder<?>) entry).id(),
                    entry -> ((RecipeHolder<?>) entry).value());
            RecipePublication.logDuplicates(duplicates);
            manager.replaceRecipes(deduped);
        });
    }

    private OvenRecipeLifecycle() {}

    /** Runs all runtime crafting contributors into one shared mutable batch. */
    public static void contributeAll(List<RecipeHolder<?>> recipes, RegistryAccess access) {
        NeoRuntimeCraftingContributors.addBottleFilling(recipes);
        ConstructionCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        FormConversionRecipeReplacement.apply(recipes, access);
        NeoRuntimeCraftingContributors.addHandCrafting(recipes, access);
        StoneCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
        NeoRuntimeCraftingContributors.addToolCrafting(recipes);
        TrackRecipeReplacement.apply(recipes, access);
        NeoRuntimeCraftingContributors.addWoodCrafting(recipes);
        BedrockFlowerCraftingRecipeInjector.add(GeneratedCraftingSink.batch(recipes));
    }

    /** Input rows precede generated rows. Existing data-pack IDs win instead of throwing duplicates. */
    public static void replaceGenerated(RecipeManager manager, Collection<RecipeHolder<?>> recipes) {
        Map<ResourceLocation, RecipeHolder<?>> unique = new LinkedHashMap<>(recipes.size());
        for (var holder : recipes) unique.putIfAbsent(holder.id(), holder);
        manager.replaceRecipes(unique.values());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void started(ServerStartedEvent event) {
        RecipePublication.publish(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void sync(OnDatapackSyncEvent event) {
        RecipePublication.publish(event.getPlayerList().getServer());
    }
}

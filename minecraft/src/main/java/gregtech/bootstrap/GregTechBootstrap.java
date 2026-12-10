package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.content.multiblock.PlainStructureBlocks;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.recipe.MachineRecipeBootstrap;
import gregtech.content.registry.GTDungeonBlocks;
import gregtech.content.registry.GTProjectiles;
import gregtech.content.registry.MultiblockRegistration;
import gregtech.engine.addon.AddonCoreServices;
import gregtech.engine.addon.AddonLoaderServices;
import gregtech.engine.addon.AddonPlatformServices;
import gregtech.engine.addon.ExclusiveOutputMaps;
import gregtech.engine.material.MaterialFormContent;
import org.slf4j.Logger;

public final class GregTechBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();

    private GregTechBootstrap() {}

    public static void bindAddonServices() {
        AddonCoreServices.bind();
        AddonPlatformServices.bind();
        AddonLoaderServices.bind();
    }

    public static void finishCommonSetup(GregTechAddon.Context context, String addonApiVersion) {
        MaterialFormContent.publish();
        GTBumbleBeeRecipes.register();
        GTBumbleBeeRecipes.registerDisplayRows();
        MachineRecipeBootstrap.load();
        GregTechAddons.dispatchRecipesReady(context);
        ExclusiveOutputMaps.audit();
        PlainStructureBlocks.resolve();
        MultiblockRegistration.validate();
        LOGGER.info("GT addon API {} ready: {}", addonApiVersion, GregTechAddons.registeredIds());
    }

    public static void registerVanillaInteractions() {
        GTProjectiles.registerDispensers();
        GTDungeonBlocks.registerPotPlants();
    }
}

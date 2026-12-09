package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddons;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;

/** One startup summary for both loaders; replaces the per-entry report blocks. */
public final class BootReport {
    private static final Logger LOGGER = LogUtils.getLogger();

    private BootReport() {}

    public static void log() {
        long itemCount = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        long blockCount = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        LOGGER.info("GT addon API {} ready: {}", GregTechAddons.apiVersion(), GregTechAddons.registeredIds());
        var collapsed = RecipeMap.collapsedSamples();
        LOGGER.info(
                "Recipe tables: {} rows dropped as collapsed by optimization, per map {}, e.g. {}",
                RecipeMap.collapsedRecipesDropped(),
                RecipeMap.collapsedByMap(),
                collapsed.subList(0, Math.min(8, collapsed.size())));
        LOGGER.info(
                "{} loaded: {} materials, {} items, {} blocks",
                GregTechIdentity.MOD_ID,
                GTMaterialRegistry.allMaterials().size(),
                itemCount,
                blockCount);
        if (itemCount == 0) {
            LOGGER.error(
                    "{} registered ZERO items — check MaterialPrefix bootstrap / DeferredRegister",
                    GregTechIdentity.MOD_ID);
        }
    }
}

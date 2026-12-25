package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.bridge.client.BakedModelMap;
import gregtech.content.block.energy.GearboxBlock;
import gregtech.content.registry.GTGearboxes;
import gregtech.engine.mod.GregTechIdentity;
import org.slf4j.Logger;

/** Replaces static six-sided gearbox cubes with GT6's per-face axle/gear textures. */
public final class GearboxClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();

    private GearboxClientModels() {}

    public static void onModifyBakingResult(BakedModelMap models) {
        GearboxBakedModel shared = new GearboxBakedModel();
        int replaced = 0;
        for (var entry : GTGearboxes.allGearboxes()) {
            if (!entry.isPresent()) continue;
            GearboxBlock block = entry.get();
            // Keep the baked static six-sided housing for item rendering.
            BlockItemClientModels.aliasWorldStates(models, block, shared);
            replaced += block.getStateDefinition().getPossibleStates().size();
        }
        LOGGER.info(
                "[{}] GT6 custom gearbox face models: {} blockstate variants replaced",
                GregTechIdentity.REGISTRY_NAMESPACE,
                replaced);
    }
}

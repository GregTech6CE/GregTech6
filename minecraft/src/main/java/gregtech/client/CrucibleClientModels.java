package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.SmeltingCrucibleBlock;
import gregtech.content.registry.GTSmeltery;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.mod.GregTechIdentity;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Crucibles: GT6 bowl hull via {@link CrucibleBlockBakedModel} + content BER top pass. */
public final class CrucibleClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();

    private CrucibleClientModels() {}

    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        for (MaterialTextureSet set : MaterialTextureSet.modeled()) {
            registrar.accept(CrucibleBowlIcons.sharedModelLocation(set));
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        int aliased = 0;
        int missing = 0;

        for (var entry : GTSmeltery.crucibles()) {
            if (!entry.isBound()) {
                continue;
            }
            SmeltingCrucibleBlock block = entry.get();
            CrucibleSpec spec = block.spec();
            ResourceLocation blockId = Mc.blockId(block);
            if (blockId == null) {
                continue;
            }

            MaterialTextureSet textureSet = MaterialIcons.resolveTextureSet(spec.material());
            BakedModel shared =
                    ClientModelEvents.findInherited(models, textureSet, CrucibleBowlIcons::sharedModelLocation);
            if (shared == null) {
                missing++;
                continue;
            }

            // Hull tint via block/item color handlers (tintindex 0), not vertex multiply.
            BakedModel worldModel = new CrucibleBlockBakedModel(shared);
            BakedModel itemModel = BlockItemClientModels.asBlockItem(shared);
            BlockItemClientModels.alias(models, block, worldModel, itemModel);
            aliased++;
        }

        LOGGER.info(
                "[{}] Crucible model aliasing: {} mapped, {} missing",
                GregTechIdentity.REGISTRY_NAMESPACE,
                aliased,
                missing);
    }
}

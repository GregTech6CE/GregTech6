package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.stone.GTStoneBlock;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.mod.GregTechIdentity;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

/** Ensures GT stone blocks, slabs, and block items resolve to {@code models/block/stones/...}. */
public final class StoneBlockClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();

    private StoneBlockClientModels() {}

    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        for (var entry : GTBlocks.allEntries()) {
            if (entry.isPresent() && entry.get() instanceof GTStoneBlock stone) {
                registrar.accept(Mc.gregtechId(stone.modelId()));
            }
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        int aliased = 0;
        int missing = 0;

        for (var entry : GTBlocks.allEntries()) {
            if (!entry.isPresent()) {
                continue;
            }
            Block block = entry.get();
            if (!(block instanceof GTStoneBlock stoneBlock)) {
                continue;
            }
            BakedModel shared = models.find(Mc.gregtechId(stoneBlock.modelId()));
            if (shared == null) {
                missing++;
                continue;
            }
            BakedModel itemModel = BlockItemClientModels.asBlockItem(shared);
            BlockItemClientModels.aliasBlockItem(models, block, itemModel);
            aliased++;
        }

        LOGGER.info(
                "[{}] Stone block model aliasing: {} mapped, {} missing",
                GregTechIdentity.REGISTRY_NAMESPACE,
                aliased,
                missing);
    }
}

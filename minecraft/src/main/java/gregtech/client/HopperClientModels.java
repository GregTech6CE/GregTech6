package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.registry.GTHoppers;
import gregtech.content.registry.RegisteredBlock;
import gregtech.engine.mod.GregTechIdentity;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

/** Hopper and queuehopper per-facing shared model registration and bake-time aliasing. */
public final class HopperClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String[] HOPPER_TYPES = {"hopper", "queuehopper"};

    private HopperClientModels() {}

    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        for (String type : HOPPER_TYPES) {
            for (Direction facing : Direction.values()) {
                registrar.accept(sharedModelLocation(type, facing));
            }
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        int hoppers = aliasHoppers(models, GTHoppers.hoppers(), "hopper");
        int queueHoppers = aliasHoppers(models, GTHoppers.queues(), "queuehopper");
        LOGGER.info(
                "[{}] Hopper model aliasing: {} hoppers, {} queuehoppers",
                GregTechIdentity.REGISTRY_NAMESPACE,
                hoppers,
                queueHoppers);
    }

    private static <T extends Block> int aliasHoppers(
            BakedModelMap models, Iterable<RegisteredBlock<T>> blocks, String texPath) {
        Map<Direction, BakedModel> byFacing = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.values()) {
            BakedModel facingModel = models.find(sharedModelLocation(texPath, facing));
            if (facingModel != null) {
                byFacing.put(facing, facingModel);
            }
        }
        if (byFacing.size() != 6) {
            LOGGER.warn(
                    "[{}] Missing hopper facing models: {} {}/6",
                    GregTechIdentity.REGISTRY_NAMESPACE,
                    texPath,
                    byFacing.size());
            return 0;
        }

        BakedModel itemInner = byFacing.get(Direction.DOWN);
        BakedModel worldModel = new HopperBakedModel(byFacing, itemInner);
        BakedModel itemModel = BlockItemClientModels.asBlockItem(itemInner);

        int aliased = 0;
        for (var entry : blocks) {
            if (!entry.isPresent()) continue;
            Block block = entry.get();
            ResourceLocation blockId = Mc.blockId(block);
            if (blockId == null) continue;
            models.put(blockId, "", worldModel);
            BlockItemClientModels.alias(models, block, worldModel, itemModel);
            aliased++;
        }
        return aliased;
    }

    private static ResourceLocation sharedModelLocation(String type, Direction facing) {
        return Mc.gregtechId("block/machine/" + type + "_" + facing.getSerializedName());
    }
}

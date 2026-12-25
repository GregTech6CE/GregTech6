package gregtech.client;

import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.CreativeTabIconItem;
import gregtech.content.registry.GTCreativeTabIcons;
import gregtech.engine.prefix.BlockMaterialPrefix;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class CreativeTabIconClientModels {
    private static final MaterialTextureSet ICON_SET = MaterialTextureSet.NONE;

    private CreativeTabIconClientModels() {}

    public static void onModifyBakingResult(BakedModelMap models) {
        for (var entry : GTCreativeTabIcons.allEntries()) {
            if (!(entry.get() instanceof CreativeTabIconItem iconItem)) {
                continue;
            }
            ResourceLocation itemId = Mc.itemId(entry.get());
            if (itemId == null) {
                continue;
            }
            BakedModel shared = resolveIconModel(models, iconItem);
            if (shared == null) {
                continue;
            }
            models.put(itemId, "inventory", shared);
        }
    }

    @Nullable
    private static BakedModel resolveIconModel(BakedModelMap models, CreativeTabIconItem iconItem) {
        MaterialPrefix materialPrefix = iconItem.materialPrefix();
        if (materialPrefix != null) {
            return lookupItemModel(models, materialPrefix);
        }
        BlockMaterialPrefix blockPrefix = iconItem.blockPrefix();
        if (blockPrefix != null) {
            return lookupBlockModel(models, blockPrefix);
        }
        return null;
    }

    private static BakedModel lookupItemModel(BakedModelMap models, MaterialPrefix prefix) {
        return models.find(MaterialIcons.sharedModelLocation(ICON_SET, prefix));
    }

    private static BakedModel lookupBlockModel(BakedModelMap models, BlockMaterialPrefix prefix) {
        BakedModel shared = models.find(BlockMaterialIcons.sharedModelLocation(ICON_SET, prefix));
        return shared == null ? null : BlockItemClientModels.asBlockItem(shared);
    }
}

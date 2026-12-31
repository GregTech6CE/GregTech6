package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.client.BakedModelMap;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

public final class MaterialBlockClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();

    private MaterialBlockClientModels() {}

    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        Set<ResourceLocation> registered = new HashSet<>();
        for (BlockMaterialPrefix prefix : BlockPrefixRegistry.all()) {
            if (!prefix.isAddon()) continue;
            register(registrar, registered, BlockMaterialIcons.addonModel(prefix));
        }
        for (MaterialSharedModelIndex.BlockModel model : MaterialSharedModelIndex.blocks()) {
            register(registrar, registered, BlockMaterialIcons.sharedModelLocation(model.set(), model.prefix()));
        }
    }

    private static void register(
            Consumer<ResourceLocation> registrar, Set<ResourceLocation> registered, ResourceLocation location) {
        if (registered.add(location)) {
            registrar.accept(location);
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        int aliased = 0;
        int missing = 0;
        Map<BakedModel, BakedModel> tintedModels = new IdentityHashMap<>();

        for (var entry : GTBlocks.allEntries()) {
            if (!entry.isPresent()) continue;
            var materialBlock = ItemMaterialForms.nativeBlockForm(entry.get());
            if (materialBlock == null) {
                continue;
            }
            // Ore blocks render via OreBakedModel (NBT-driven stone background), see OreClientModels.
            if (entry.get() instanceof gregtech.content.block.OreBlock) {
                continue;
            }
            BakedModel shared = resolveSharedModel(models, materialBlock);
            if (shared == null) {
                missing++;
                continue;
            }
            BakedModel tintedShared = tintedModels.computeIfAbsent(shared, MaterialBlockBakedModel::new);
            BakedModel itemModel = BlockItemClientModels.asBlockItem(tintedShared);
            BlockItemClientModels.alias(models, entry.get(), tintedShared, itemModel);
            aliased++;
        }

        LOGGER.info(
                "[{}] Material block model aliasing: {} mapped, {} missing",
                GregTechIdentity.REGISTRY_NAMESPACE,
                aliased,
                missing);
    }

    private static BakedModel resolveSharedModel(BakedModelMap models, FormIdentity materialBlock) {
        if (materialBlock.blockPrefix().isAddon()) {
            return models.find(BlockMaterialIcons.addonModel(materialBlock.blockPrefix()));
        }
        MaterialTextureSet primary = MaterialIcons.resolveTextureSet(materialBlock.material());
        return ClientModelEvents.findInherited(
                models, primary, set -> BlockMaterialIcons.sharedModelLocation(set, materialBlock.blockPrefix()));
    }
}

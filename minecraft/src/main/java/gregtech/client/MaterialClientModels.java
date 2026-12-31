package gregtech.client;

import com.mojang.logging.LogUtils;
import gregtech.api.material.MaterialTextureSet;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.mod.GregTechIdentity;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Maps each material item to a shared icon model ({@code models/item/material/{textureSet}/{prefix}.json}).
 * Per-material color comes from item tint on layer 0 — no per-item JSON required.
 */
public final class MaterialClientModels {
    private static final Logger LOGGER = LogUtils.getLogger();

    private MaterialClientModels() {}

    /**
     * Shared models under {@code models/item/material/...} must be registered explicitly or they are never baked.
     * Register exactly the combinations a registered item asks for, so this list and the model pack agree.
     */
    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        Set<ResourceLocation> registered = new HashSet<>();
        for (MaterialSharedModelIndex.ItemModel model : MaterialSharedModelIndex.items()) {
            ResourceLocation location = MaterialIcons.sharedModelLocation(model.set(), model.prefix());
            if (registered.add(location)) {
                registrar.accept(location);
            }
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        int aliased = 0;
        int missing = 0;

        for (var entry : GTItems.allEntries()) {
            var item = ItemMaterialForms.nativeItemForm(entry.get());
            if (item == null || item.prefix().isAddon()) {
                continue;
            }
            if (entry.get() instanceof gregtech.content.item.EnergyCrystalItem) {
                continue;
            }
            ResourceLocation itemId = Mc.itemId(entry.get());
            if (itemId == null) {
                continue;
            }
            BakedModel shared = resolveSharedModel(models, item);
            if (shared == null) {
                missing++;
                continue;
            }
            models.put(itemId, "inventory", shared);
            aliased++;
        }

        LOGGER.info(
                "[{}] Material model aliasing: {} mapped, {} missing shared model",
                GregTechIdentity.REGISTRY_NAMESPACE,
                aliased,
                missing);
    }

    private static BakedModel resolveSharedModel(BakedModelMap models, FormIdentity item) {
        MaterialTextureSet primary = MaterialIcons.resolveTextureSet(item.material());
        return ClientModelEvents.findInherited(
                models, primary, set -> MaterialIcons.sharedModelLocation(set, item.prefix()));
    }
}

package gregtech.client;

import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.registry.GTToolItems;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class GTToolModel {
    public static final ModelValues.Key<ItemStack> STACK = ModelValues.key();

    private GTToolModel() {}

    public static void registerIconsetModels(Consumer<ResourceLocation> registrar) {
        for (ResourceLocation icon : ToolIconSets.allRegisteredIcons()) {
            registrar.accept(iconsetModelId(icon));
            registrar.accept(iconsetOverlayModelId(icon));
        }
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        for (var entry : GTToolItems.all().entrySet()) {
            ResourceLocation itemId = Mc.itemId(entry.getValue().get());
            if (itemId == null) {
                continue;
            }
            BakedModel base = models.get(itemId, "inventory");
            if (base != null) {
                models.put(itemId, "inventory", new GTToolBakedModel(base));
            }
        }
        for (var holder : gregtech.content.registry.GTElectricItems.all()) {
            var id = BuiltInRegistries.ITEM.getKey(holder.get());
            var base = models.get(id, "inventory");
            if (base != null) models.put(id, "inventory", new GTToolBakedModel(base));
        }
    }

    public static ModelValues data(ItemStack stack) {
        return ModelValues.builder().with(STACK, stack).build();
    }

    public static ResourceLocation iconsetModelId(ResourceLocation icon) {
        return Mc.gregtechId("item/tool_iconset/" + ToolIconSets.baseName(icon));
    }

    public static ResourceLocation iconsetOverlayModelId(ResourceLocation icon) {
        return Mc.gregtechId("item/tool_iconset/" + ToolIconSets.baseName(icon) + "_overlay");
    }
}

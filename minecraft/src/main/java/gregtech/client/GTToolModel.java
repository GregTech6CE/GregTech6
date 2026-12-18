package gregtech.client;

import gregtech.content.registry.GTToolItems;
import gregtech.platform.Mc;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
//?}

public final class GTToolModel {
    public static final ModelProperty<ItemStack> STACK = new ModelProperty<>();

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
        for (var holder : gregtech.content.registry.GTElectricItems.tools()) {
            var id = BuiltInRegistries.ITEM.getKey(holder.get());
            var base = models.get(id, "inventory");
            if (base != null) models.put(id, "inventory", new GTToolBakedModel(base));
        }
    }

    public static ModelData data(ItemStack stack) {
        return ModelData.builder().with(STACK, stack).build();
    }

    public static ResourceLocation iconsetModelId(ResourceLocation icon) {
        return Mc.gregtechId("item/tool_iconset/" + ToolIconSets.baseName(icon));
    }

    public static ResourceLocation iconsetOverlayModelId(ResourceLocation icon) {
        return Mc.gregtechId("item/tool_iconset/" + ToolIconSets.baseName(icon) + "_overlay");
    }
}

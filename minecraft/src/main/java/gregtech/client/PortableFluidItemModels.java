package gregtech.client;

import gregtech.bridge.client.BakedModelMap;
import gregtech.content.item.PortableFluidContainerItem;
import net.minecraft.core.registries.BuiltInRegistries;

public final class PortableFluidItemModels {
    private PortableFluidItemModels() {}

    public static void models(BakedModelMap models) {
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof PortableFluidContainerItem vessel)
                    || !PortableFluidItemModel.supports(vessel.spec().shapeId())) continue;
            var id = BuiltInRegistries.ITEM.getKey(item);
            var model = models.get(id, "inventory");
            if (model == null) continue;
            models.put(
                    id,
                    "inventory",
                    new PortableFluidItemModel(model, vessel.spec().shapeId()));
        }
    }
}

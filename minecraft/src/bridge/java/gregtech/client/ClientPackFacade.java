package gregtech.client;

import gregtech.engine.resource.BuiltInPackResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
*///?} else {
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
//?}

/** Loader-specific pack and geometry-loader wiring kept in one place. */
public final class ClientPackFacade {
    private ClientPackFacade() {}

    public static Pack createSharedInventoryPack() {
        return BuiltInPackResources.createPack(
                SharedInventoryModelPack.PACK_ID,
                Component.literal("GregTech shared inventory models"),
                PackType.CLIENT_RESOURCES,
                Pack.Position.BOTTOM,
                SharedInventoryModelPack::new);
    }

    public static <G extends IUnbakedGeometry<G>> void registerGeometryLoader(
            ModelEvent.RegisterGeometryLoaders event, ResourceLocation id, IGeometryLoader<G> loader) {
//? if >=1.21.1 {
        /*event.register(id, loader);
*///?} else {
        event.register(id.getPath(), loader);
//?}
    }
}

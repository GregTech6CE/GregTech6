package gregtech.bridge.client;

import gregtech.client.SharedInventoryModelPack;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import gregtech.bridge.resource.BuiltInPackResources;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
*///?} else {
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
//?}

/** Loader-specific pack and geometry-loader wiring kept in one place. */
public final class ClientPackFacade {
    private ClientPackFacade() {}

    public record GeometryContext(ItemTransforms transforms, boolean useAmbientOcclusion, boolean useBlockLight) {}

    @FunctionalInterface
    public interface GeometryFactory {
        BakedModel bake(
                GeometryContext context,
                ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites,
                ModelState state,
                ItemOverrides overrides,
                @Nullable ResourceLocation modelLocation);
    }

    @FunctionalInterface
    public interface GeometryReader {
        GeometryFactory read(JsonObject json, JsonDeserializationContext context) throws JsonParseException;
    }

    @FunctionalInterface
    public interface GeometryRegistrar {
        void register(ResourceLocation id, GeometryReader reader);
    }

    public static Pack createSharedInventoryPack() {
        return BuiltInPackResources.createPack(
                SharedInventoryModelPack.PACK_ID,
                Component.translatable("pack.gt6ce.shared_inventory_models.title"),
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

    public static GeometryRegistrar geometryRegistrar(ModelEvent.RegisterGeometryLoaders event) {
        return (id, reader) -> registerGeometryLoader(
                event, id, (json, ctx) -> new BridgedGeometry(reader.read(json, ctx)));
    }

    private record BridgedGeometry(GeometryFactory factory) implements IUnbakedGeometry<BridgedGeometry> {
//? if >=1.21.1 {
        /*@Override
        public BakedModel bake(
                IGeometryBakingContext context,
                ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites,
                ModelState state,
                ItemOverrides overrides) {
            return bakeInternal(context, baker, sprites, state, overrides, null);
        }
*///?} else {
        @Override
        public BakedModel bake(
                IGeometryBakingContext context,
                ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites,
                ModelState state,
                ItemOverrides overrides,
                ResourceLocation modelLocation) {
            return bakeInternal(context, baker, sprites, state, overrides, modelLocation);
        }
//?}

        private BakedModel bakeInternal(
                IGeometryBakingContext context,
                ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites,
                ModelState state,
                ItemOverrides overrides,
                @Nullable ResourceLocation modelLocation) {
            return factory.bake(
                    new GeometryContext(
                            context.getTransforms(), context.useAmbientOcclusion(), context.useBlockLight()),
                    baker,
                    sprites,
                    state,
                    overrides,
                    modelLocation);
        }
    }
}

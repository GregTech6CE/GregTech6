package gregtech.client;

import gregtech.bridge.client.BakedQuadCompat;
import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.blockentity.FluidSpringBlockEntity;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Original solid spring: each face has the stored fluid beneath the fixed spring overlay. */
public final class FluidSpringBakedModel extends GTBakedModel {
    private final BakedModel inner;
    private final Fluid itemFluid;

    public FluidSpringBakedModel(BakedModel inner) {
        this(inner, Fluids.WATER);
    }

    public FluidSpringBakedModel(BakedModel inner, Fluid fluid) {
        this.inner = inner;
        this.itemFluid = fluid;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random) {
        return remap(inner.getQuads(state, face, random), itemFluid);
    }

    @Override
    protected List<BakedQuad> quads(
            @Nullable BlockState state,
            @Nullable Direction face,
            RandomSource random,
            ModelValues data,
            @Nullable net.minecraft.client.renderer.RenderType type) {
        Fluid fluid = data.get(FluidSpringBlockEntity.MODEL_FLUID);
        return remap(GTBakedModel.quadsOf(inner, state, face, random, data, type), fluid == null ? itemFluid : fluid);
    }

    private static List<BakedQuad> remap(List<BakedQuad> source, Fluid fluid) {
        var texture = ClientFluidVisuals.stillTexture(fluid);
        if (texture == null) return source;
        var sprite = Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture);
        var result = new ArrayList<BakedQuad>(source.size());
        for (var quad : source) {
            if (quad.getTintIndex() != 0) {
                result.add(quad);
                continue;
            }
            int[] vertices = quad.getVertices().clone();
            FluidItemBakedModel.remapUv(vertices, quad.getSprite(), sprite);
            result.add(BakedQuadCompat.withAmbientOcclusion(
                    vertices, 0, quad.getDirection(), sprite, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }

    @Override
    protected BakedModel renderTypeDelegate(BlockState state, ModelValues data) {
        return inner;
    }

    @Override
    public List<net.minecraft.client.renderer.RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return inner.getRenderTypes(stack, fabulous);
    }

    @Override
    public ItemOverrides getOverrides() {
        return new ItemOverrides() {

            @Override
            public BakedModel resolve(
                    BakedModel model,
                    ItemStack stack,
                    @Nullable ClientLevel level,
                    @Nullable LivingEntity entity,
                    int seed) {
                return new FluidSpringBakedModel(inner, FluidSpringClient.fluid(stack));
            }
        };
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return inner.getParticleIcon();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return inner.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return inner.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public ItemTransforms getTransforms() {
        return inner.getTransforms();
    }
}

package gregtech.bridge.client;

import gregtech.bridge.platform.ModelValues;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
*///?} else {
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
//?}
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Thin {@link IDynamicBakedModel} adapter absorbing Forge/NeoForge {@code ModelData},
 * {@code ChunkRenderTypeSet}, and {@code useAmbientOcclusion} signature differences.
 */
public abstract class GTBakedModel implements IDynamicBakedModel {

    protected abstract List<BakedQuad> quads(
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            ModelValues data,
            @Nullable RenderType renderType);

    /** Optional target model to delegate {@code getRenderTypes} directly to. */
    @Nullable
    protected BakedModel renderTypeDelegate(BlockState state, ModelValues data) {
        return null;
    }

    /** Optional explicit block render types; returning {@code null} uses the loader default. */
    @Nullable
    protected List<RenderType> renderTypes(BlockState state, RandomSource random, ModelValues data) {
        return null;
    }

    /** Particle icon with model data; defaults to {@link #getParticleIcon()}. */
    protected TextureAtlasSprite particleIcon(ModelValues data) {
        return getParticleIcon();
    }

    /** Optional ambient-occlusion override ({@code null} preserves loader default). */
    @Nullable
    protected Boolean ambientOcclusionOverride(BlockState state, ModelValues data, RenderType renderType) {
        return null;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            @NotNull RandomSource random,
            @NotNull ModelData extraData,
            @Nullable RenderType renderType) {
        return quads(state, side, random, ModelValues.fromRaw(extraData), renderType);
    }

    @Override
    public @NotNull ChunkRenderTypeSet getRenderTypes(
            @NotNull BlockState state, @NotNull RandomSource random, @NotNull ModelData data) {
        ModelValues values = ModelValues.fromRaw(data);
        BakedModel delegate = renderTypeDelegate(state, values);
        if (delegate != null) {
            return delegate.getRenderTypes(state, random, data);
        }
        List<RenderType> types = renderTypes(state, random, values);
        return types != null ? ChunkRenderTypeSet.of(types) : IDynamicBakedModel.super.getRenderTypes(state, random, data);
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon(@NotNull ModelData data) {
        return particleIcon(ModelValues.fromRaw(data));
    }

//? if >=1.21.1 {
    /*@Override
    public net.neoforged.neoforge.common.util.TriState useAmbientOcclusion(
            BlockState state, ModelData data, RenderType renderType) {
        Boolean override = ambientOcclusionOverride(state, ModelValues.fromRaw(data), renderType);
        if (override == null) {
            return IDynamicBakedModel.super.useAmbientOcclusion(state, data, renderType);
        }
        return override
                ? net.neoforged.neoforge.common.util.TriState.TRUE
                : net.neoforged.neoforge.common.util.TriState.FALSE;
    }
*///?} else {
    @Override
    public boolean useAmbientOcclusion(BlockState state, RenderType renderType) {
        Boolean override = ambientOcclusionOverride(state, ModelValues.EMPTY, renderType);
        return override != null ? override : IDynamicBakedModel.super.useAmbientOcclusion(state, renderType);
    }
//?}

    public static List<BakedQuad> quadsOf(
            BakedModel model,
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            ModelValues data,
            @Nullable RenderType renderType) {
        return model.getQuads(state, side, random, (ModelData) data.raw(), renderType);
    }

    public static List<BakedQuad> quadsOf(
            BakedModel model,
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            @Nullable RenderType renderType) {
        return model.getQuads(state, side, random, ModelData.EMPTY, renderType);
    }

    public static TextureAtlasSprite particleIcon(BakedModel model) {
        return model.getParticleIcon(ModelData.EMPTY);
    }

    public static TextureAtlasSprite particleIcon(BakedModel model, ModelValues data) {
        return model.getParticleIcon((ModelData) data.raw());
    }

    public static List<RenderType> renderTypesOf(
            BakedModel model, BlockState state, RandomSource random, ModelValues data) {
        return model.getRenderTypes(state, random, (ModelData) data.raw()).asList();
    }

    public static boolean hasRenderType(
            BakedModel model, BlockState state, RandomSource random, ModelValues data, RenderType renderType) {
        return model.getRenderTypes(state, random, (ModelData) data.raw()).contains(renderType);
    }
}

package gregtech.bridge.client;

import gregtech.bridge.platform.ModelValues;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
*///?} else {
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
//?}
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Thin {@link BakedModelWrapper} adapter absorbing Forge/NeoForge {@code ModelData} and
 * {@code ChunkRenderTypeSet} types for delegating/wrapping baked models.
 */
public abstract class GTBakedModelWrapper<T extends BakedModel> extends BakedModelWrapper<T> {

    protected GTBakedModelWrapper(T originalModel) {
        super(originalModel);
    }

    /** Model to delegate quads, render types, particles, and model data to; defaults to {@code originalModel}. */
    protected BakedModel delegate(ModelValues data) {
        return originalModel;
    }

    protected List<BakedQuad> quads(
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            ModelValues data,
            @Nullable RenderType renderType) {
        return GTBakedModel.quadsOf(delegate(data), state, side, random, data, renderType);
    }

    /** Optional explicit block render types; returning {@code null} delegates to {@link #delegate(ModelValues)}. */
    @Nullable
    protected List<RenderType> renderTypes(BlockState state, RandomSource random, ModelValues data) {
        return null;
    }

    protected TextureAtlasSprite particleIcon(ModelValues data) {
        return GTBakedModel.particleIcon(delegate(data), data);
    }

    protected ModelValues modelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelValues data) {
        return ModelValues.fromRaw(delegate(data).getModelData(level, pos, state, (ModelData) data.raw()));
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
        List<RenderType> custom = renderTypes(state, random, values);
        if (custom != null) {
            return ChunkRenderTypeSet.of(custom);
        }
        return delegate(values).getRenderTypes(state, random, data);
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon(@NotNull ModelData data) {
        return particleIcon(ModelValues.fromRaw(data));
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData data) {
        return (ModelData) modelData(level, pos, state, ModelValues.fromRaw(data)).raw();
    }
}

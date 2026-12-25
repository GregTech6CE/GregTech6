package gregtech.client;

import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.platform.ModelValues;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Picks GT6 hopper geometry by {@code DirectionalBlock.FACING} so only the nozzle rotates. */
public final class HopperBakedModel extends GTBakedModel {
    private final Map<Direction, BakedModel> byFacing;
    private final BakedModel itemModel;

    public HopperBakedModel(Map<Direction, BakedModel> byFacing, BakedModel itemModel) {
        this.byFacing = new EnumMap<>(byFacing);
        this.itemModel = itemModel;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction direction, RandomSource random) {
        return delegate(state).getQuads(state, direction, random);
    }

    @Override
    protected List<BakedQuad> quads(
            @Nullable BlockState state,
            @Nullable Direction direction,
            RandomSource random,
            ModelValues data,
            @Nullable RenderType renderType) {
        return GTBakedModel.quadsOf(delegate(state), state, direction, random, data, renderType);
    }

    @Override
    protected BakedModel renderTypeDelegate(BlockState state, ModelValues data) {
        return delegate(state);
    }

    private BakedModel delegate(@Nullable BlockState state) {
        if (state == null || !state.hasProperty(DirectionalBlock.FACING)) {
            return itemModel;
        }
        Direction facing = state.getValue(DirectionalBlock.FACING);
        return byFacing.getOrDefault(facing, itemModel);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        for (BakedQuad quad : itemModel.getQuads(null, null, RandomSource.create(0L))) {
            String path = quad.getSprite().contents().name().getPath();
            if (!path.contains("_overlay") && !path.contains("/overlay")) {
                return quad.getSprite();
            }
        }
        return itemModel.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return BlockItemModelHelper.resolveWithFallback(itemModel.getTransforms());
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}

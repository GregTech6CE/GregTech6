package gregtech.client;

import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic world model for {@code gt6ce:creative_fluid_tank}: switches to the animated rainbow base
 * variant when {@link CreativeFluidTankBlockEntity#MODEL_FLUID} holds {@code gt6ce:rainbowsap},
 * and delegates all other fluids to the standard tinted model.
 */
public final class CreativeFluidTankBakedModel extends GTBakedModel {
    private final BakedModel normal;
    private final Supplier<BakedModel> rainbow;

    public CreativeFluidTankBakedModel(BakedModel normal, Supplier<BakedModel> rainbow) {
        this.normal = normal;
        this.rainbow = rainbow;
    }

    private BakedModel select(ModelValues data) {
        return FluidAppearance.isRainbowFluid(data.get(CreativeFluidTankBlockEntity.MODEL_FLUID))
                ? rainbow.get()
                : normal;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return normal.getQuads(state, side, random);
    }

    @Override
    protected List<BakedQuad> quads(
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            ModelValues data,
            @Nullable RenderType renderType) {
        return GTBakedModel.quadsOf(select(data), state, side, random, data, renderType);
    }

    @Override
    protected BakedModel renderTypeDelegate(BlockState state, ModelValues data) {
        return select(data);
    }

    @Override
    protected TextureAtlasSprite particleIcon(ModelValues data) {
        return GTBakedModel.particleIcon(select(data), data);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return normal.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return normal.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return normal.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return normal.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return normal.getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return normal.getOverrides();
    }
}

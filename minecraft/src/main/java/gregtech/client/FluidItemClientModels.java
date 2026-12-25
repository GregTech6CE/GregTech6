package gregtech.client;

import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.registry.GTFluidItems;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Registers the shared fluid_item model and aliases all {@link FluidDisplayItemLike} models.
 * <p>
 * Each fluid item gets a thin wrapper whose {@link ItemOverrides} returns
 * {@link FluidItemOverrideList}. That list lazily resolves the correct fluid
 * sprite at <em>render time</em> (not bake time), so the atlas is always ready.
 */
public final class FluidItemClientModels {
    private static final ResourceLocation SHARED_MODEL = Mc.gregtechId("item/fluid_item");

    private FluidItemClientModels() {}

    public static void registerSharedModels(Consumer<ResourceLocation> registrar) {
        registrar.accept(SHARED_MODEL);
    }

    public static void onModifyBakingResult(BakedModelMap models) {
        FluidItemOverrideList.clearCache();
        FluidAppearance.clearCache();
        BakedModel shared = models.find(SHARED_MODEL);
        if (shared == null) {
            return;
        }

        // Thin wrapper that delegates everything to the shared model but provides
        // FluidItemOverrideList so sprites are resolved at render time.
        BakedModel wrapper = new DelegatingModel(shared) {
            @Override
            public @NotNull ItemOverrides getOverrides() {
                return FluidItemOverrideList.INSTANCE;
            }
        };

        for (var entry : GTFluidItems.allEntries()) {
            if (!(entry.get() instanceof FluidDisplayItemLike)) {
                continue;
            }
            ResourceLocation itemId = Mc.itemId(entry.get());
            if (itemId == null) {
                continue;
            }
            models.put(itemId, "inventory", wrapper);
        }
    }

    /** Every method delegates to {@code inner}; subclasses override just what they need. */
    private static class DelegatingModel extends GTBakedModel {
        final BakedModel inner;

        DelegatingModel(BakedModel inner) {
            this.inner = inner;
        }

        @Override
        public @NotNull List<BakedQuad> getQuads(
                @Nullable BlockState state, @Nullable Direction direction, @NotNull RandomSource random) {
            return inner.getQuads(state, direction, random);
        }

        @Override
        protected List<BakedQuad> quads(
                @Nullable BlockState state,
                @Nullable Direction direction,
                RandomSource random,
                ModelValues data,
                @Nullable net.minecraft.client.renderer.RenderType renderType) {
            return GTBakedModel.quadsOf(inner, state, direction, random, data, renderType);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return inner.useAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return inner.isGui3d();
        }

        @Override
        public boolean usesBlockLight() {
            return inner.usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return inner.isCustomRenderer();
        }

        @Override
        public @NotNull TextureAtlasSprite getParticleIcon() {
            return inner.getParticleIcon();
        }

        @Override
        public @NotNull ItemOverrides getOverrides() {
            return inner.getOverrides();
        }

        @Override
        public @NotNull ItemTransforms getTransforms() {
            return inner.getTransforms();
        }

        @Override
        protected BakedModel renderTypeDelegate(BlockState state, ModelValues data) {
            return inner;
        }
    }
}

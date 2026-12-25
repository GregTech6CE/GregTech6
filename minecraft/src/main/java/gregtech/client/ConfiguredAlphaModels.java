package gregtech.client;

import gregtech.GregTechConfig.Rule;
import gregtech.bridge.client.BakedModelMap;
import gregtech.bridge.client.GTBakedModel;
import gregtech.bridge.client.GTBakedModelWrapper;
import gregtech.bridge.platform.ModelValues;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class ConfiguredAlphaModels {
    private ConfiguredAlphaModels() {}

    public static boolean enabled(String namespace) {
        return !namespace.equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                        && !namespace.equals("minecraft")
                || (namespace.equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                                ? Rule.GT_ALPHA
                                : Rule.MC_ALPHA)
                        .enabled();
    }

    public static RenderType gtTranslucent() {
        return Rule.GT_ALPHA.enabled() ? RenderType.translucent() : RenderType.cutout();
    }

    public static void models(BakedModelMap models) {
        // Keep the canonical missing sentinel unwrapped so BakedModelMap.find can reject it.
        BakedModel missing = models.missing();
        models.replaceAll((id, model) -> model == missing || enabled(id.getNamespace()) ? model : new Cutout(model));
        // Rebuild after the alpha pass so the tool renderer sees the final wrapped models.
        GTToolModelResolver.rebuild(models);
    }

    /** Keep the original model geometry and replace only its blended render pass. */
    private static final class Cutout extends GTBakedModelWrapper<BakedModel> {
        private Cutout(BakedModel original) {
            super(original);
        }

        @Override
        protected List<RenderType> renderTypes(BlockState state, RandomSource random, ModelValues data) {
            return GTBakedModel.renderTypesOf(originalModel, state, random, data).stream()
                    .map(type -> type == RenderType.translucent() ? RenderType.cutout() : type)
                    .toList();
        }

        @Override
        protected List<BakedQuad> quads(
                BlockState state, Direction side, RandomSource random, ModelValues data, RenderType type) {
            if (state != null
                    && type == RenderType.cutout()
                    && GTBakedModel.hasRenderType(originalModel, state, random, data, RenderType.translucent())) {
                var quads = new java.util.ArrayList<BakedQuad>();
                if (GTBakedModel.hasRenderType(originalModel, state, random, data, type))
                    quads.addAll(GTBakedModel.quadsOf(originalModel, state, side, random, data, type));
                quads.addAll(GTBakedModel.quadsOf(originalModel, state, side, random, data, RenderType.translucent()));
                return quads;
            }
            return GTBakedModel.quadsOf(originalModel, state, side, random, data, type);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            var atlas = net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
            return originalModel.getRenderTypes(stack, fabulous).stream()
                    .map(type -> type == RenderType.translucent()
                                    || type == RenderType.entityTranslucent(atlas)
                                    || type == RenderType.itemEntityTranslucentCull(atlas)
                            ? RenderType.entityCutout(atlas)
                            : type)
                    .toList();
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return originalModel.getRenderPasses(stack, fabulous).stream()
                    .map(model -> model == originalModel ? (BakedModel) this : new Cutout(model))
                    .toList();
        }
    }
}

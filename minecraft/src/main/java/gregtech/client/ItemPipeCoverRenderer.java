package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.bridge.client.GTBakedModel;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Flush covers on the host's block face, with separate texture layers and no protruding plate. */
public final class ItemPipeCoverRenderer implements BlockEntityRenderer<ItemPipeBlockEntity> {
    public ItemPipeCoverRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            ItemPipeBlockEntity be,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay) {
        if (!be.hasCovers()) return;
        var level = be.getLevel();
        for (Direction side : Direction.values()) {
            var cover = be.getCover(side);
            if (cover.isEmpty() || PanelCoverRenderer.renderFace(be, side, pose, buffers, packedLight)) continue;
            var model = Minecraft.getInstance().getItemRenderer().getModel(cover, level, null, 0);
            var sprite = GTBakedModel.particleIcon(model);
            int light = CoverSurfaceRenderer.light(be, side, packedLight);
            var vertices = buffers.getBuffer(RenderType.cutout());
            boolean layered = gregtech.content.cover.MachineCoverSpec.of(cover) != null;
            if (layered)
                CoverSurfaceRenderer.draw(
                        be,
                        pose,
                        vertices,
                        side,
                        ArmRenderHelper.getSprite(
                                ResourceLocation.fromNamespaceAndPath("gt6ce", "block/machines/covers/base")),
                        light,
                        0);
            CoverSurfaceRenderer.draw(be, pose, vertices, side, sprite, light, layered ? 1 : 0);
        }
    }
}

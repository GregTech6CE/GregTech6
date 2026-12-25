package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.block.misc.AutoToolBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** Renders covers attached to automatic tool housings (auto-hammer / auto-igniter). */
public final class AutoToolCoverRenderer implements BlockEntityRenderer<AutoToolBlockEntity> {
    public AutoToolCoverRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            AutoToolBlockEntity blockEntity,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        for (Direction side : Direction.values()) {
            PanelCoverRenderer.renderFace(blockEntity, side, pose, buffers, light);
        }
    }
}

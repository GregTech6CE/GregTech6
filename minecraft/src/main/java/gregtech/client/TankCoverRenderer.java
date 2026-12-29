package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.cover.PanelCoverHost;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class TankCoverRenderer<T extends BlockEntity & PanelCoverHost> implements BlockEntityRenderer<T> {
    public TankCoverRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(T tank, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (var side : net.minecraft.core.Direction.values())
            PanelCoverRenderer.renderFace(tank, side, pose, buffers, light);
        if (tank instanceof gregtech.content.logistics.LogisticsCoverHost host)
            LogisticsCoverRenderer.renderFaces(tank, host, pose, buffers, light);
    }
}

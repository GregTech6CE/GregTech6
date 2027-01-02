package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.cover.CoverPlacement;
import gregtech.engine.block.FaceGridSlab;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * GT6 block-highlight wrench grid for slab placement, burning-box facing, and pipe connections.
 */
public final class SlabPlacementOverlayRenderer {
    private static long clientTime;

    private SlabPlacementOverlayRenderer() {}

    public static void onClientTick() {
        clientTime++;
    }

    /** Cancel the vanilla block highlight for pipes when holding a wrench — our overlay wireframe pulses instead. */
    public static boolean shouldCancelBlockHighlight(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return false;
        if (!(mc.hitResult instanceof BlockHitResult hit) || !pos.equals(hit.getBlockPos())) return false;
        var spec = CoverPlacement.preview(player, hit).tool();
        return spec != null && spec.connection() != null;
    }

    public static void onRenderLevel(PoseStack poseStack, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }

        HitResult hitResult = mc.hitResult;
        if (hitResult == null || hitResult.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockHitResult target = (BlockHitResult) hitResult;
        BlockState state = mc.level.getBlockState(target.getBlockPos());
        var preview = CoverPlacement.preview(player, target);
        var held = preview.held();
        boolean holdingSlab = usesSlabGrid(held);
        boolean holdingCover = preview.coverGrid();
        var interaction = preview.tool();
        if (!holdingSlab && !holdingCover && interaction == null) return;

        BlockPos blockPos = target.getBlockPos();
        float shade = GTRenderHelper.wrenchOverlayShade(clientTime);

        poseStack.pushPose();
        poseStack.translate(
                blockPos.getX() + 0.5D - cam.x, blockPos.getY() + 0.5D - cam.y, blockPos.getZ() + 0.5D - cam.z);

        GTRenderHelper.beginWrenchOverlayLines();
        var bufferSource = mc.renderBuffers().bufferSource();
        var consumer = bufferSource.getBuffer(RenderType.lines());
        boolean cutter = holdingCover && GTToolHelper.isWireCutter(held);
        if (cutter || holdingCover && CoverPlacement.targetsAttachedCover(held)) {
            int marked = cutter
                    ? CoverPlacement.quotaFaces(mc.level, blockPos)
                    : CoverPlacement.attachedFaces(mc.level, blockPos);
            if (cutter && interaction != null) marked |= interaction.activeFaces(state);
            GTRenderHelper.drawPipeWrenchOverlay(poseStack, consumer, target.getDirection(), marked, shade);
        } else if (interaction != null && state.getBlock() instanceof gregtech.engine.tool.ToolInteractionTarget) {
            GTRenderHelper.drawPipeWrenchOverlay(
                    poseStack, consumer, target.getDirection(), interaction.activeFaces(state), shade);
        } else {
            GTRenderHelper.drawWrenchOverlay(poseStack, consumer, target.getDirection(), shade);
        }
        if (holdingCover || interaction != null)
            ToolFaceOverlay.drawSelection(poseStack, consumer, target, CoverPlacement.validSelection(player, target, preview));
        bufferSource.endBatch(RenderType.lines());
        GTRenderHelper.endWrenchOverlayLines();

        poseStack.popPose();
    }

    private static boolean usesSlabGrid(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FaceGridSlab;
    }
}

package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.cover.CoverPlacement;
import gregtech.engine.block.FaceGridSlab;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.ToolInteractions;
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
        BlockState state = mc.level.getBlockState(pos);
        var spec = interaction(state, player);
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
        boolean holdingSlab = isHoldingSlab(player);
        boolean holdingCover = CoverPlacement.coverGrid(mc.level, target.getBlockPos(), player);
        var interaction = interaction(state, player);
        if (!holdingSlab && !holdingCover && interaction == null) return;

        BlockPos blockPos = target.getBlockPos();
        float shade = GTRenderHelper.wrenchOverlayShade(clientTime);

        poseStack.pushPose();
        poseStack.translate(
                blockPos.getX() + 0.5D - cam.x, blockPos.getY() + 0.5D - cam.y, blockPos.getZ() + 0.5D - cam.z);

        GTRenderHelper.beginWrenchOverlayLines();
        var bufferSource = mc.renderBuffers().bufferSource();
        var consumer = bufferSource.getBuffer(RenderType.lines());
        var held = CoverPlacement.held(player);
        boolean cutter = holdingCover && GTToolHelper.isWireCutter(held);
        if (cutter || holdingCover && CoverPlacement.targetsAttachedCover(held)) {
            int covers = cutter
                    ? CoverPlacement.quotaFaces(mc.level, blockPos)
                    : CoverPlacement.attachedFaces(mc.level, blockPos);
            // A cutter adjusts a bus or operates the connector on an uncovered cell of the same wire.
            boolean connector = cutter && interaction != null;
            int marked = connector ? covers | interaction.activeFaces(state) : covers;
            GTRenderHelper.drawPipeWrenchOverlay(poseStack, consumer, target.getDirection(), marked, shade);
            if (connector && !GTWrenchOverlay.connected(ToolInteractions.selectedFace(target), covers))
                ToolFaceOverlay.drawSelection(poseStack, consumer, target, interaction, state);
            else ToolFaceOverlay.drawAttachedCoverSelection(poseStack, consumer, target, covers);
        } else if (holdingSlab || holdingCover) {
            GTRenderHelper.drawWrenchOverlay(poseStack, consumer, target.getDirection(), shade);
            // A cover grid stays visible on every 3x3 cell, and each cell reports whether it would
            // really take the held cover, so a mouth ring or a seam reads as refused.
            if (holdingCover) ToolFaceOverlay.drawCoverSelection(poseStack, consumer, target, mc.level, held);
        } else {
            // Upstream draws the vanilla wrench grid with no connection markers.
            if (state.getBlock() instanceof gregtech.engine.tool.ToolInteractionTarget) {
                GTRenderHelper.drawPipeWrenchOverlay(
                        poseStack, consumer, target.getDirection(), interaction.activeFaces(state), shade);
            } else {
                GTRenderHelper.drawWrenchOverlay(poseStack, consumer, target.getDirection(), shade);
            }
            ToolFaceOverlay.drawSelection(poseStack, consumer, target, interaction, state);
        }
        bufferSource.endBatch(RenderType.lines());
        GTRenderHelper.endWrenchOverlayLines();

        poseStack.popPose();
    }

    private static boolean isHoldingSlab(Player player) {
        return usesSlabGrid(player.getMainHandItem())
                || (player.getMainHandItem().isEmpty() && usesSlabGrid(player.getOffhandItem()));
    }

    private static boolean usesSlabGrid(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FaceGridSlab;
    }

    private static gregtech.engine.tool.ToolInteractionSpec interaction(BlockState state, Player player) {
        var main = gregtech.engine.tool.ToolInteractions.preview(state, player.getMainHandItem());
        if (main != null || !player.getMainHandItem().isEmpty()) return main;
        var offhand = gregtech.engine.tool.ToolInteractions.preview(state, player.getOffhandItem());
        // Empty-hand machine interaction can open a GUI before the offhand is tried.
        return offhand != null && offhand.connection() != null ? offhand : null;
    }
}

package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.api.material.*;
import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.content.block.tool.ProcessingToolBlock;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;

/** Shared dynamic contents for GT6's open manual processing vessels. */
public final class ProcessingToolRenderer implements BlockEntityRenderer<ProcessingToolBlockEntity> {

    public ProcessingToolRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            ProcessingToolBlockEntity tool,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        String id = ((ProcessingToolBlock) tool.getBlockState().getBlock()).toolId();
        boolean juicer = id.equals("juicer");
        boolean table = id.contains("_table");
        boolean bowl = id.startsWith("mixing_bowl");
        boolean bath = id.startsWith("bathing_pot");
        float topY = bowl || bath ? (table ? 15 / 16f : 7 / 16f) : table ? .875f : .375f;
        var fluid = tool.displayFluid();
        if (!fluid.isEmpty()) {
            var texture = ClientFluidVisuals.stillTexture(fluid);
            if (texture != null)
                SmeltingCrucibleRenderer.drawFluidTop(
                        pose,
                        buffers,
                        texture,
                        ClientFluidVisuals.tintColor(fluid),
                        juicer ? .13f : topY,
                        juicer ? .25f : .125f,
                        juicer ? .25f : .125f,
                        juicer ? .75f : .875f,
                        juicer ? .75f : .875f,
                        light);
            return;
        }
        var stack = tool.displayItem();
        if (stack.isEmpty()) return;
        if (bowl || bath) {
            // MultiTileEntityMixingBowl and MultiTileEntityBathingPot show a
            // material dust top face (gray MT.NULL blockDust when the item has no material),
            // never the ingredient's item model.
            var material = gregtech.engine.material.ItemMaterialRegistry.get(stack)
                    .map(gregtech.engine.material.ItemComposition::material)
                    .orElse(gregtech.api.material.MaterialSentinels.INVALID)
                    .resolve();
            var set = material.isValid()
                    ? MaterialIcons.resolveTextureSet(material)
                    : gregtech.api.material.MaterialTextureSet.METALLIC;
            var texture = CrucibleContentIcons.blockIcon(set, "blockdust");
            int tint = material.isValid() ? material.getColor() | 0xFF000000 : 0xFF808080;
            SmeltingCrucibleRenderer.drawTop(pose, buffers, texture, tint, topY, .125f, .125f, .875f, .875f, light);
            return;
        }
        pose.pushPose();
        pose.translate(.5, table ? .7 : .2, .5);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
        pose.scale(.45f, .45f, .45f);
        net.minecraft.client.Minecraft.getInstance()
                .getItemRenderer()
                .renderStatic(
                        stack,
                        net.minecraft.world.item.ItemDisplayContext.FIXED,
                        light,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                        pose,
                        buffers,
                        tool.getLevel(),
                        0);
        pose.popPose();
    }
}

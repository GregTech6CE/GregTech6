package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import gregtech.bridge.client.VertexCompat;
import gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** GT6 main-barometer pressure dial, drawn outside the controller's facing wall. */
public final class OriginalLargeBoilerBarometerRenderer
        implements BlockEntityRenderer<OriginalLargeBoilerControllerBlockEntity> {
    private static final ResourceLocation BASE =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "block/machines/barometer/base");
    private static final ResourceLocation[] SCALE = new ResourceLocation[32];

    static {
        for (int i = 0; i < SCALE.length; i++)
            SCALE[i] = ResourceLocation.fromNamespaceAndPath(
                    "gt6ce", "block/machines/barometer/" + String.format(java.util.Locale.ROOT, "%02d", i));
    }

    public OriginalLargeBoilerBarometerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            OriginalLargeBoilerControllerBlockEntity boiler,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay) {
        Direction facing = boiler.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        var level = boiler.getLevel();
        var lightPos = boiler.getBlockPos().relative(facing);
        if (level != null && level.hasChunkAt(lightPos)) packedLight = LevelRenderer.getLightColor(level, lightPos);
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite base = atlas.apply(BASE);
        TextureAtlasSprite needle = atlas.apply(SCALE[boiler.barometerValue()]);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        pose.pushPose();
        pose.translate(.5, .5, .5);
        switch (facing) {
            case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            default -> {}
        }
        pose.translate(-.5, -.5, -.5);
        PoseStack.Pose last = pose.last();
        draw(last, consumer, base, -.005f, 1f, 1f, 1f, packedLight, packedOverlay);
        draw(
                last,
                consumer,
                needle,
                -.006f,
                BoilerBarometerRenderer.NEEDLE_R,
                BoilerBarometerRenderer.NEEDLE_G,
                BoilerBarometerRenderer.NEEDLE_B,
                packedLight,
                packedOverlay);
        pose.popPose();
    }

    private static void draw(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            TextureAtlasSprite sprite,
            float z,
            float r,
            float g,
            float b,
            int light,
            int overlay) {
        float low = 0f, high = 1f;
        VertexCompat.vertex(
                consumer, pose, high, low, z, r, g, b, 1f, sprite.getU0(), sprite.getV1(), overlay, light, 0, 0, -1);
        VertexCompat.vertex(
                consumer, pose, low, low, z, r, g, b, 1f, sprite.getU1(), sprite.getV1(), overlay, light, 0, 0, -1);
        VertexCompat.vertex(
                consumer, pose, low, high, z, r, g, b, 1f, sprite.getU1(), sprite.getV0(), overlay, light, 0, 0, -1);
        VertexCompat.vertex(
                consumer, pose, high, high, z, r, g, b, 1f, sprite.getU0(), sprite.getV0(), overlay, light, 0, 0, -1);
    }
}

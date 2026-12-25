package gregtech.bridge.client;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;

/**
 * Shared vertex emission, textured-quad draw, and {@link ModelPart} tint facade across 1.20.1 / 1.21.1.
 *
 * <p>Absorbs {@code VertexConsumer} method renames ({@code vertex}/{@code color}/{@code uv}/{@code overlayCoords}
 * / {@code uv2}/{@code normal}/{@code endVertex} vs {@code addVertex}/{@code setColor}/{@code setUv}
 * / {@code setOverlay}/{@code setLight}/{@code setNormal}), {@code PoseStack.Pose} vs {@code Matrix3f} normal
 * transforms, {@code Tesselator} quad submission, and {@code ModelPart.render} color signatures.</p>
 */
public final class VertexCompat {
    private VertexCompat() {}

    /** Atlas U coordinate for a normalized {@code [0, 1]} texture coordinate (1.20.1 expects {@code [0, 16]}). */
    public static float u(TextureAtlasSprite sprite, float normalized) {
        return sprite.getU0() + (sprite.getU1() - sprite.getU0()) * normalized;
    }

    /** Atlas V coordinate for a normalized {@code [0, 1]} texture coordinate (1.20.1 expects {@code [0, 16]}). */
    public static float v(TextureAtlasSprite sprite, float normalized) {
        return sprite.getV0() + (sprite.getV1() - sprite.getV0()) * normalized;
    }

//? if >=1.21.1 {
    /*public static void vertex(VertexConsumer vc, PoseStack.Pose pose,
                              float x, float y, float z,
                              int r, int g, int b, int a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.addVertex(pose.pose(), x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    public static void vertex(VertexConsumer vc, PoseStack.Pose pose,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.addVertex(pose.pose(), x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    public static void vertex(VertexConsumer vc, Matrix4f matrix,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.addVertex(matrix, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(nx, ny, nz);
    }

    public static void vertex(VertexConsumer vc,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(nx, ny, nz);
    }

    public static void posColorNormal(VertexConsumer vc, Matrix4f matrix,
                                      float x, float y, float z,
                                      float r, float g, float b, float a,
                                      float nx, float ny, float nz) {
        vc.addVertex(matrix, x, y, z)
                .setColor(r, g, b, a)
                .setNormal(nx, ny, nz);
    }
*///?} else {
    public static void vertex(VertexConsumer vc, PoseStack.Pose pose,
                              float x, float y, float z,
                              int r, int g, int b, int a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.vertex(pose.pose(), x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(light)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }

    public static void vertex(VertexConsumer vc, PoseStack.Pose pose,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.vertex(pose.pose(), x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(light)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }

    public static void vertex(VertexConsumer vc, Matrix4f matrix,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.vertex(matrix, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(light)
                .normal(nx, ny, nz)
                .endVertex();
    }

    public static void vertex(VertexConsumer vc,
                              float x, float y, float z,
                              float r, float g, float b, float a,
                              float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
        vc.vertex(x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(light)
                .normal(nx, ny, nz)
                .endVertex();
    }

    public static void posColorNormal(VertexConsumer vc, Matrix4f matrix,
                                      float x, float y, float z,
                                      float r, float g, float b, float a,
                                      float nx, float ny, float nz) {
        vc.vertex(matrix, x, y, z)
                .color(r, g, b, a)
                .normal(nx, ny, nz)
                .endVertex();
    }
//?}

    /** Draws a screen-space textured quad with the currently bound {@code POSITION_TEX} shader. */
    public static void drawTexturedQuad(Matrix4f pose,
                                        float x0, float y0, float x1, float y1,
                                        float u0, float v0, float u1, float v1) {
//? if >=1.21.1 {
        /*var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(pose, x0, y0, 0).setUv(u0, v0);
        buffer.addVertex(pose, x0, y1, 0).setUv(u0, v1);
        buffer.addVertex(pose, x1, y1, 0).setUv(u1, v1);
        buffer.addVertex(pose, x1, y0, 0).setUv(u1, v0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
*///?} else {
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(pose, x0, y0, 0).uv(u0, v0).endVertex();
        buffer.vertex(pose, x0, y1, 0).uv(u0, v1).endVertex();
        buffer.vertex(pose, x1, y1, 0).uv(u1, v1).endVertex();
        buffer.vertex(pose, x1, y0, 0).uv(u1, v0).endVertex();
        BufferUploader.drawWithShader(buffer.end());
//?}
    }

    /** Renders a {@link ModelPart} with a packed ARGB tint color across 1.20.1 / 1.21.1. */
//? if >=1.21.1 {
    /*public static void renderModelPart(ModelPart part, PoseStack pose, VertexConsumer consumer,
                                       int light, int overlay, int argb) {
        part.render(pose, consumer, light, overlay, argb);
    }
*///?} else {
    public static void renderModelPart(ModelPart part, PoseStack pose, VertexConsumer consumer,
                                       int light, int overlay, int argb) {
        part.render(pose, consumer, light, overlay,
                ((argb >> 16) & 0xFF) / 255F,
                ((argb >> 8) & 0xFF) / 255F,
                (argb & 0xFF) / 255F,
                ((argb >>> 24) & 0xFF) / 255F);
    }
//?}
}

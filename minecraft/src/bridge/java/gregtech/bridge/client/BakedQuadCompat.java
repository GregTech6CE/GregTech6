package gregtech.bridge.client;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
*///?} else {
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;
//?}
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** 1.21.1 carries ambient occlusion on the quad; 1.20.1 has no such constructor argument. */
public final class BakedQuadCompat {
    private BakedQuadCompat() {}

    /** Keeps geometry, shading and UV layout when changing an atlas sprite. */
    public static BakedQuad retexture(BakedQuad source, TextureAtlasSprite sprite, int tint) {
        if (source.getSprite() == sprite && source.getTintIndex() == tint) return source;
        int[] vertices = source.getVertices().clone();
        remapUv(vertices, source.getSprite(), sprite);
        return withAmbientOcclusion(vertices, tint, source.getDirection(), sprite, source.isShade(), source.hasAmbientOcclusion());
    }

    /** Remap UV0 from {@code from} atlas coords to {@code to} atlas coords. */
    public static void remapUv(int[] verts, TextureAtlasSprite from, TextureAtlasSprite to) {
        float u0 = from.getU0(), u1 = from.getU1(), v0 = from.getV0(), v1 = from.getV1();
        float du = u1 - u0, dv = v1 - v0;
        float tu0 = to.getU0(), tu1 = to.getU1(), tv0 = to.getV0(), tv1 = to.getV1();
        float tdu = tu1 - tu0, tdv = tv1 - tv0;

        int stride = verts.length / 4;
        for (int i = 0; i < 4; i++) {
            int base = i * stride;
            float u = Float.intBitsToFloat(verts[base + 4]);
            float v = Float.intBitsToFloat(verts[base + 5]);
            float relU = du > 0 ? (u - u0) / du : 0;
            float relV = dv > 0 ? (v - v0) / dv : 0;
            verts[base + 4] = Float.floatToRawIntBits(tu0 + relU * tdu);
            verts[base + 5] = Float.floatToRawIntBits(tv0 + relV * tdv);
        }
    }

    public static BakedQuad withAmbientOcclusion(int[] vertices, int tintIndex, Direction direction,
            TextureAtlasSprite sprite, boolean shade, boolean ambientOcclusion) {
//? if >=1.21.1 {
/*        return new BakedQuad(vertices, tintIndex, direction, sprite, shade, ambientOcclusion);
*///?} else {
        return new BakedQuad(vertices, tintIndex, direction, sprite, shade);
//?}
    }

    /**
     * Bakes a quad from four {@code {x, y, z, u16, v16}} vertices using {@link QuadBakingVertexConsumer}.
     * Coordinates {@code u16}/{@code v16} are in the standard {@code [0, 16]} pixel range.
     */
    public static BakedQuad bakeQuad(
            TextureAtlasSprite sprite, Direction face, int tintIndex, boolean shade, float[][] vertices) {
        float nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
        float u0 = sprite.getU0(), u1 = sprite.getU1();
        float v0 = sprite.getV0(), v1 = sprite.getV1();
//? if >=1.21.1 {
        /*QuadBakingVertexConsumer consumer = new QuadBakingVertexConsumer();
        consumer.setSprite(sprite);
        consumer.setDirection(face);
        consumer.setTintIndex(tintIndex);
        consumer.setShade(shade);
        for (float[] vert : vertices) {
            float u = u0 + (u1 - u0) * vert[3] / 16.0f;
            float v = v0 + (v1 - v0) * vert[4] / 16.0f;
            consumer.addVertex(vert[0], vert[1], vert[2])
                    .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                    .setUv(u, v)
                    .setLight(0)
                    .setNormal(nx, ny, nz);
        }
        return consumer.bakeQuad();
*///?} else {
        BakedQuad[] baked = new BakedQuad[1];
        QuadBakingVertexConsumer consumer = new QuadBakingVertexConsumer(q -> baked[0] = q);
        consumer.setSprite(sprite);
        consumer.setDirection(face);
        consumer.setTintIndex(tintIndex);
        consumer.setShade(shade);
        for (float[] vert : vertices) {
            float u = u0 + (u1 - u0) * vert[3] / 16.0f;
            float v = v0 + (v1 - v0) * vert[4] / 16.0f;
            consumer.vertex(vert[0], vert[1], vert[2])
                    .color(1.0f, 1.0f, 1.0f, 1.0f)
                    .uv(u, v)
                    .uv2(0)
                    .normal(nx, ny, nz)
                    .endVertex();
        }
        return baked[0];
//?}
    }

    /** Bakes a face via {@link FaceBakery}, absorbing 1.20.1's trailing {@code modelLocation} diagnostic arg. */
    public static BakedQuad bakeFace(
            FaceBakery bakery,
            Vector3f from,
            Vector3f to,
            BlockElementFace face,
            TextureAtlasSprite sprite,
            Direction side,
            ModelState modelState,
            @Nullable BlockElementRotation rotation,
            boolean shade,
            @Nullable ResourceLocation modelLocation) {
//? if >=1.21.1 {
        /*return bakery.bakeQuad(from, to, face, sprite, side, modelState, rotation, shade);
*///?} else {
        return bakery.bakeQuad(from, to, face, sprite, side, modelState, rotation, shade, modelLocation);
//?}
    }
}

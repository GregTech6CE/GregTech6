package gregtech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Shows the stored item and amount on the front face of a mass storage. */
public final class MassStorageRenderer<T extends MassStorageBlockEntity> implements BlockEntityRenderer<T> {

    /** GT6 {@code Textures.BlockIcons.DUCT_TAPE}, the overlay a taped storage carries on every face. */
    private static final ResourceLocation DUCT_TAPE =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "block/iconsets/duct_tape");

    public MassStorageRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(
            T be, float partialTick, PoseStack ps, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        // This reproduces the taped-state gate only. Original isFaceVisible also
        // excludes opaque front covers; that host check is still absent (ALIGN-138).
        if (be.isPacked()) {
            renderTape(be, ps, buffer, packedLight);
            return;
        }
        ItemStack shown = be.template();
        if (be.getLevel() == null) return;
        var state = be.getBlockState();
        Direction facing = state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.NORTH;
        int light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing));

        ps.pushPose();
        ps.translate(0.5 + facing.getStepX() * 0.502, 0.5 + facing.getStepY() * 0.502, 0.5 + facing.getStepZ() * 0.502);
        ps.mulPose(gregtech.engine.block.DisplayFaceOrientation.rotation(facing));
        ps.pushPose();
        ps.translate(0, .5 - gregtech.engine.inventory.MassStorageFace.ICON_Y / 16, .005);
        ps.scale(0.45f, 0.45f, 0.02f);
        if (!shown.isEmpty())
            Minecraft.getInstance()
                    .getItemRenderer()
                    .renderStatic(shown, ItemDisplayContext.GUI, light, packedOverlay, ps, buffer, be.getLevel(), 0);
        ps.popPose();

        int numeralColor = be instanceof gregtech.content.blockentity.inventory.LogisticsMassStorageBlockEntity
                ? 0x00FFFF
                : 0xFFFFFF;
        var digits = state.getBlock() instanceof gregtech.content.block.inventory.ItemBarrelBlock
                ? gregtech.engine.sensor.SixCellDisplay.barrel(be.stored(), be.baseCapacity())
                : gregtech.engine.sensor.SixCellDisplay.storage(
                        be.stored(),
                        be.baseCapacity(),
                        numeralColor,
                        gregtech.GregTechConfig.massStorageLeadingZeroes());
        SixCellDisplayRenderer.draw(digits, ps, buffer, light);
        ps.popPose();
    }

    /**
     * GT6 {@code MultiTileEntityMassStorageStandard.getTexture2}: while taped, every face carries
     * the duct-tape icon over the machine texture. The tape sprite is transparent outside the
     * crossed strips, so the hull stays visible through it.
     */
    private static void renderTape(MassStorageBlockEntity be, PoseStack ps, MultiBufferSource buffer, int packedLight) {
        TextureAtlasSprite tape = ArmRenderHelper.findSprite(DUCT_TAPE);
        if (tape == null) return;
        int light = be.getLevel() == null ? packedLight : LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos());
        float edge = 0.002f;
        ArmRenderHelper.drawCuboid(
                ps.last().pose(),
                buffer.getBuffer(RenderType.cutout()),
                -edge,
                -edge,
                -edge,
                1 + edge,
                1 + edge,
                1 + edge,
                1f,
                1f,
                1f,
                tape,
                light);
    }
}

package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.content.entity.MaterialArrowEntity;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** GT6 uses the ordinary arrow mesh with its own arrow texture. */
public final class MaterialArrowRenderer extends ArrowRenderer<MaterialArrowEntity> {
    private static final ResourceLocation TEXTURE = Mc.gregtechId("textures/entity/arrow.png");

    public MaterialArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(MaterialArrowEntity arrow) {
        return TEXTURE;
    }
}

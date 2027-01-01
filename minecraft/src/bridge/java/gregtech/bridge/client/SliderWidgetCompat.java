package gregtech.bridge.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Cross-version bridge for drawing the authentic vanilla Minecraft stone slider handle. */
public final class SliderWidgetCompat {
    //? if >=1.21.1 {
    /*private static final ResourceLocation HANDLE_SPRITE = ResourceLocation.withDefaultNamespace("widget/slider_handle");
    private static final ResourceLocation HANDLE_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/slider_handle_highlighted");
    *///?} else {
    private static final ResourceLocation SLIDER_TEXTURE = new ResourceLocation("minecraft", "textures/gui/slider.png");
    //?}

    private SliderWidgetCompat() {}

    public static void drawSliderHandle(
            GuiGraphics graphics, int x, int y, int width, int height, boolean highlighted) {
        //? if >=1.21.1 {
        /*graphics.blitSprite(highlighted ? HANDLE_HIGHLIGHTED_SPRITE : HANDLE_SPRITE, x, y, width, height);
        *///?} else {
        int v = highlighted ? 60 : 40;
        int leftW = width / 2;
        int rightW = width - leftW;
        int topH = height / 2;
        int botH = height - topH;
        graphics.blit(SLIDER_TEXTURE, x, y, 0, v, leftW, topH, 256, 256);
        graphics.blit(SLIDER_TEXTURE, x + leftW, y, 200 - rightW, v, rightW, topH, 256, 256);
        graphics.blit(SLIDER_TEXTURE, x, y + topH, 0, v + 20 - botH, leftW, botH, 256, 256);
        graphics.blit(SLIDER_TEXTURE, x + leftW, y + topH, 200 - rightW, v + 20 - botH, rightW, botH, 256, 256);
        //?}
    }
}

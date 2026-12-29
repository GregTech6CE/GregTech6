package gregtech.compat.emi;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Shared {@link SlotWidget} base for GT6CE EMI slots supporting optional layout-fit scaling and
 * consistent multi-option corner-badge placement.
 */
abstract class BaseEmiSlotWidget extends SlotWidget {
    private boolean fitted;
    private float scale = 1f;
    private float offsetX;
    private boolean drawing;

    protected BaseEmiSlotWidget(EmiIngredient ingredient, int x, int y) {
        super(ingredient, x, y);
    }

    /** Applies layout-fit horizontal translation and uniform scale while disabling slot background. */
    BaseEmiSlotWidget fitted(float scale, float offsetX) {
        this.fitted = true;
        this.scale = scale;
        this.offsetX = offsetX;
        drawBack(false);
        return this;
    }

    @Override
    public Bounds getBounds() {
        var raw = super.getBounds();
        if (!fitted || drawing) {
            return raw;
        }
        var scaled = EmiDynamicSupport.scaleBounds(raw.x(), raw.y(), raw.width(), raw.height(), scale, offsetX);
        return new Bounds(scaled.x(), scaled.y(), scaled.width(), scaled.height());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!fitted) {
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        graphics.pose().pushPose();
        drawing = true;
        try {
            graphics.pose().translate(offsetX, 0, 0);
            graphics.pose().scale(scale, scale, 1);
            super.render(
                    graphics,
                    EmiDynamicSupport.unscaleMouseX(mouseX, scale, offsetX),
                    EmiDynamicSupport.unscaleMouseY(mouseY, scale),
                    delta);
        } finally {
            drawing = false;
            graphics.pose().popPose();
        }
    }

    /** Renders EMI's multi-option corner badge at the canonical input/large-output offset. */
    protected final void renderMultiOptionBadge(GuiGraphics draw, EmiIngredient ingredient) {
        int offset = output ? 5 : 1;
        EmiRender.renderIngredientIcon(ingredient, draw, x + offset, y + offset);
    }
}

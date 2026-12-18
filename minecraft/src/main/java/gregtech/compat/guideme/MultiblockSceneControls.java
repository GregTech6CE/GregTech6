package gregtech.compat.guideme;

import guideme.color.ColorValue;
import guideme.color.ConstantColor;
import guideme.color.SymbolicColor;
import guideme.document.DefaultStyles;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.flow.LytFlowContent;
import guideme.document.interaction.InteractiveElement;
import guideme.layout.LayoutContext;
import guideme.render.RenderContext;
import guideme.style.ResolvedTextStyle;
import guideme.style.TextStyle;
import guideme.ui.GuideUiHost;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Compact GuideME layout controls built directly on {@link InteractiveElement} and {@link GuideUiHost#captureMouse}.
 *
 * <p>Avoids {@code LytWidget} because GuideME's {@code LytWidget} does not forward drag events or widget tooltips.</p>
 */
final class MultiblockSceneControls {
    static final int CONTROL_HEIGHT = 14;
    private static final ColorValue BG_NORMAL = new ConstantColor(0xA0262626);
    private static final ColorValue BG_HOVER = new ConstantColor(0xC83A3A3A);
    private static final ColorValue BG_ACTIVE = new ConstantColor(0xD0214B66);
    private static final ColorValue BG_DISABLED = new ConstantColor(0x701B1B1B);
    private static final ColorValue BORDER_NORMAL = new ConstantColor(0xFF5A5A5A);
    private static final ColorValue BORDER_ACTIVE = new ConstantColor(0xFF4FB3E8);
    private static final ColorValue TRACK_BG = new ConstantColor(0xB0181818);
    private static final ColorValue TRACK_FILL = new ConstantColor(0xFF3E8EB8);
    private static final ColorValue KNOB_DIM = new ConstantColor(0xFF7A7A7A);

    static final ResolvedTextStyle TEXT_NORMAL =
            TextStyle.builder().color(SymbolicColor.BODY_TEXT).build().mergeWith(DefaultStyles.BASE_STYLE);
    static final ResolvedTextStyle TEXT_ACTIVE =
            TextStyle.builder().color(ConstantColor.WHITE).build().mergeWith(DefaultStyles.BASE_STYLE);
    static final ResolvedTextStyle TEXT_DISABLED =
            TextStyle.builder().color(SymbolicColor.DARK_GRAY).build().mergeWith(DefaultStyles.BASE_STYLE);

    private MultiblockSceneControls() {}

    static int textWidth(String text) {
        return Minecraft.getInstance()
                .font
                .width(Component.literal(text).withStyle(style -> style.withFont(TEXT_NORMAL.font())));
    }

    static int maxWidth(String... samples) {
        int max = 0;
        for (String sample : samples) max = Math.max(max, textWidth(sample));
        return max;
    }

    private static void drawOutline(RenderContext context, LytRect rect, ColorValue color) {
        context.fillRect(rect.x(), rect.y(), rect.width(), 1, color);
        context.fillRect(rect.x(), rect.bottom() - 1, rect.width(), 1, color);
        context.fillRect(rect.x(), rect.y(), 1, rect.height(), color);
        context.fillRect(rect.right() - 1, rect.y(), 1, rect.height(), color);
    }

    static final class ActionButton extends LytBlock implements InteractiveElement {
        private final Supplier<String> label;
        private final BooleanSupplier enabled;
        private final BooleanSupplier active;
        private final Runnable onClick;
        private final int fixedWidth;
        private boolean hovered;

        ActionButton(
                Supplier<String> label,
                BooleanSupplier enabled,
                BooleanSupplier active,
                Runnable onClick,
                int minWidth) {
            this.label = label;
            this.enabled = enabled;
            this.active = active;
            this.onClick = onClick;
            this.fixedWidth = minWidth;
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            int width = Math.max(fixedWidth, textWidth(label.get()) + 8);
            return new LytRect(x, y, Math.min(width, Math.max(fixedWidth, availableWidth)), CONTROL_HEIGHT);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            boolean isEnabled = enabled.getAsBoolean();
            boolean isActive = active.getAsBoolean();
            ColorValue fill = !isEnabled ? BG_DISABLED : isActive ? BG_ACTIVE : hovered ? BG_HOVER : BG_NORMAL;
            ColorValue border = isEnabled && (isActive || hovered) ? BORDER_ACTIVE : BORDER_NORMAL;
            context.fillRect(bounds, fill);
            drawOutline(context, bounds, border);

            String text = label.get();
            ResolvedTextStyle style = !isEnabled ? TEXT_DISABLED : isActive ? TEXT_ACTIVE : TEXT_NORMAL;
            float tx = bounds.x() + (bounds.width() - context.getWidth(text, style)) * 0.5f;
            float ty = bounds.y() + (bounds.height() - context.font().lineHeight) * 0.5f + 0.5f;
            context.renderText(text, style, tx, ty);
        }

        @Override
        public boolean mouseClicked(GuideUiHost screen, int x, int y, int button) {
            if (button != 0 || !enabled.getAsBoolean()) return false;
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            onClick.run();
            return true;
        }

        @Override
        public void onMouseEnter(@Nullable LytFlowContent hoveredContent) {
            hovered = true;
        }

        @Override
        public void onMouseLeave() {
            hovered = false;
        }
    }

    static final class LayerSlider extends LytBlock implements InteractiveElement {
        private static final int KNOB_WIDTH = 6;
        private final int count;
        private final int trackWidth;
        private final IntSupplier currentIndex;
        private final BooleanSupplier slicing;
        private final BooleanSupplier cumulative;
        private final IntConsumer onSelect;
        private boolean hovered;
        private boolean dragging;

        LayerSlider(
                int count,
                int trackWidth,
                IntSupplier currentIndex,
                BooleanSupplier slicing,
                BooleanSupplier cumulative,
                IntConsumer onSelect) {
            this.count = Math.max(1, count);
            this.trackWidth = trackWidth;
            this.currentIndex = currentIndex;
            this.slicing = slicing;
            this.cumulative = cumulative;
            this.onSelect = onSelect;
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, Math.min(trackWidth, Math.max(24, availableWidth)), CONTROL_HEIGHT);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            int trackY = bounds.y() + (bounds.height() - 4) / 2;
            context.fillRect(bounds.x(), trackY, bounds.width(), 4, TRACK_BG);
            drawOutline(context, new LytRect(bounds.x(), trackY, bounds.width(), 4), BORDER_NORMAL);

            int idx = Mth.clamp(currentIndex.getAsInt(), 0, count - 1);
            boolean active = slicing.getAsBoolean();
            float fraction = count == 1 ? 1f : (active ? (float) idx / (count - 1) : 1f);
            int usable = Math.max(1, bounds.width() - KNOB_WIDTH);
            int knobX = bounds.x() + Math.round(fraction * usable);
            if (active && cumulative.getAsBoolean()) {
                context.fillRect(bounds.x() + 1, trackY + 1, Math.max(0, knobX - bounds.x()), 2, TRACK_FILL);
            }
            ColorValue knobColor = (dragging || hovered) ? BORDER_ACTIVE : (active ? ConstantColor.WHITE : KNOB_DIM);
            context.fillRect(knobX, bounds.y() + 2, KNOB_WIDTH, bounds.height() - 4, knobColor);
        }

        @Override
        public boolean mouseClicked(GuideUiHost screen, int x, int y, int button) {
            if (button != 0 || count <= 1) return false;
            dragging = true;
            screen.captureMouse(this);
            selectAt(x);
            return true;
        }

        @Override
        public boolean mouseMoved(GuideUiHost screen, int x, int y) {
            if (!dragging) return false;
            selectAt(x);
            return true;
        }

        @Override
        public boolean mouseReleased(GuideUiHost screen, int x, int y, int button) {
            if (!dragging) return false;
            dragging = false;
            return true;
        }

        @Override
        public void mouseCaptureLost() {
            dragging = false;
        }

        @Override
        public void onMouseEnter(@Nullable LytFlowContent hoveredContent) {
            hovered = true;
        }

        @Override
        public void onMouseLeave() {
            hovered = false;
        }

        private void selectAt(int x) {
            int usable = Math.max(1, bounds.width() - KNOB_WIDTH);
            float t = Mth.clamp((x - bounds.x() - KNOB_WIDTH * 0.5f) / usable, 0f, 1f);
            int next = Math.round(t * (count - 1));
            if (!slicing.getAsBoolean() || next != currentIndex.getAsInt()) onSelect.accept(next);
        }
    }

    static final class StatusLabel extends LytBlock {
        private final Supplier<String> text;
        private final int fixedWidth;

        StatusLabel(Supplier<String> text, int fixedWidth) {
            this.text = text;
            this.fixedWidth = fixedWidth;
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            int width = Math.max(fixedWidth, textWidth(text.get()));
            return new LytRect(x, y, Math.min(width, Math.max(fixedWidth, availableWidth)), CONTROL_HEIGHT);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            String value = text.get();
            float ty = bounds.y() + (bounds.height() - context.font().lineHeight) * 0.5f + 0.5f;
            context.renderText(value, TEXT_NORMAL, bounds.x(), ty);
        }
    }
}

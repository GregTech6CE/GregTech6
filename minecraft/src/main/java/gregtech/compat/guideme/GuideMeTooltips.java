package gregtech.compat.guideme;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

/**
 * Shared GuideME tooltip width/height-budget and line-wrapping helpers for {@link AlloyListCompiler} and
 * {@link MultiblockSceneTooltip}.
 */
final class GuideMeTooltips {
    static final int MIN_TOOLTIP_WIDTH = 120;
    static final int DEFAULT_SCREEN_HEIGHT = 240;
    static final int MIN_TOOLTIP_LINES = 12;
    static final int TOOLTIP_LINE_HEIGHT = 10;
    private static final int HORIZONTAL_CURSOR_MARGIN = 24;
    private static final int VERTICAL_TOOLTIP_MARGIN = 40;

    private GuideMeTooltips() {}

    /**
     * Computes a safe maximum tooltip pixel width for the active GUI screen width.
     *
     * <p>GuideME's {@code DocumentScreen#renderTooltip} places tooltips at {@code mouseX + 12} and flips to
     * {@code mouseX - 16 - width} without clamping the left edge. Reserving 24 px from half the screen width
     * (clamped to {@code [120, maxCap]}) yields 136 px at 320 px logical width, preserving at least a 4 px margin on
     * both sides even when hovering the horizontal center.</p>
     */
    static int maxTooltipWidth(int screenWidth, int maxCap) {
        int cap = Math.max(MIN_TOOLTIP_WIDTH, maxCap);
        if (screenWidth <= 0) {
            return cap;
        }
        return Mth.clamp(screenWidth / 2 - HORIZONTAL_CURSOR_MARGIN, MIN_TOOLTIP_WIDTH, cap);
    }

    /**
     * Computes a safe maximum wrapped tooltip line count for the active GUI screen height.
     *
     * <p>Reserves 40 px for cursor clearance and vanilla tooltip borders at 10 px per line (clamped to at least 12
     * lines), yielding 20 lines (200 px text height) at 240 px logical height and defaulting to 240 px when screen
     * height is unavailable.</p>
     */
    static int maxTooltipLines(int screenHeight) {
        int effectiveHeight = screenHeight > 0 ? screenHeight : DEFAULT_SCREEN_HEIGHT;
        return Math.max(MIN_TOOLTIP_LINES, (effectiveHeight - VERTICAL_TOOLTIP_MARGIN) / TOOLTIP_LINE_HEIGHT);
    }

    static int activeScreenWidth(Minecraft mc) {
        if (mc.screen != null) return mc.screen.width;
        return mc.getWindow() != null ? mc.getWindow().getGuiScaledWidth() : 0;
    }

    static int activeScreenHeight(Minecraft mc) {
        if (mc.screen != null) return mc.screen.height;
        return mc.getWindow() != null ? mc.getWindow().getGuiScaledHeight() : DEFAULT_SCREEN_HEIGHT;
    }

    /** Wraps every tooltip line to {@code maxWidth} pixels via Minecraft's {@link StringSplitter}, preserving styles. */
    static List<Component> wrapTooltipLines(List<Component> lines, StringSplitter splitter, int maxWidth) {
        int budget = Math.max(1, maxWidth);
        List<Component> wrapped = new ArrayList<>(lines.size());
        for (Component line : lines) {
            List<FormattedText> parts = splitter.splitLines(line, budget, Style.EMPTY);
            if (parts.isEmpty()) {
                wrapped.add(Component.empty());
                continue;
            }
            for (FormattedText part : parts) {
                wrapped.add(toComponent(part));
            }
        }
        return List.copyOf(wrapped);
    }

    /** Wraps tooltip lines against the active Minecraft client screen width and font splitter. */
    static List<Component> wrapForScreen(List<Component> lines, int maxCap) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return lines;
        }
        return wrapTooltipLines(lines, mc.font.getSplitter(), maxTooltipWidth(activeScreenWidth(mc), maxCap));
    }

    private static Component toComponent(FormattedText formatted) {
        MutableComponent out = Component.empty();
        formatted.visit(
                (style, text) -> {
                    if (!text.isEmpty()) {
                        out.append(Component.literal(text).withStyle(style));
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        return out;
    }
}

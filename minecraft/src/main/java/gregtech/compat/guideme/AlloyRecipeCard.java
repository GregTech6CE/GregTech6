package gregtech.compat.guideme;

import gregtech.api.material.GTMaterial;
import gregtech.content.book.AlloyGuidePlan;
import gregtech.content.book.GuideBookCatalog;
import gregtech.engine.material.MaterialPresentation;
import guideme.color.ColorValue;
import guideme.color.ConstantColor;
import guideme.color.SymbolicColor;
import guideme.document.DefaultStyles;
import guideme.document.LytRect;
import guideme.document.block.LytBlock;
import guideme.document.block.LytBox;
import guideme.document.block.LytHeading;
import guideme.document.block.LytParagraph;
import guideme.document.block.LytSlot;
import guideme.document.block.LytVBox;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.document.interaction.ItemTooltip;
import guideme.document.interaction.TextTooltip;
import guideme.layout.LayoutContext;
import guideme.render.GuiAssets;
import guideme.render.RenderContext;
import guideme.style.BorderStyle;
import guideme.style.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.joml.Vector2i;

/**
 * GuideME visual card for one grouped alloy entry: header (icon, name, melting/boiling points)
 * plus one wrapped visual equation row per merged crucible route.
 */
final class AlloyRecipeCard extends LytVBox {
    static final int SLOT_SIZE = LytSlot.OUTER_SIZE;
    private static final int ICON_SIZE = 16;
    private static final int SLOT_PADDING = 1;
    private static final int CARD_PADDING = 6;
    private static final int CARD_GAP = 4;
    private static final int CARD_MARGIN = 4;
    private static final int HEADER_H_GAP = 8;
    private static final int HEADER_V_GAP = 2;
    private static final int ROUTE_H_GAP = 6;
    private static final int ROUTE_V_GAP = 3;
    private static final int ICON_TEXT_GAP = 3;
    private static final int OPERATOR_GAP = 4;
    private static final int ARROW_GAP = 4;
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_HEIGHT = 17;
    private static final long CYCLE_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(2000L);

    private static final ColorValue HEADER_DIVIDER_COLOR = new ConstantColor(0x66888888, 0x66888888);
    private static final ColorValue ROUTE_DIVIDER_COLOR = new ConstantColor(0x38888888, 0x38888888);
    private static final ColorValue HIGH_TEMP_COLOR = new ConstantColor(0xFFFFAA00, 0xFFFFAA00);

    private static final TextStyle TITLE_STYLE =
            DefaultStyles.HEADING3.toBuilder().color(SymbolicColor.WHITE).build();
    private static final TextStyle META_STYLE =
            DefaultStyles.BODY_TEXT.toBuilder().color(SymbolicColor.GRAY).build();
    private static final TextStyle HIGH_TEMP_STYLE =
            DefaultStyles.BODY_TEXT.toBuilder().color(HIGH_TEMP_COLOR).build();
    private static final TextStyle OUTPUT_STYLE =
            DefaultStyles.BODY_TEXT.toBuilder().color(SymbolicColor.WHITE).build();

    sealed interface MaterialVisual permits ItemVisual, FluidVisual, ColorVisual {
        void renderIcon(RenderContext context, int x, int y);
    }

    record ItemVisual(ItemStack stack) implements MaterialVisual {
        ItemVisual {
            // Keep count at 1 so vanilla renderItemDecorations never double-draws the slot count badge.
            if (stack.getCount() != 1) {
                stack = stack.copyWithCount(1);
            }
        }

        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.renderItem(stack, x, y, 1, ICON_SIZE, ICON_SIZE);
        }
    }

    record FluidVisual(Fluid fluid, GTMaterial material, boolean gas) implements MaterialVisual {
        FluidVisual {
            material = material.resolve();
        }

        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.renderFluid(fluid, x, y, 1, ICON_SIZE, ICON_SIZE);
        }
    }

    record ColorVisual(int rgb, GTMaterial material) implements MaterialVisual {
        ColorVisual {
            material = material.resolve();
        }

        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.poseStack().pushPose();
            context.poseStack().translate(0, 0, 1);
            context.fillRect(x, y, ICON_SIZE, ICON_SIZE, new ConstantColor(0xFF000000 | (rgb & 0xFFFFFF)));
            context.poseStack().popPose();
        }
    }

    private final List<AlloyGuidePlan.DisplayRoute> displayRoutes;

    AlloyRecipeCard(
            GuideBookCatalog.AlloyGroup group,
            Function<GTMaterial, MaterialVisual> visuals,
            BooleanSupplier includeFormulas,
            UnaryOperator<List<Component>> tooltipWrapper) {
        this(group, visuals, includeFormulas, tooltipWrapper, System::nanoTime);
    }

    AlloyRecipeCard(
            GuideBookCatalog.AlloyGroup group,
            Function<GTMaterial, MaterialVisual> visuals,
            BooleanSupplier includeFormulas,
            UnaryOperator<List<Component>> tooltipWrapper,
            LongSupplier nanoTime) {
        setFullWidth(true);
        setBackgroundColor(SymbolicColor.SCENE_BACKGROUND);
        setBorder(new BorderStyle(SymbolicColor.TABLE_BORDER, 1));
        setPadding(CARD_PADDING);
        setGap(CARD_GAP);
        setMarginTop(CARD_MARGIN);
        setMarginBottom(CARD_MARGIN);

        GTMaterial alloy = group.alloy().resolve();
        MaterialVisual alloyVisual = visuals.apply(alloy);
        this.displayRoutes = AlloyGuidePlan.mergeRoutes(group.routes());

        append(buildHeader(alloy, alloyVisual, includeFormulas, tooltipWrapper, nanoTime));
        append(new HairlineDivider(HEADER_DIVIDER_COLOR));

        for (int i = 0; i < displayRoutes.size(); i++) {
            if (i > 0) {
                append(new HairlineDivider(ROUTE_DIVIDER_COLOR));
            }
            AlloyGuidePlan.DisplayRoute route = displayRoutes.get(i);
            boolean showTemp = AlloyGuidePlan.shouldShowRouteTemperature(alloy, displayRoutes, route);
            append(buildRouteRow(
                    route, showTemp, alloy, alloyVisual, visuals, includeFormulas, tooltipWrapper, nanoTime));
        }
    }

    List<AlloyGuidePlan.DisplayRoute> displayRoutes() {
        return displayRoutes;
    }

    private static WrappingFlowBox buildHeader(
            GTMaterial alloy,
            MaterialVisual alloyVisual,
            BooleanSupplier includeFormulas,
            UnaryOperator<List<Component>> tooltipWrapper,
            LongSupplier nanoTime) {
        var header = new WrappingFlowBox(HEADER_H_GAP, HEADER_V_GAP);
        header.setFullWidth(true);

        var title = new LytHeading();
        title.setDepth(3);
        title.setMarginTop(0);
        title.setMarginBottom(0);
        title.setStyle(TITLE_STYLE);
        title.appendComponent(MaterialPresentation.name(alloy));
        header.append(new ParticipantChip(
                List.of(alloyVisual), List.of(alloy), 0L, title, includeFormulas, tooltipWrapper, nanoTime));

        header.append(styledParagraph(
                Component.translatable("guideme.gt6ce.alloy.melting", String.valueOf(alloy.getMeltingPoint())),
                META_STYLE));
        header.append(styledParagraph(
                Component.translatable("guideme.gt6ce.alloy.boiling", String.valueOf(alloy.getBoilingPoint())),
                META_STYLE));
        return header;
    }

    private static WrappingFlowBox buildRouteRow(
            AlloyGuidePlan.DisplayRoute route,
            boolean showTemp,
            GTMaterial alloy,
            MaterialVisual alloyVisual,
            Function<GTMaterial, MaterialVisual> visuals,
            BooleanSupplier includeFormulas,
            UnaryOperator<List<Component>> tooltipWrapper,
            LongSupplier nanoTime) {
        var row = new WrappingFlowBox(ROUTE_H_GAP, ROUTE_V_GAP);
        row.setFullWidth(true);

        List<AlloyGuidePlan.MergedPart> parts = route.parts();
        for (int i = 0; i < parts.size(); i++) {
            AlloyGuidePlan.MergedPart part = parts.get(i);
            List<MaterialVisual> partVisuals = new ArrayList<>(part.materials().size());
            for (GTMaterial material : part.materials()) {
                partVisuals.add(visuals.apply(material));
            }
            Component label = part.hasAlternatives()
                    ? alternativesLabel(part.materials())
                    : MaterialPresentation.name(part.primary());
            var chip = new ParticipantChip(
                    partVisuals,
                    part.materials(),
                    part.ratio(),
                    styledParagraph(label, DefaultStyles.BODY_TEXT),
                    includeFormulas,
                    tooltipWrapper,
                    nanoTime);
            if (i == 0) {
                row.append(chip);
            } else {
                row.append(new PrefixedBlock(styledParagraph(Component.literal("+"), META_STYLE), chip, OPERATOR_GAP));
            }
        }

        var arrow = new RecipeArrowBlock();
        var outputChip = new ParticipantChip(
                List.of(alloyVisual),
                List.of(alloy),
                route.yield(),
                styledParagraph(MaterialPresentation.name(alloy), OUTPUT_STYLE),
                includeFormulas,
                tooltipWrapper,
                nanoTime);
        row.append(new PrefixedBlock(arrow, outputChip, ARROW_GAP));

        if (showTemp) {
            boolean highTemp = route.requiredTemperature() > alloy.getMeltingPoint();
            row.append(styledParagraph(
                    Component.translatable("guideme.gt6ce.alloy.min_temp", String.valueOf(route.requiredTemperature())),
                    highTemp ? HIGH_TEMP_STYLE : META_STYLE));
        }
        return row;
    }

    private static Component alternativesLabel(List<GTMaterial> materials) {
        MutableComponent combined = Component.empty();
        for (int i = 0; i < materials.size(); i++) {
            if (i > 0) {
                combined.append(Component.literal(" / "));
            }
            combined.append(MaterialPresentation.name(materials.get(i)));
        }
        return combined;
    }

    private static LytParagraph styledParagraph(Component text, TextStyle style) {
        var paragraph = new LytParagraph();
        paragraph.setStyle(style);
        paragraph.appendComponent(text);
        return paragraph;
    }

    /**
     * Wrapping horizontal flow container delegating geometry to {@link AlloyGuidePlan#placeFlow} so wrapped lines
     * center independently instead of colliding vertically as in GuideME's {@code Layouts.horizontalLayout}.
     */
    static final class WrappingFlowBox extends LytBox {
        private final int horizontalGap;
        private final int verticalGap;

        WrappingFlowBox(int horizontalGap, int verticalGap) {
            this.horizontalGap = horizontalGap;
            this.verticalGap = verticalGap;
        }

        @Override
        protected LytRect computeBoxLayout(LayoutContext context, int x, int y, int availableWidth) {
            if (children.isEmpty()) {
                return new LytRect(x, y, 0, 0);
            }
            int maxWidth = Math.max(1, availableWidth);
            List<AlloyGuidePlan.ItemSize> sizes = new ArrayList<>(children.size());
            for (LytBlock child : children) {
                LytRect measured = child.layout(context, x, y, maxWidth);
                sizes.add(new AlloyGuidePlan.ItemSize(measured.width(), measured.height()));
            }
            AlloyGuidePlan.FlowLayout layout = AlloyGuidePlan.placeFlow(sizes, maxWidth, horizontalGap, verticalGap);
            for (int i = 0; i < children.size(); i++) {
                AlloyGuidePlan.PlacedItem placed = layout.items().get(i);
                children.get(i).setLayoutPos(new Vector2i(x + placed.x(), y + placed.y()));
            }
            return new LytRect(x, y, layout.width(), layout.height());
        }
    }

    /** Keeps a leading operator ({@code +} or recipe arrow) bound to its chip across line wraps. */
    static final class PrefixedBlock extends LytBox {
        private final LytBlock prefix;
        private final LytBlock body;
        private final int gap;

        PrefixedBlock(LytBlock prefix, LytBlock body, int gap) {
            this.prefix = prefix;
            this.body = body;
            this.gap = gap;
            append(prefix);
            append(body);
        }

        @Override
        protected LytRect computeBoxLayout(LayoutContext context, int x, int y, int availableWidth) {
            int maxWidth = Math.max(1, availableWidth);
            LytRect prefixBounds = prefix.layout(context, x, y, maxWidth);
            int bodyX = x + prefixBounds.width() + gap;
            int bodyMaxWidth = Math.max(1, maxWidth - prefixBounds.width() - gap);
            LytRect bodyBounds = body.layout(context, bodyX, y, bodyMaxWidth);
            int height = Math.max(prefixBounds.height(), bodyBounds.height());
            prefix.setLayoutPos(new Vector2i(x, y + (height - prefixBounds.height()) / 2));
            body.setLayoutPos(new Vector2i(bodyX, y + (height - bodyBounds.height()) / 2));
            return new LytRect(x, y, prefixBounds.width() + gap + bodyBounds.width(), height);
        }
    }

    /**
     * Atomic 18x18 slot icon (with optional bottom-right quantity badge and substitute cycling) + material name
     * label with unified hover tooltip over both icon and label.
     */
    static final class ParticipantChip extends LytBox implements InteractiveElement {
        private final List<GTMaterial> materials;
        private final long badgeCount;
        private final BooleanSupplier includeFormulas;
        private final UnaryOperator<List<Component>> tooltipWrapper;
        private final MaterialSlotIcon icon;
        private final LytBlock label;

        ParticipantChip(
                List<MaterialVisual> visuals,
                List<GTMaterial> materials,
                long badgeCount,
                LytBlock label,
                BooleanSupplier includeFormulas,
                UnaryOperator<List<Component>> tooltipWrapper,
                LongSupplier nanoTime) {
            this.materials = List.copyOf(materials);
            this.badgeCount = badgeCount;
            this.includeFormulas = includeFormulas;
            this.tooltipWrapper = tooltipWrapper;
            this.icon = new MaterialSlotIcon(List.copyOf(visuals), badgeCount, nanoTime);
            this.label = label;
            append(icon);
            append(label);
        }

        long badgeCount() {
            return badgeCount;
        }

        List<GTMaterial> materials() {
            return materials;
        }

        MaterialVisual activeVisual() {
            return icon.activeVisual();
        }

        @Override
        protected LytRect computeBoxLayout(LayoutContext context, int x, int y, int availableWidth) {
            int maxWidth = Math.max(1, availableWidth);
            LytRect iconBounds = icon.layout(context, x, y, SLOT_SIZE);
            int labelX = x + iconBounds.width() + ICON_TEXT_GAP;
            int labelMaxWidth = Math.max(1, maxWidth - iconBounds.width() - ICON_TEXT_GAP);
            LytRect labelBounds = label.layout(context, labelX, y, labelMaxWidth);
            int height = Math.max(iconBounds.height(), labelBounds.height());
            icon.setLayoutPos(new Vector2i(x, y + (height - iconBounds.height()) / 2));
            label.setLayoutPos(new Vector2i(labelX, y + (height - labelBounds.height()) / 2));
            return new LytRect(x, y, iconBounds.width() + ICON_TEXT_GAP + labelBounds.width(), height);
        }

        @Override
        public Optional<GuideTooltip> getTooltip(float x, float y) {
            MaterialVisual active = icon.activeVisual();
            if (active instanceof ItemVisual itemVisual) {
                return Optional.of(new ItemTooltip(itemVisual.stack()));
            }
            return resolvedTooltipLines(active).map(TextTooltip::new);
        }

        /** Builds dynamically evaluated, width-wrapped tooltip lines for the currently displayed non-item visual. */
        Optional<List<Component>> resolvedTooltipLines() {
            return resolvedTooltipLines(icon.activeVisual());
        }

        private Optional<List<Component>> resolvedTooltipLines(MaterialVisual active) {
            boolean showFormula = includeFormulas.getAsBoolean();
            if (active instanceof FluidVisual fluidVisual) {
                List<Component> raw =
                        AlloyListCompiler.fluidTooltipLines(fluidVisual.material(), fluidVisual.gas(), showFormula);
                return Optional.of(tooltipWrapper.apply(raw));
            }
            if (active instanceof ColorVisual colorVisual) {
                List<Component> raw = AlloyListCompiler.fallbackTooltipLines(colorVisual.material(), showFormula);
                return Optional.of(tooltipWrapper.apply(raw));
            }
            return Optional.empty();
        }
    }

    static final class MaterialSlotIcon extends LytBlock {
        private final List<MaterialVisual> visuals;
        private final long count;
        private final LongSupplier nanoTime;

        private MaterialSlotIcon(List<MaterialVisual> visuals, long count, LongSupplier nanoTime) {
            this.visuals = visuals;
            this.count = count;
            this.nanoTime = nanoTime;
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, SLOT_SIZE, SLOT_SIZE);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            context.fillIcon(bounds, GuiAssets.SLOT);
            int iconX = bounds.x() + SLOT_PADDING;
            int iconY = bounds.y() + SLOT_PADDING;
            activeVisual().renderIcon(context, iconX, iconY);
            if (count > 0) {
                renderCountBadge(context, iconX, iconY, count);
            }
        }

        MaterialVisual activeVisual() {
            return visuals.get(cycleIndex(nanoTime.getAsLong(), visuals.size()));
        }

        static int cycleIndex(long nanoTime, int count) {
            return count <= 1 ? 0 : Math.floorMod(Math.floorDiv(nanoTime, CYCLE_INTERVAL_NANOS), count);
        }

        private static void renderCountBadge(RenderContext context, int iconX, int iconY, long count) {
            String text = Long.toString(count);
            Font font = context.font();
            int textWidth = Math.max(1, font.width(text));
            float scale = Math.min(1f, (ICON_SIZE + 1f) / textWidth);
            GuiGraphics graphics = context.guiGraphics();
            var pose = graphics.pose();
            pose.pushPose();
            // GuideME's SimpleRenderContext#renderItem shifts z by +2 and vanilla 3D item models reach +150;
            // translating by +202 matches vanilla item-count decorations above items, fluids, and color swatches.
            pose.translate(iconX + ICON_SIZE + 1, iconY + ICON_SIZE + 1, 202f);
            pose.scale(scale, scale, 1f);
            graphics.drawString(font, text, -textWidth, -font.lineHeight, 0xFFFFFFFF, true);
            pose.popPose();
        }
    }

    private static final class RecipeArrowBlock extends LytBlock {
        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, ARROW_WIDTH, ARROW_HEIGHT);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            context.fillIcon(bounds, GuiAssets.ARROW);
        }
    }

    private static final class HairlineDivider extends LytBlock {
        private final ColorValue color;

        private HairlineDivider(ColorValue color) {
            this.color = color;
            setFullWidth(true);
        }

        @Override
        protected LytRect computeLayout(LayoutContext context, int x, int y, int availableWidth) {
            return new LytRect(x, y, Math.max(1, availableWidth), 1);
        }

        @Override
        protected void onLayoutMoved(int deltaX, int deltaY) {}

        @Override
        public void renderBatch(RenderContext context, MultiBufferSource buffers) {}

        @Override
        public void render(RenderContext context) {
            context.fillRect(bounds, color);
        }
    }
}

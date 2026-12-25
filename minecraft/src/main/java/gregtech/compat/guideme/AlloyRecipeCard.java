package gregtech.compat.guideme;

import gregtech.api.material.GTMaterial;
import gregtech.content.book.AlloyGuidePlan;
import gregtech.content.book.GuideBookCatalog;
import gregtech.engine.machine.crucible.CrucibleReactions;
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
import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.joml.Vector2i;

/**
 * GuideME visual card for one grouped alloy entry: header (icon, name, melting/boiling points, route count)
 * plus one wrapped visual equation row per registered crucible route.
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

    private static final ColorValue HEADER_DIVIDER_COLOR = new ConstantColor(0x66888888, 0x66888888);
    private static final ColorValue ROUTE_DIVIDER_COLOR = new ConstantColor(0x38888888, 0x38888888);

    private static final TextStyle TITLE_STYLE =
            DefaultStyles.HEADING3.toBuilder().color(SymbolicColor.WHITE).build();
    private static final TextStyle META_STYLE =
            DefaultStyles.BODY_TEXT.toBuilder().color(SymbolicColor.GRAY).build();
    private static final TextStyle OUTPUT_STYLE =
            DefaultStyles.BODY_TEXT.toBuilder().color(SymbolicColor.WHITE).build();

    sealed interface MaterialVisual permits ItemVisual, FluidVisual, ColorVisual {
        void renderIcon(RenderContext context, int x, int y);

        Optional<GuideTooltip> tooltip();
    }

    record ItemVisual(ItemStack stack) implements MaterialVisual {
        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.renderItem(stack, x, y, 1, ICON_SIZE, ICON_SIZE);
        }

        @Override
        public Optional<GuideTooltip> tooltip() {
            return Optional.of(new ItemTooltip(stack));
        }
    }

    record FluidVisual(Fluid fluid, List<Component> tooltipLines) implements MaterialVisual {
        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.renderFluid(fluid, x, y, 1, ICON_SIZE, ICON_SIZE);
        }

        @Override
        public Optional<GuideTooltip> tooltip() {
            return Optional.of(new TextTooltip(tooltipLines));
        }
    }

    record ColorVisual(int rgb, List<Component> tooltipLines) implements MaterialVisual {
        @Override
        public void renderIcon(RenderContext context, int x, int y) {
            context.poseStack().pushPose();
            context.poseStack().translate(0, 0, 1);
            context.fillRect(x, y, ICON_SIZE, ICON_SIZE, new ConstantColor(0xFF000000 | (rgb & 0xFFFFFF)));
            context.poseStack().popPose();
        }

        @Override
        public Optional<GuideTooltip> tooltip() {
            return Optional.of(new TextTooltip(tooltipLines));
        }
    }

    AlloyRecipeCard(GuideBookCatalog.AlloyGroup group, Function<GTMaterial, MaterialVisual> visuals) {
        setFullWidth(true);
        setBackgroundColor(SymbolicColor.SCENE_BACKGROUND);
        setBorder(new BorderStyle(SymbolicColor.TABLE_BORDER, 1));
        setPadding(CARD_PADDING);
        setGap(CARD_GAP);
        setMarginTop(CARD_MARGIN);
        setMarginBottom(CARD_MARGIN);

        GTMaterial alloy = group.alloy();
        MaterialVisual alloyVisual = visuals.apply(alloy);
        append(buildHeader(alloy, alloyVisual, group.routes().size()));
        append(new HairlineDivider(HEADER_DIVIDER_COLOR));

        List<CrucibleReactions.Reaction> routes = group.routes();
        for (int i = 0; i < routes.size(); i++) {
            if (i > 0) {
                append(new HairlineDivider(ROUTE_DIVIDER_COLOR));
            }
            append(buildRouteRow(routes.get(i), alloy, alloyVisual, visuals));
        }
    }

    private static WrappingFlowBox buildHeader(GTMaterial alloy, MaterialVisual alloyVisual, int routeCount) {
        var header = new WrappingFlowBox(HEADER_H_GAP, HEADER_V_GAP);
        header.setFullWidth(true);

        var title = new LytHeading();
        title.setDepth(3);
        title.setMarginTop(0);
        title.setMarginBottom(0);
        title.setStyle(TITLE_STYLE);
        title.appendComponent(MaterialPresentation.name(alloy));
        header.append(new ParticipantChip(alloyVisual, title));

        header.append(styledParagraph(
                Component.translatable("guideme.gt6ce.alloy.melting", String.valueOf(alloy.getMeltingPoint())),
                META_STYLE));
        header.append(styledParagraph(
                Component.translatable("guideme.gt6ce.alloy.boiling", String.valueOf(alloy.getBoilingPoint())),
                META_STYLE));
        if (routeCount > 1) {
            header.append(styledParagraph(
                    Component.translatable("guideme.gt6ce.alloy.route_count", String.valueOf(routeCount)), META_STYLE));
        }
        return header;
    }

    private static WrappingFlowBox buildRouteRow(
            CrucibleReactions.Reaction reaction,
            GTMaterial alloy,
            MaterialVisual alloyVisual,
            Function<GTMaterial, MaterialVisual> visuals) {
        var row = new WrappingFlowBox(ROUTE_H_GAP, ROUTE_V_GAP);
        row.setFullWidth(true);

        List<CrucibleReactions.Part> parts = reaction.parts();
        for (int i = 0; i < parts.size(); i++) {
            CrucibleReactions.Part part = parts.get(i);
            MaterialVisual partVisual = visuals.apply(part.material());
            var chip = new ParticipantChip(
                    partVisual,
                    styledParagraph(amountComponent(part.ratio(), part.material()), DefaultStyles.BODY_TEXT));
            if (i == 0) {
                row.append(chip);
            } else {
                row.append(new PrefixedBlock(styledParagraph(Component.literal("+"), META_STYLE), chip, OPERATOR_GAP));
            }
        }

        var arrow = new RecipeArrowBlock();
        var outputChip = new ParticipantChip(
                alloyVisual, styledParagraph(amountComponent(reaction.yield(), alloy), OUTPUT_STYLE));
        row.append(new PrefixedBlock(arrow, outputChip, ARROW_GAP));
        return row;
    }

    private static Component amountComponent(long amount, GTMaterial material) {
        return Component.translatable(
                "guideme.gt6ce.alloy.amount", Long.toString(amount), MaterialPresentation.name(material));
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

    /** Atomic 18x18 slot icon + text label with unified hover tooltip over both icon and label. */
    static final class ParticipantChip extends LytBox implements InteractiveElement {
        private final MaterialVisual visual;
        private final MaterialSlotIcon icon;
        private final LytBlock label;

        ParticipantChip(MaterialVisual visual, LytBlock label) {
            this.visual = visual;
            this.icon = new MaterialSlotIcon(visual);
            this.label = label;
            append(icon);
            append(label);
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
            return visual.tooltip();
        }
    }

    private static final class MaterialSlotIcon extends LytBlock {
        private final MaterialVisual visual;

        private MaterialSlotIcon(MaterialVisual visual) {
            this.visual = visual;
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
            visual.renderIcon(context, bounds.x() + SLOT_PADDING, bounds.y() + SLOT_PADDING);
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

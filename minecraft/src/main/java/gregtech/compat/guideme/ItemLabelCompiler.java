package gregtech.compat.guideme;

import guideme.compiler.PageCompiler;
import guideme.compiler.tags.FlowTagCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.LytRect;
import guideme.document.block.AlignItems;
import guideme.document.block.LytHBox;
import guideme.document.block.LytParagraph;
import guideme.document.flow.LytFlowInlineBlock;
import guideme.document.flow.LytFlowParent;
import guideme.document.interaction.GuideTooltip;
import guideme.document.interaction.InteractiveElement;
import guideme.document.interaction.ItemTooltip;
import guideme.layout.LayoutContext;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.scene.LytItemImage;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Compiles {@code <gt6ce:ItemLabel id="..." />} (optional {@code name="..."}) into an inline 16x16 item icon paired
 * with a localized label and {@link ItemTooltip} on hover, without requiring an {@code item_ids} target page.
 */
final class ItemLabelCompiler extends FlowTagCompiler {
    private static final int ICON_GAP = 3;

    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:ItemLabel");
    }

    @Override
    protected void compile(PageCompiler compiler, LytFlowParent parent, MdxJsxElementFields el) {
        var itemAndId = MdxAttrs.getRequiredItemStackAndId(compiler, parent, el);
        if (itemAndId == null) return;
        ItemStack stack = itemAndId.getRight();
        String customName = MdxAttrs.getString(compiler, parent, el, "name", null);
        Component label = customName != null && !customName.isBlank()
                ? Component.literal(customName.trim())
                : stack.getHoverName();
        parent.append(LytFlowInlineBlock.of(new ItemLabelRow(stack, label)));
    }

    private static final class ItemLabelRow extends LytHBox implements InteractiveElement {
        private final ItemStack stack;

        private ItemLabelRow(ItemStack stack, Component label) {
            this.stack = stack;
            setWrap(false);
            setAlignItems(AlignItems.CENTER);

            var icon = new LytItemImage();
            icon.setItem(stack);
            icon.setScale(1.0f);
            append(icon);

            // Use left margin on the label instead of box gap so Layouts.horizontalLayout deducts it from wrap width.
            var text = new LytParagraph();
            text.setMarginLeft(ICON_GAP);
            text.appendComponent(label);
            append(text);
        }

        @Override
        protected LytRect computeBoxLayout(LayoutContext context, int x, int y, int availableWidth) {
            LytRect rect = super.computeBoxLayout(context, x, y, availableWidth);
            // LineBuilder rounds float glyph widths and passes rect.width() back on its second layout pass;
            // reserve 1 px so fractional advances cannot trigger an extra wrap on the second pass.
            return rect.withWidth(Math.min(availableWidth, rect.width() + 1));
        }

        @Override
        public Optional<GuideTooltip> getTooltip(float x, float y) {
            return Optional.of(new ItemTooltip(stack));
        }
    }
}

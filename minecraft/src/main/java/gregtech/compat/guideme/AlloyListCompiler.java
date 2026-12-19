package gregtech.compat.guideme;

import gregtech.api.material.GTMaterial;
import gregtech.content.book.GuideBookCatalog;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.MaterialPresentation;
import guideme.compiler.IndexingContext;
import guideme.compiler.IndexingSink;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.document.block.LytHeading;
import guideme.document.block.LytParagraph;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import java.util.Set;
import net.minecraft.network.chat.Component;

/**
 * Renders localized live alloy crucible combinations from {@link GuideBookCatalog#alloyReactions()} for
 * {@code <gt6ce:AlloyList />}.
 */
final class AlloyListCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:AlloyList");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        for (CrucibleReactions.Reaction reaction : GuideBookCatalog.alloyReactions()) {
            GTMaterial alloy = reaction.output();
            var heading = new LytHeading();
            heading.setDepth(3);
            heading.appendComponent(MaterialPresentation.name(alloy));
            parent.append(heading);

            var paragraph = new LytParagraph();
            paragraph.appendComponent(
                    Component.translatable("guideme.gt6ce.alloy.melting", String.valueOf(alloy.getMeltingPoint())));
            paragraph.appendBreak();
            paragraph.appendComponent(
                    Component.translatable("guideme.gt6ce.alloy.boiling", String.valueOf(alloy.getBoilingPoint())));
            paragraph.appendBreak();
            paragraph.appendComponent(
                    Component.translatable("guideme.gt6ce.alloy.components", Long.toString(reaction.yield())));
            for (CrucibleReactions.Part part : reaction.parts()) {
                paragraph.appendBreak();
                paragraph.appendComponent(Component.translatable(
                        "guideme.gt6ce.alloy.part",
                        Long.toString(part.ratio()),
                        MaterialPresentation.name(part.material())));
            }
            parent.append(paragraph);
        }
    }

    @Override
    public void index(IndexingContext indexer, MdxJsxElementFields el, IndexingSink sink) {}
}

package gregtech.compat.guideme;

import gregtech.content.book.GuideBookCatalog;
import guideme.compiler.IndexingContext;
import guideme.compiler.IndexingSink;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.document.block.LytHeading;
import guideme.document.block.LytParagraph;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import java.util.List;
import java.util.Set;

/** Renders live alloy crucible combinations from {@link GuideBookCatalog#alloyEntries()} for {@code <gt6ce:AlloyList />}. */
final class AlloyListCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:AlloyList");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        appendSections(parent, GuideBookCatalog.alloyEntries());
    }

    @Override
    public void index(IndexingContext indexer, MdxJsxElementFields el, IndexingSink sink) {}

    static void appendSections(LytBlockContainer parent, List<GuideBookCatalog.SectionEntry> sections) {
        for (GuideBookCatalog.SectionEntry section : sections) {
            var heading = new LytHeading();
            heading.setDepth(3);
            heading.appendText(section.title());
            parent.append(heading);
            if (!section.lines().isEmpty()) {
                var paragraph = new LytParagraph();
                for (int i = 0; i < section.lines().size(); i++) {
                    if (i > 0) paragraph.appendBreak();
                    paragraph.appendText(section.lines().get(i));
                }
                parent.append(paragraph);
            }
        }
    }
}

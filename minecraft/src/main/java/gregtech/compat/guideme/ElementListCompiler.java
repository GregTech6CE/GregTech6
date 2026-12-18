package gregtech.compat.guideme;

import gregtech.content.book.GuideBookCatalog;
import guideme.compiler.IndexingContext;
import guideme.compiler.IndexingSink;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import java.util.Set;

/** Renders live element entries from {@link GuideBookCatalog#elementEntries()} for {@code <gt6ce:ElementList />}. */
final class ElementListCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:ElementList");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        AlloyListCompiler.appendSections(parent, GuideBookCatalog.elementEntries());
    }

    @Override
    public void index(IndexingContext indexer, MdxJsxElementFields el, IndexingSink sink) {}
}

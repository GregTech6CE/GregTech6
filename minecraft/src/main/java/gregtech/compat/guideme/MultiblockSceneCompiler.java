package gregtech.compat.guideme;

import gregtech.content.multiblock.MultiblockStagePlanner;
import gregtech.content.registry.MultiblockRegistration;
import guideme.compiler.IndexingContext;
import guideme.compiler.IndexingSink;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.libs.mdast.model.MdAstNode;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Compiles {@code <gt6ce:MultiblockScene id="..." />} into an interactive 3D multiblock viewer backed directly by
 * {@link MultiblockRegistration#declarative(Block)}.
 */
final class MultiblockSceneCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:MultiblockScene");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        var blockAndId = MdxAttrs.getRequiredBlockAndId(compiler, parent, el, "id");
        if (blockAndId == null) return;
        Block controller = blockAndId.getRight();
        var definition = MultiblockRegistration.declarative(controller);
        if (definition == null) {
            parent.appendError(compiler, "Block is not a multiblock controller: " + blockAndId.getLeft(), el);
            return;
        }

        BlockState defaultState = controller.defaultBlockState();
        Direction defaultFacing = defaultState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? defaultState.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : defaultState.hasProperty(BlockStateProperties.FACING)
                        ? defaultState.getValue(BlockStateProperties.FACING)
                        : Direction.NORTH;
        Direction facing = MdxAttrs.getEnum(compiler, parent, el, "facing", defaultFacing);
        if (facing == null) return;
        if (facing.getAxis().isVertical() && !defaultState.hasProperty(BlockStateProperties.FACING)) {
            facing = defaultFacing;
        }

        float zoom = MdxAttrs.getFloat(compiler, parent, el, "zoom", 0f);
        int height = MdxAttrs.getInt(compiler, parent, el, "height", 0);
        boolean interactive = MdxAttrs.getBoolean(compiler, parent, el, "interactive", true);
        String stagesSpec = MdxAttrs.getString(compiler, parent, el, "stages", null);

        if (stagesSpec != null && !stagesSpec.isBlank()) {
            try {
                MultiblockStagePlanner.parse(stagesSpec, List.of(), new boolean[0]);
            } catch (IllegalArgumentException e) {
                parent.appendError(compiler, "Invalid stages attribute: " + e.getMessage(), el);
                return;
            }
        }

        var pattern = definition.compile(facing);
        if (pattern == null) {
            parent.appendError(compiler, "Multiblock has no compiled pattern: " + blockAndId.getLeft(), el);
            return;
        }

        var node = new LytMultiblockScene(
                controller,
                MultiblockRegistration.structureName(controller),
                facing,
                zoom,
                height,
                interactive,
                stagesSpec,
                compiler.getExtensions(),
                pattern);
        node.setSourceNode((MdAstNode) el);
        parent.append(node);
    }

    @Override
    public void index(IndexingContext indexer, MdxJsxElementFields el, IndexingSink sink) {}
}

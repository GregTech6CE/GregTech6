package gregtech.content.block.tool;

import gregtech.bridge.block.TooltipBlock;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.cover.CoverHostBlock;
import gregtech.content.cover.CoverHostHooks;
import gregtech.content.cover.CoverHostProperties;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.tool.OriginalToolShapes;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Existing GT6 utility meshes with real manual recipe processing. */
public final class ProcessingToolBlock extends ShapedToolBlock implements EntityBlock, TooltipBlock, CoverHostBlock {

    public ProcessingToolBlock(String id, Properties properties) {
        super(id, CoverHostProperties.of(properties, isSolidTool(id)));
    }

    private static boolean isSolidTool(String id) {
        VoxelShape shape = Shapes.empty();
        for (int[] b : OriginalToolShapes.bounds(id))
            shape = Shapes.or(shape, Block.box(b[0], b[1], b[2], b[3], b[4], b[5]));
        return CoverHostProperties.isSolidShape(shape);
    }

    @Override
    public boolean coverSignalHost() {
        return false;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (CoverHostHooks.fullSelection(state, level, pos, context)) return Shapes.block();
        return CoverHostHooks.outline(level, pos, toolShape(state));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CoverHostHooks.collision(level, pos, super.getCollisionShape(state, level, pos, context));
    }

    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return CoverHostHooks.support(level, pos, super.getCollisionShape(state, level, pos, CollisionContext.empty()));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        CoverHostHooks.walk(level, pos, entity);
        super.stepOn(level, pos, state, entity);
    }

    private boolean wooden() {
        return toolId().equals("bathing_pot_wood") || toolId().equals("bathing_pot_table_wood");
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return wooden() ? 100 : super.getFlammability(state, level, pos, face);
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return wooden() ? 100 : super.getFireSpreadSpeed(state, level, pos, face);
    }

    @Override
    public int tintRgb() {
        return toolId().equals("bathing_pot") || toolId().equals("bathing_pot_table")
                ? gregtech.content.material.Materials.StainlessSteel.getColor()
                : super.tintRgb();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.PROCESSING_TOOL.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (toolId().equals("juicer")) return null;
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.PROCESSING_TOOL.get());
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var rotation = super.useBlock(state, level, pos, player, hand, hit);
        if (rotation.consumesAction()) return rotation;
        if (level.getBlockEntity(pos) instanceof ProcessingToolBlockEntity tool) {
            if (level.isClientSide) return tool.clientResult(player, hand, hit.getDirection());
            tool.interact(player, hand, hit.getDirection());
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean onDestroyedByPlayer(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            boolean willHarvest,
            net.minecraft.world.level.material.FluidState fluid) {
        return CoverHostHooks.onDestroyedByPlayer(
                level,
                pos,
                player,
                willHarvest,
                () -> super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid));
    }

    @Override
    public boolean canDropFromExplosion(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        return CoverHostHooks.canDropFromExplosion(
                state, level, pos, explosion, () -> super.canDropFromExplosion(state, level, pos, explosion));
    }

    @Override
    public void onBlockExploded(
            BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        CoverHostHooks.onBlockExploded(
                state, level, pos, explosion, () -> super.onBlockExploded(state, level, pos, explosion));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        CoverHostHooks.onRemove(
                state,
                level,
                pos,
                next,
                () -> MachineRemoval.drop(
                        state,
                        level,
                        pos,
                        next,
                        ProcessingToolBlockEntity.class,
                        () -> super.onRemove(state, level, pos, next, moving)));
    }

    @Override
    public void playerDestroy(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            @javax.annotation.Nullable BlockEntity blockEntity,
            ItemStack tool) {
        CoverHostHooks.playerDestroy(
                level,
                player,
                pos,
                blockEntity,
                () -> super.playerDestroy(level, player, pos, state, blockEntity, tool));
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return CoverHostHooks.drops(state, builder, java.util.List.of(new net.minecraft.world.item.ItemStack(this)));
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            BlockGetter context,
            java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        gregtech.client.FunctionalBlockTooltips.appendManual(toolId(), getExplosionResistance(), tooltip);
    }
}

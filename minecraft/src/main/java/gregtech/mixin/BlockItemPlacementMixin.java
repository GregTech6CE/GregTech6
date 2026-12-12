package gregtech.mixin;

import gregtech.engine.block.PlacementClickContext;
import gregtech.engine.block.PlacementSyncHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coordinates placement click-face context, client-side item {@code BlockEntityData} prediction,
 * and immediate post-placement observer sync for {@code gt6ce} blocks.
 */
@Mixin(value = BlockItem.class, priority = 500)
public abstract class BlockItemPlacementMixin {
    @Unique
    private boolean gregtech$isGtBlock() {
        return PlacementSyncHelper.isGtBlock(((BlockItem) (Object) this).getBlock());
    }

    @Inject(method = "place", at = @At("HEAD"), cancellable = true, require = 1)
    private void gregtech$wrapPlaceWithClickContext(
            BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (context == null
                || !gregtech$isGtBlock()
                || !PlacementSyncHelper.isDirectBlockItemPlace(getClass())
                || PlacementClickContext.isExecuting(this, context)) {
            return;
        }
        try (var ignored = PlacementClickContext.open(
                this, context, context.getLevel(), context.getClickedPos(), context.getClickedFace())) {
            cir.setReturnValue(((BlockItem) (Object) this).place(context));
        }
    }

    @Inject(method = "placeBlock", at = @At("HEAD"), require = 1)
    private void gregtech$updatePlacementContext(
            BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!gregtech$isGtBlock() || context == null) return;
        PlacementClickContext.updateTop(
                this,
                context.getLevel(),
                context.getClickedPos(),
                context.getClickedFace(),
                state == null ? null : state.getBlock());
    }

    @Inject(
            method =
                    "updateCustomBlockEntityTag(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("RETURN"),
            cancellable = true,
            require = 1)
    private void gregtech$predictClientBlockEntityData(
            BlockPos pos,
            Level level,
            @Nullable Player player,
            ItemStack stack,
            BlockState state,
            CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !level.isClientSide) return;
        if (PlacementSyncHelper.predictClientBlockEntityData(level, pos, player, stack, state)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V",
                            shift = At.Shift.AFTER),
            require = 1)
    private void gregtech$syncPlacedBlockEntity(
            BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!gregtech$isGtBlock() || context == null) return;
        PlacementClickContext.Entry entry = PlacementClickContext.currentFor(this, context);
        Level level = entry != null && entry.asLevel() != null ? entry.asLevel() : context.getLevel();
        BlockPos pos = entry != null && entry.pos() != null ? entry.pos() : context.getClickedPos();
        Block expectedBlock = entry != null && entry.placedBlock() != null
                ? entry.placedBlock()
                : ((BlockItem) (Object) this).getBlock();
        PlacementSyncHelper.syncPlacedBlockEntity(level, pos, expectedBlock, context.getItemInHand());
    }
}

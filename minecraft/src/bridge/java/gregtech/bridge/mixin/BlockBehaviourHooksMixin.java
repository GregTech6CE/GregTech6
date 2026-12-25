package gregtech.bridge.mixin;

import gregtech.content.block.InteractableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Root {@link BlockBehaviour} bridge mixin forwarding cross-version {@link InteractableBlock} hooks
 * without holding gameplay state.
 */
@Mixin(BlockBehaviour.class)
public abstract class BlockBehaviourHooksMixin {

//? if >=1.21.1 {
    /*@Unique
    private static net.minecraft.world.ItemInteractionResult gt6ce$toItemResult(
            InteractionResult result) {
        return switch (result) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> net.minecraft.world.ItemInteractionResult.SUCCESS;
            case CONSUME -> net.minecraft.world.ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> net.minecraft.world.ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> net.minecraft.world.ItemInteractionResult.FAIL;
            case PASS -> net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        };
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void gt6ce$useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<net.minecraft.world.ItemInteractionResult> cir) {
        if ((Object) this instanceof InteractableBlock block) {
            InteractionResult result = block.useBlock(state, level, pos, player, hand, hit);
            if (result != null) {
                cir.setReturnValue(gt6ce$toItemResult(result));
            }
        }
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void gt6ce$useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if ((Object) this instanceof InteractableBlock block) {
            InteractionResult result =
                    block.useBlock(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
            if (result != null) {
                cir.setReturnValue(result);
            }
        }
    }
*///?} else {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void gt6ce$use(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if ((Object) this instanceof InteractableBlock block) {
            InteractionResult result = block.useBlock(state, level, pos, player, hand, hit);
            if (result != null) {
                cir.setReturnValue(result);
            }
        }
    }
//?}
}

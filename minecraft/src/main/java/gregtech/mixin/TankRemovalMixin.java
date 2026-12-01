package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gregtech.content.block.machine.TankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A portable tank must settle its receiver's callback before it can be harvested or replaced. */
@Mixin(Level.class)
public abstract class TankRemovalMixin {
    @Inject(
            method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private void gregtech$keepTransferringTank(
            BlockPos pos, boolean drops, Entity breaker, int recursion, CallbackInfoReturnable<Boolean> result) {
        Level level = (Level) (Object) this;
        if (level.getBlockState(pos).getBlock() instanceof TankBlock
                && TankBlock.transferPending(level.getBlockEntity(pos))) result.setReturnValue(false);
    }

    @WrapOperation(
            method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1)
    private BlockState gregtech$keepTankDuringReplacement(
            LevelChunk chunk,
            BlockPos pos,
            BlockState replacement,
            boolean moving,
            Operation<BlockState> set,
            @Local(ordinal = 1) BlockState previous) {
        if (previous.getBlock() instanceof TankBlock
                && !replacement.is(previous.getBlock())
                && TankBlock.transferPending(chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK)))
            return null;
        return set.call(chunk, pos, replacement, moving);
    }
}

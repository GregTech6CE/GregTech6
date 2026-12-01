package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
public abstract class ChunkBlockRemovalMixin {
    @WrapOperation(
            method = "setBlockState",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/state/BlockState;onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"),
            require = 1)
    private void gregtech$ownRemovalDrops(
            BlockState oldState,
            Level level,
            BlockPos pos,
            BlockState replacement,
            boolean moving,
            Operation<Void> remove) {
        PlayerBlockHarvest.withBlockRemoval(
                (LevelChunk) (Object) this,
                level,
                pos,
                oldState,
                replacement,
                () -> remove.call(oldState, level, pos, replacement, moving));
    }
}

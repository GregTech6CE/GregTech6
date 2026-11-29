package gregtech.mixin;

import gregtech.content.cover.CoverDrops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Holds detached covers until the player break settles the host's loot. */
@Mixin(ServerPlayerGameMode.class)
public abstract class CoverCollectDropMixin {
    @Shadow
    protected ServerLevel level;

    @Shadow
    @Final
    protected ServerPlayer player;

    @Shadow
    public abstract boolean isCreative();

    @Inject(method = "destroyBlock", at = @At("HEAD"), require = 1)
    private void gregtech$beginCoverRemoval(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        CoverDrops.beginRemoval(player, isCreative() ? null : level.getBlockEntity(pos));
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"), require = 1)
    private void gregtech$endCoverRemoval(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        CoverDrops.endRemoval();
    }
}

package gregtech.mixin;

import gregtech.content.blockentity.GTBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BlockEntityLoadMixin {
    /** Vanilla's final load method applies components after the overridable loadAdditional hook. */
    @Inject(method = "loadWithComponents", at = @At("HEAD"), cancellable = true)
    private void gregtech$guardFluidTransfer(CompoundTag tag, HolderLookup.Provider lookup, CallbackInfo callback) {
        if ((Object) this instanceof GTBlockEntity machine && machine.hasPendingFluidTransfer()) callback.cancel();
    }
}

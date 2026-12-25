package gregtech.mixin;

import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.FluidAdapters;
import gregtech.engine.inventory.ItemHandlerAdapters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Decorates returned native capabilities without replacing providers or caching cover state. */
@Mixin(value = BlockCapability.class, remap = false)
public abstract class ComponentCoverCapabilitiesMixin {
    @Inject(method = "getCapability", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void gregtech$gate(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntity entity,
            Object context,
            CallbackInfoReturnable<Object> cir) {
        if (!(context instanceof Direction side) || cir.getReturnValue() == null) return;
        var owner = entity == null ? level.getBlockEntity(pos) : entity;
        if (!ComponentCoverFallback.uses(owner)) return;
        var host = (PanelCoverHost) owner;
        var result = cir.getReturnValue();
        if ((Object) this == Capabilities.ItemHandler.BLOCK) {
            cir.setReturnValue(ItemHandlerAdapters.toNative(
                    ComponentCoverAccess.items(host, side, ItemHandlerAdapters.fromNative((IItemHandler) result))));
        } else if ((Object) this == Capabilities.FluidHandler.BLOCK) {
            cir.setReturnValue(FluidAdapters.toNative(
                    ComponentCoverAccess.fluids(host, side, FluidAdapters.fromNative((IFluidHandler) result))));
        }
    }
}

package gregtech.mixin;

import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.bridge.fluid.FluidAdapters;
import gregtech.bridge.inventory.ItemHandlerAdapters;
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

/**
 * NeoForge returns the first non-null provider, which may be supplied by another mod.
 * Decorating only GT's registered provider would leave those handlers outside the cover gate.
 */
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
        if ((Object) this != Capabilities.ItemHandler.BLOCK && (Object) this != Capabilities.FluidHandler.BLOCK) return;
        if (!(entity instanceof GTBlockEntity.SidedAccess access) || !access.filtersSide(side)) return;
        var result = cir.getReturnValue();
        if ((Object) this == Capabilities.ItemHandler.BLOCK) {
            cir.setReturnValue(ItemHandlerAdapters.toNative(
                    access.filterItems(side, ItemHandlerAdapters.fromNative((IItemHandler) result))));
        } else {
            cir.setReturnValue(FluidAdapters.toNative(
                    access.filterFluids(side, FluidAdapters.fromNative((IFluidHandler) result))));
        }
    }
}

package gregtech.mixin;

import gregtech.bridge.fluid.FluidAdapters;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.PanelCoverHost;
import gregtech.platform.forge.cover.ForgeCoverCapabilityCache;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = gregtech.bridge.blockentity.GTBlockEntity.class, remap = false)
public abstract class ComponentCoverCapabilitiesMixin {
    @Unique
    private ForgeCoverCapabilityCache gregtech$coverCapabilityCache;

    @Inject(method = "getCapability", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void gregtech$gate(Capability<?> capability, Direction side, CallbackInfoReturnable<LazyOptional<?>> cir) {
        var owner = (BlockEntity) (Object) this;
        var result = cir.getReturnValue();
        if (side == null || result == null || !ComponentCoverFallback.uses(owner)) return;
        var host = (PanelCoverHost) owner;
        if (capability != ForgeCapabilities.ITEM_HANDLER && capability != ForgeCapabilities.FLUID_HANDLER) return;
        if (gregtech$coverCapabilityCache == null) gregtech$coverCapabilityCache = new ForgeCoverCapabilityCache();
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            cir.setReturnValue(gregtech$coverCapabilityCache.wrap(
                    ForgeCapabilities.ITEM_HANDLER,
                    side,
                    result.cast(),
                    raw -> ItemHandlerAdapters.toNative(
                            ComponentCoverAccess.items(host, side, ItemHandlerAdapters.fromNative(raw)))));
        } else {
            cir.setReturnValue(gregtech$coverCapabilityCache.wrap(
                    ForgeCapabilities.FLUID_HANDLER,
                    side,
                    result.cast(),
                    raw -> FluidAdapters.toNative(
                            ComponentCoverAccess.fluids(host, side, FluidAdapters.fromNative(raw)))));
        }
    }
}

package gregtech.mixin;

import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.ComponentCoverStorage;
import gregtech.content.cover.FallbackCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.engine.fluid.FluidAdapters;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.ItemHandlerAdapters;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds lazy cover storage only when an eligible GT entity lacks native cover slots. */
@Mixin(BlockEntity.class)
public abstract class ComponentCoverHostMixin implements FallbackCoverHost {
    @Unique
    private ComponentCoverStorage gregtech$components;

    @Override
    public ComponentCoverStorage gregtechComponentStorage(boolean create) {
        if (gregtech$components == null && create) gregtech$components = new ComponentCoverStorage(this);
        return gregtech$components;
    }

    @Override
    public GTItemHandler componentItems(Direction side) {
        var owner = (BlockEntity) (Object) this;
        if (!ComponentCoverFallback.uses(owner)) {
            if (owner instanceof GTItemHandler handler) return handler;
            if (owner.getLevel() == null) return null;
            return ItemHandlerAdapters.fromNative(
                    owner.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, owner.getBlockPos(), null));
        }
        return owner.getLevel() == null
                ? null
                : ItemHandlerAdapters.fromNative(owner.getLevel()
                        .getCapability(
                                Capabilities.ItemHandler.BLOCK,
                                owner.getBlockPos(),
                                owner.getBlockState(),
                                owner,
                                side));
    }

    @Override
    public GTFluidHandler componentFluids(Direction side) {
        var owner = (BlockEntity) (Object) this;
        if (!ComponentCoverFallback.uses(owner)) {
            if (owner instanceof GTFluidHandler handler) return handler;
            if (owner.getLevel() == null) return null;
            return FluidAdapters.fromNative(
                    owner.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, owner.getBlockPos(), null));
        }
        return owner.getLevel() == null
                ? null
                : FluidAdapters.fromNative(owner.getLevel()
                        .getCapability(
                                Capabilities.FluidHandler.BLOCK,
                                owner.getBlockPos(),
                                owner.getBlockState(),
                                owner,
                                side));
    }

    @Override
    public ItemStack getCover(Direction side) {
        return gregtech$components == null ? ItemStack.EMPTY : gregtech$components.get(side);
    }

    @Override
    public PanelCoverRuntime panels() {
        return gregtechComponentStorage(true).panels();
    }

    @Override
    public boolean componentTicks() {
        return ComponentCoverFallback.eligible((BlockEntity) (Object) this);
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        if (!componentTicks()) return false;
        boolean attached = gregtechComponentStorage(true).attach(side, stack);
        if (attached) ComponentCoverFallback.track((BlockEntity) (Object) this);
        return attached;
    }

    @Override
    public ItemStack removeCover(Direction side) {
        return gregtech$components == null ? ItemStack.EMPTY : gregtech$components.remove(side);
    }

    @Inject(method = "saveWithoutMetadata", at = @At("RETURN"), require = 1)
    private void gregtech$save(HolderLookup.Provider lookup, CallbackInfoReturnable<CompoundTag> cir) {
        ComponentCoverFallback.write((BlockEntity) (Object) this, cir.getReturnValue(), lookup);
    }

    // BlockEntity#loadWithComponents is final on 1.21.1 and loadStatic unconditionally delegates to it.
    @Inject(method = "loadWithComponents", at = @At("RETURN"), require = 1)
    private void gregtech$reload(CompoundTag tag, HolderLookup.Provider lookup, CallbackInfo ci) {
        ComponentCoverFallback.read((BlockEntity) (Object) this, tag, lookup);
    }

    @Inject(method = "clearRemoved", at = @At("RETURN"), require = 1)
    private void gregtech$revive(CallbackInfo ci) {
        if (gregtech$components != null && gregtech$components.hasCovers()) {
            ComponentCoverFallback.track((BlockEntity) (Object) this);
        }
    }

    @Inject(method = "setRemoved", at = @At("HEAD"), require = 1)
    private void gregtech$remove(CallbackInfo ci) {
        ComponentCoverFallback.removing((BlockEntity) (Object) this);
    }
}

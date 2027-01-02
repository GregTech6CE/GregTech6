package gregtech.content.blockentity;

import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.ComponentCoverStorage;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.FallbackCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.cover.PipeCoverHost;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** GT-owned cover lifecycle. Machines with native slots override the panel operations. */
public abstract class CoveredBlockEntity extends GTBlockEntity implements FallbackCoverHost, GTBlockEntity.SidedAccess {
    private ComponentCoverStorage components;

    protected CoveredBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * Whether this block entity supports covers at all. Subclasses inheriting {@link gregtech.content.blockentity.machine.MachineBlockEntity}
     * solely for machine runtime/ports (e.g. anvils, molds, single-block crucibles, open vessels, mini portals)
     * override this to {@code false}; they never allocate cover storage, load legacy cover NBT, or gate capabilities.
     */
    public boolean supportsCovers() {
        return true;
    }

    /** GT6 {@code allowCovers(aSide)} for host-intrinsic face rules (dynamic multiblock faces are checked by {@link gregtech.content.cover.CoverAdmission}). */
    public boolean allowCovers(Direction side) {
        return supportsCovers();
    }

    /**
     * GT6 {@code allowCover(aSide, aCover)} for additional host-intrinsic cover type restrictions.
     * {@link gregtech.content.cover.CoverAdmission#allowCover} checks host support and face rules
     * before calling this hook.
     */
    public boolean allowCover(Direction side, ItemStack stack) {
        return true;
    }

    @Nullable
    protected final Direction blockFacing(DirectionProperty property) {
        BlockState state = getBlockState();
        return state.hasProperty(property) ? state.getValue(property) : null;
    }

    @Override
    public final ComponentCoverStorage gregtechComponentStorage(boolean create) {
        if (components == null && create) components = new ComponentCoverStorage(this);
        return components;
    }

    @Override
    public ItemStack getCover(Direction side) {
        return components == null ? ItemStack.EMPTY : components.get(side);
    }

    @Override
    public PanelCoverRuntime panels() {
        return gregtechComponentStorage(true).panels();
    }

    @Override
    public boolean componentTicks() {
        return ComponentCoverFallback.eligible(this);
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        if (!componentTicks() || !gregtechComponentStorage(true).attach(side, stack)) return false;
        ComponentCoverFallback.track(this);
        return true;
    }

    @Override
    public ItemStack removeCover(Direction side) {
        return components == null ? ItemStack.EMPTY : components.remove(side);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        if (!ComponentCoverFallback.uses(this)) {
            FallbackCoverHost.super.clearCoversOnRemoval(emitDrops);
            return;
        }
        if (components != null) components.clear(emitDrops);
    }

    @Override
    public boolean isCoverShuttered(Direction side) {
        if (!ComponentCoverFallback.uses(this)) return FallbackCoverHost.super.isCoverShuttered(side);
        return components != null && components.panels().shuttered(side);
    }

    @Override
    public boolean isCoverStopped() {
        if (!ComponentCoverFallback.uses(this)) return FallbackCoverHost.super.isCoverStopped();
        return components != null && components.panels().stopped();
    }

    @Override
    public final boolean filtersSide(Direction side) {
        return ComponentCoverFallback.uses(this);
    }

    @Override
    public final GTItemHandler filterItems(Direction side, GTItemHandler source) {
        return ComponentCoverAccess.items(this, side, source);
    }

    @Override
    public final GTFluidHandler filterFluids(Direction side, GTFluidHandler source) {
        return ComponentCoverAccess.fluids(this, side, source);
    }

    @Override
    protected final void saveAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        ComponentCoverFallback.saveEntity(this, tag, lookup);
    }

    @Override
    protected final void loadAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        ComponentCoverFallback.loadEntity(this, tag, lookup);
    }

    public void refreshPortAccess() {
        invalidateBlockCapabilities();
    }

    /** Called before the block's onRemove, never for a chunk unload or a same-block state change. */
    public void beginBlockReplacement() {
        CoverDrops.clearAll(this, !CoverDrops.isDropSuppressed(this));
    }

    @Override
    protected final void removeItemAttachments(CompoundTag tag) {
        // Preserve the host's own slots and pipe state; only undo the fields added by saveAttachments.
        if (this instanceof PipeCoverHost) return;
        tag.remove("gt.cover.stopped");
        if (!tag.getBoolean("gt.component_covers")) return;
        tag.remove("gt.component_covers");
        for (var side : Direction.values()) tag.remove("gt_cover_" + side.ordinal());
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (components != null && (components.hasCovers() || ComponentCoverFallback.hasLogistics(this)))
            ComponentCoverFallback.track(this);
    }

    @Override
    public void setRemoved() {
        ComponentCoverFallback.removing(this);
        super.setRemoved();
    }
}

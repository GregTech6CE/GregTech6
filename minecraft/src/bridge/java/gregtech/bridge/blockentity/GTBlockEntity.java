package gregtech.bridge.blockentity;

import gregtech.bridge.energy.EnergyAdapters;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.bridge.fluid.FluidAdapters;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.platform.ModelValues;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.common.util.NonNullConsumer;
import net.minecraftforge.common.util.NonNullFunction;
import java.util.HashMap;
import java.util.Map;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
//?}

/**
 * Thin {@link BlockEntity} adapter that absorbs 1.20.1 / 1.21.1 serialization, update-sync,
 * model-data, and capability hosting differences without holding gameplay fields or state.
 */
public abstract class GTBlockEntity extends BlockEntity {

    protected GTBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Applied to sided item and fluid capabilities resolved through {@link GTBlockEntity}. */
    public interface SidedAccess {
        boolean filtersSide(Direction side);

        GTItemHandler filterItems(Direction side, GTItemHandler source);

        GTFluidHandler filterFluids(Direction side, GTFluidHandler source);
    }

    /** Serializes subclass state; {@code lookup} is {@code null} on 1.20.1. */
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    /** Deserializes subclass state; {@code lookup} is {@code null} on 1.20.1. */
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    /** Full saves include persistent attachments that have their own sync packets. */
    protected void saveAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    /** Called after the host has restored its own state. */
    protected void loadAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    /** Hosts with retained ports can publish both parts of a full read as one change. */
    protected void loadDataAndAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadData(tag, lookup);
        loadAttachments(tag, lookup);
    }

    /** Remove world-only attachments when the platform copies custom data to an item. */
    protected void removeItemAttachments(CompoundTag tag) {}

    /** Populates client chunk-update sync payload into {@code tag}; {@code lookup} is {@code null} on 1.20.1. */
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    /**
     * Applies client chunk-update sync payload.
     *
     * <p>By default delegates once to vanilla {@code handleUpdateTag}, which routes through
     * {@code load} (1.20.1) or {@code loadWithComponents}/{@code loadAdditional} (1.21.1) and
     * therefore invokes {@link #loadDataAndAttachments} once without double-loading.</p>
     */
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*super.handleUpdateTag(tag, lookup);
*///?} else {
        super.handleUpdateTag(tag);
//?}
    }

    /** Handles an incoming {@link ClientboundBlockEntityDataPacket}; defaults to vanilla {@code onDataPacket}. */
    protected void handleDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt,
            @Nullable HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*super.onDataPacket(net, pkt, lookup);
*///?} else {
        super.onDataPacket(net, pkt);
//?}
    }

    /** Populates loader model data for client baked models; returns {@code null} when unused. */
    @Nullable
    protected ModelValues buildModelData() {
        return null;
    }

    @Override
    public ModelData getModelData() {
        ModelValues values = buildModelData();
        return values != null ? (ModelData) values.raw() : super.getModelData();
    }

    /** Exposes an item handler for {@code side} (or unsided when {@code null}); returns {@code null} if unsupported. */
    @Nullable
    protected GTItemHandler getItemCapability(@Nullable Direction side) {
        return null;
    }

    /** Exposes a fluid handler for {@code side} (or unsided when {@code null}); returns {@code null} if unsupported. */
    @Nullable
    protected GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return null;
    }

    /** Exposes an energy storage for {@code side} (or unsided when {@code null}); returns {@code null} if unsupported. */
    @Nullable
    protected GTEnergyStorage getEnergyCapability(@Nullable Direction side) {
        return null;
    }

    /** Resolves item capability if live; returns {@code null} once removed. Used by NeoForge provider wiring. */
    @Nullable
    public final IItemHandler resolveItemCapability(@Nullable Direction side) {
        if (isRemoved()) return null;
        GTItemHandler handler = getItemCapability(side);
        if (handler == null) return null;
        if (side != null && this instanceof SidedAccess access && access.filtersSide(side)) {
            handler = access.filterItems(side, handler);
        }
        return ItemHandlerAdapters.toNative(handler);
    }

    /** Resolves version-neutral fluid capability if live; returns {@code null} once removed. */
    @Nullable
    public final GTFluidHandler resolveGTFluidCapability(@Nullable Direction side) {
        return isRemoved() ? null : getFluidCapability(side);
    }

    /** Resolves fluid capability if live; returns {@code null} once removed. Used by NeoForge provider wiring. */
    @Nullable
    public final IFluidHandler resolveFluidCapability(@Nullable Direction side) {
        if (isRemoved()) return null;
        GTFluidHandler handler = getFluidCapability(side);
        if (handler == null) return null;
        if (side != null && this instanceof SidedAccess access && access.filtersSide(side)) {
            handler = access.filterFluids(side, handler);
        }
        return FluidAdapters.toNative(handler);
    }

    /** Resolves energy capability if live; returns {@code null} once removed. Used by NeoForge provider wiring. */
    @Nullable
    public final IEnergyStorage resolveEnergyCapability(@Nullable Direction side) {
        return isRemoved() ? null : EnergyAdapters.toNative(getEnergyCapability(side));
    }

    /** Forge invalidates the provider on chunk unload but does not revive it on a same-instance load. */
    protected final void reviveBlockCapabilities() {
//? if <1.21.1 {
        if (!capabilitiesValid && !isRemoved()) reviveCaps();
//?}
    }

    /**
     * Invalidates all externally cached capabilities for this block entity without marking it removed.
     * On 1.20.1 Forge, clears and invalidates all cached {@code LazyOptional}s (lazily recreated on next query).
     * On 1.21.1 NeoForge, notifies {@link net.minecraft.world.level.Level#invalidateCapabilities(BlockPos)}.
     */
    public final void invalidateBlockCapabilities() {
//? if >=1.21.1 {
        /*invalidateCapabilities();
*///?} else {
        clearCachedCapabilities();
//?}
    }

    /**
     * Invalidates externally cached capabilities for a single face ({@code null} for unsided).
     * On 1.20.1 Forge, invalidates only the matching slot across item, fluid, and energy caches.
     * On 1.21.1 NeoForge, invalidates the block position.
     */
    public final void invalidateBlockCapability(@Nullable Direction side) {
//? if >=1.21.1 {
        /*invalidateCapabilities();
*///?} else {
        clearCachedCapability(sideSlot(side));
//?}
    }

//? if <1.21.1 {
    private static final int CAPABILITY_SLOTS = 7; // 0..5 = Direction.ordinal(), 6 = null (unsided)

    private boolean capabilitiesValid = true;
    @Nullable private CapabilityViews views;
    @Nullable private LazyOptional<IItemHandler>[] itemCaps;
    @Nullable private LazyOptional<IFluidHandler>[] fluidCaps;
    @Nullable private LazyOptional<IEnergyStorage>[] energyCaps;

    private static int sideSlot(@Nullable Direction side) {
        return side == null ? 6 : side.ordinal();
    }

    @SuppressWarnings("unchecked")
    LazyOptional<IItemHandler> cachedItemCapability(@Nullable Direction side) {
        if (!capabilitiesValid || isRemoved()) return LazyOptional.empty();
        int slot = sideSlot(side);
        if (itemCaps != null) {
            LazyOptional<IItemHandler> existing = itemCaps[slot];
            if (existing != null && existing.isPresent()) return existing;
        }
        GTItemHandler handler = getItemCapability(side);
        if (handler == null) return LazyOptional.empty();
        IItemHandler adapted = ItemHandlerAdapters.toNative(handler);
        if (itemCaps == null) itemCaps = new LazyOptional[CAPABILITY_SLOTS];
        LazyOptional<IItemHandler> created = LazyOptional.of(() -> adapted);
        itemCaps[slot] = created;
        return created;
    }

    @SuppressWarnings("unchecked")
    LazyOptional<IFluidHandler> cachedFluidCapability(@Nullable Direction side) {
        if (!capabilitiesValid || isRemoved()) return LazyOptional.empty();
        int slot = sideSlot(side);
        if (fluidCaps != null) {
            LazyOptional<IFluidHandler> existing = fluidCaps[slot];
            if (existing != null && existing.isPresent()) return existing;
        }
        GTFluidHandler handler = getFluidCapability(side);
        if (handler == null) return LazyOptional.empty();
        IFluidHandler adapted = FluidAdapters.toNative(handler);
        if (fluidCaps == null) fluidCaps = new LazyOptional[CAPABILITY_SLOTS];
        LazyOptional<IFluidHandler> created = LazyOptional.of(() -> adapted);
        fluidCaps[slot] = created;
        return created;
    }

    @SuppressWarnings("unchecked")
    LazyOptional<IEnergyStorage> cachedEnergyCapability(@Nullable Direction side) {
        if (!capabilitiesValid || isRemoved()) return LazyOptional.empty();
        int slot = sideSlot(side);
        if (energyCaps != null) {
            LazyOptional<IEnergyStorage> existing = energyCaps[slot];
            if (existing != null && existing.isPresent()) return existing;
        }
        GTEnergyStorage handler = getEnergyCapability(side);
        if (handler == null) return LazyOptional.empty();
        IEnergyStorage adapted = EnergyAdapters.toNative(handler);
        if (energyCaps == null) energyCaps = new LazyOptional[CAPABILITY_SLOTS];
        LazyOptional<IEnergyStorage> created = LazyOptional.of(() -> adapted);
        energyCaps[slot] = created;
        return created;
    }

    private void clearCachedCapabilities() {
        // Detach arrays before calling invalidate() so re-entrant listeners querying getCapability()
        // see a clean state (either empty when !capabilitiesValid, or fresh handlers when live).
        LazyOptional<?>[] oldItems = itemCaps;
        LazyOptional<?>[] oldFluids = fluidCaps;
        LazyOptional<?>[] oldEnergies = energyCaps;
        itemCaps = null;
        fluidCaps = null;
        energyCaps = null;
        invalidateSlotArray(oldItems);
        invalidateSlotArray(oldFluids);
        invalidateSlotArray(oldEnergies);
    }

    private void clearCachedCapability(int slot) {
        LazyOptional<?> oldItem = detachSlot(itemCaps, slot);
        LazyOptional<?> oldFluid = detachSlot(fluidCaps, slot);
        LazyOptional<?> oldEnergy = detachSlot(energyCaps, slot);
        if (oldItem != null) oldItem.invalidate();
        if (oldFluid != null) oldFluid.invalidate();
        if (oldEnergy != null) oldEnergy.invalidate();
    }

    @Nullable
    private static LazyOptional<?> detachSlot(@Nullable LazyOptional<?>[] slots, int slot) {
        if (slots == null) return null;
        LazyOptional<?> previous = slots[slot];
        slots[slot] = null;
        return previous;
    }

    private static void invalidateSlotArray(@Nullable LazyOptional<?>[] slots) {
        if (slots == null) return;
        for (int i = 0; i < slots.length; i++) {
            LazyOptional<?> cap = slots[i];
            if (cap != null) cap.invalidate();
        }
    }

    @Override
    public final <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        LazyOptional<T> source = lookupCapability(cap, side);
        if (side == null || (cap != ForgeCapabilities.ITEM_HANDLER && cap != ForgeCapabilities.FLUID_HANDLER)
                || !(this instanceof SidedAccess access) || !access.filtersSide(side)) return source;
        if (views == null) {
            if (!source.isPresent()) return source;
            views = new CapabilityViews();
        }
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return views.wrap(ForgeCapabilities.ITEM_HANDLER, side, source.cast(), raw ->
                    ItemHandlerAdapters.toNative(access.filterItems(side, ItemHandlerAdapters.fromNative(raw)))).cast();
        }
        return views.wrap(ForgeCapabilities.FLUID_HANDLER, side, source.cast(), raw ->
                FluidAdapters.toNative(access.filterFluids(side, FluidAdapters.fromNative(raw)))).cast();
    }

    private <T> LazyOptional<T> lookupCapability(Capability<T> cap, @Nullable Direction side) {
        if (capabilitiesValid && !isRemoved()) {
            if (cap == ForgeCapabilities.ITEM_HANDLER) {
                LazyOptional<IItemHandler> opt = cachedItemCapability(side);
                if (opt.isPresent()) return opt.cast();
            } else if (cap == ForgeCapabilities.FLUID_HANDLER) {
                LazyOptional<IFluidHandler> opt = cachedFluidCapability(side);
                if (opt.isPresent()) return opt.cast();
            } else if (cap == ForgeCapabilities.ENERGY) {
                LazyOptional<IEnergyStorage> opt = cachedEnergyCapability(side);
                if (opt.isPresent()) return opt.cast();
            }
        }
        return super.getCapability(cap, side);
    }

    // Derived views follow the lifetime of the underlying Forge LazyOptional.
    private static final class CapabilityViews {
        private record Key(Capability<?> capability, Direction side) {}

        private final Map<Key, Entry<?>> entries = new HashMap<>();

        <T> LazyOptional<T> wrap(
                Capability<T> capability, Direction side, LazyOptional<T> source, NonNullFunction<T, T> decorate) {
            Key key = new Key(capability, side);
            Entry<?> previous = entries.get(key);
            if (previous != null) {
                if (previous.source == source && source.isPresent() && previous.mapped.isPresent())
                    return previous.mapped.cast();
                entries.remove(key);
                previous.detach();
                // A callback's lookup is newer than this request's source snapshot.
                // Reuse its matching source, but never evict a different replacement
                // or return that replacement as though it came from our source.
                Entry<?> replacement = entries.get(key);
                if (replacement != null) {
                    if (replacement.source == source && source.isPresent() && replacement.mapped.isPresent())
                        return replacement.mapped.cast();
                    return LazyOptional.empty();
                }
            }
            if (!source.isPresent()) return LazyOptional.empty();
            Entry<T> entry = new Entry<>(key, source, decorate);
            entries.put(key, entry);
            source.addListener(entry.listener);
            return entry.mapped;
        }

        private final class Entry<T> {
            private final LazyOptional<T> source;
            private final LazyOptional<T> mapped;
            private final NonNullConsumer<LazyOptional<T>> listener;

            private Entry(Key key, LazyOptional<T> source, NonNullFunction<T, T> decorate) {
                this.source = source;
                mapped = source.lazyMap(decorate);
                listener = ignored -> {
                    entries.remove(key, this);
                    // Source.invalidate clears its listener set after notification. Do not
                    // remove from that set while its forEach is still in progress.
                    mapped.invalidate();
                };
            }

            private void detach() {
                // A different face may detach us reentrantly during source.invalidate().
                // That source is already invalid and is iterating its listener set.
                if (source.isPresent()) source.removeListener(listener);
                mapped.invalidate();
            }
        }
    }

    @Override
    public final void invalidateCaps() {
        capabilitiesValid = false;
        clearCachedCapabilities();
        super.invalidateCaps();
    }

    @Override
    public final void reviveCaps() {
        super.reviveCaps();
        capabilitiesValid = true;
    }
//?}

    /** Copies {@code saveWithoutMetadata} output (including {@link #saveData}) into {@code tag}. */
    protected final void writeWithoutMetadata(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.merge(NbtCompat.saveWithoutMetadata(this, lookup));
    }

    /** Update packets only need host data; attachments are synchronized separately. */
    protected final void saveEntityAdditional(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        savePlatformData(tag, lookup);
        saveData(tag, lookup);
    }

    /** Native capability and attachment payloads, without the host's world state. */
    protected final void savePlatformData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*super.saveAdditional(tag, lookup);
*///?} else {
        super.saveAdditional(tag);
//?}
    }

    /** Invokes {@code load}/{@code loadAdditional} directly without vanilla component decoding. */
    protected final void loadFromTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*loadAdditional(tag, lookup);
*///?} else {
        load(tag);
//?}
    }

//? if >=1.21.1 {
    /*@Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        removeItemAttachments(tag);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        saveEntityAdditional(tag, lookup);
        saveAttachments(tag, lookup);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        loadDataAndAttachments(tag, lookup);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        writeUpdateTag(tag, lookup);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        readUpdateTag(tag, lookup);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider lookup) {
        handleDataPacket(net, pkt, lookup);
    }
*///?} else {
    @Override
    protected void saveAdditional(CompoundTag tag) {
        saveEntityAdditional(tag, null);
        saveAttachments(tag, null);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        loadDataAndAttachments(tag, null);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        writeUpdateTag(tag, null);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        readUpdateTag(tag, null);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        handleDataPacket(net, pkt, null);
    }
//?}
}

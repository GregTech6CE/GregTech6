package gregtech.engine.capability;

import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.ItemHandlerAdapters;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Six live neighbour views; state/identity changes and loader capability invalidation both expire them. */
public final class AdjacentCapabilityCache<T> {
    private final Source<?, T> source;

    private AdjacentCapabilityCache(Source<?, T> source) {
        this.source = source;
    }

//? if >=1.21.1 {
    /*public static AdjacentCapabilityCache<GTItemHandler> items(BlockEntity owner) {
        return new AdjacentCapabilityCache<>(
                new Source<>(owner, Capabilities.ItemHandler.BLOCK, ItemHandlerAdapters::fromNative));
    }

    public static AdjacentCapabilityCache<IFluidHandler> fluids(BlockEntity owner) {
        return new AdjacentCapabilityCache<>(
                new Source<>(owner, Capabilities.FluidHandler.BLOCK, Function.<IFluidHandler>identity()));
    }
*///?} else {
    public static AdjacentCapabilityCache<GTItemHandler> items(BlockEntity owner) {
        return new AdjacentCapabilityCache<>(
                new Source<>(owner, ForgeCapabilities.ITEM_HANDLER, ItemHandlerAdapters::fromNative));
    }

    public static AdjacentCapabilityCache<IFluidHandler> fluids(BlockEntity owner) {
        return new AdjacentCapabilityCache<>(
                new Source<>(owner, ForgeCapabilities.FLUID_HANDLER, Function.<IFluidHandler>identity()));
    }
//?}

    public T get(BlockEntity neighbour, Direction receivingSide) {
        return source.get(neighbour, receivingSide);
    }

    private static final class Source<N, T> {
        private final BlockEntity owner;
        private final Function<N, T> adapter;
//? if >=1.21.1 {
        /*private final BlockCapability<N, Direction> capability;

        Source(BlockEntity owner, BlockCapability<N, Direction> capability, Function<N, T> adapter) {
            this.owner = owner;
            this.capability = capability;
            this.adapter = adapter;
        }
*///?} else {
        private final Capability<N> capability;

        Source(BlockEntity owner, Capability<N> capability, Function<N, T> adapter) {
            this.owner = owner;
            this.capability = capability;
            this.adapter = adapter;
        }
//?}

        private final java.util.List<Entry> entries = new java.util.ArrayList<>(java.util.Collections.nCopies(6, null));

        T get(BlockEntity neighbour, Direction receivingSide) {
            if (neighbour == null || neighbour.isRemoved() || owner.isRemoved() || owner.getLevel() == null) {
                return null;
            }
            int index = receivingSide.ordinal();
            Entry entry = entries.get(index);
            if (entry == null || entry.neighbour != neighbour || entry.state != neighbour.getBlockState()
                    || entry.level != owner.getLevel()) {
                entry = new Entry(neighbour, receivingSide);
                entries.set(index, entry);
            }
//? if >=1.21.1 {
            /*N raw = entry.cached == null ? null : entry.cached.getCapability();
*///?} else {
            // An empty/invalid LazyOptional must be queried again: capabilities may appear later.
            if (!entry.cached.isPresent()) entry.cached = neighbour.getCapability(capability, receivingSide);
            N raw = entry.cached.orElse(null);
//?}
            if (raw == null) {
                entry.lastNative = null;
                entry.lastAdapted = null;
                return null;
            }
            if (raw != entry.lastNative) {
                entry.lastNative = raw;
                entry.lastAdapted = adapter.apply(raw);
            }
            return entry.lastAdapted;
        }

        private final class Entry {
            final BlockEntity neighbour;
            final BlockState state;
            final net.minecraft.world.level.Level level;
            N lastNative;
            T lastAdapted;
//? if >=1.21.1 {
            /*final BlockCapabilityCache<N, Direction> cached;
*///?} else {
            LazyOptional<N> cached;
//?}
            Entry(BlockEntity neighbour, Direction side) {
                this.neighbour = neighbour;
                state = neighbour.getBlockState();
                level = owner.getLevel();
//? if >=1.21.1 {
                /*cached = level instanceof ServerLevel server ? BlockCapabilityCache.create(capability, server,
                        neighbour.getBlockPos(), side,
                        () -> !owner.isRemoved() && owner.getLevel() == level && entries.get(side.ordinal()) == this,
                        () -> {}) : null;
*///?} else {
                cached = neighbour.getCapability(capability, side);
//?}
            }
        }
    }
}

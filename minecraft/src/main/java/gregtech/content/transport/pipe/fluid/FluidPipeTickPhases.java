/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.content.transport.pipe.fluid;

import gregtech.GregTechConfig;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

public final class FluidPipeTickPhases {
    private static final Map<Level, State> STATES = new IdentityHashMap<>();

    private FluidPipeTickPhases() {}

    private static final class State {
        final Level level;
        // Native ticker order includes sleepers. A wake changes eligibility, never the order.
        final List<FluidPipeBlockEntity> pending = new ArrayList<>();
        final List<FluidPipeBlockEntity> ready = new ArrayList<>();
        final Set<FluidPipeBlockEntity> joined = new LinkedHashSet<>();
        final FluidNetworkSources sources = new FluidNetworkSources();
        long lastCompleted = Long.MIN_VALUE;

        State(Level level) {
            this.level = level;
        }
    }

    private static State stateOf(Level level) {
        return level == null || level.isClientSide ? null : STATES.computeIfAbsent(level, State::new);
    }

    static void enqueue(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity pipe) {
        if (!level.isClientSide) stateOf(level).pending.add(pipe);
    }

    /** Wake this pipe and every adjacent pipe; a change on one can unblock the other. */
    static void wakeAround(FluidPipeBlockEntity pipe) {
        pipe.wake();
        Level level = pipe.getLevel();
        if (level == null || level.isClientSide) return;
        BlockPos origin = pipe.getBlockPos();
        for (Direction side : Direction.values()) {
            BlockPos next = origin.relative(side);
            if (level.hasChunkAt(next) && level.getBlockEntity(next) instanceof FluidPipeBlockEntity neighbor) {
                neighbor.wake();
            }
        }
    }

    static void joined(FluidPipeBlockEntity pipe) {
        pipe.wake();
        State queue = stateOf(pipe.getLevel());
        if (queue != null) queue.joined.add(pipe);
    }

    static void left(FluidPipeBlockEntity pipe) {
        State queue = STATES.get(pipe.getLevel());
        if (queue == null) return;
        // A pipe may be removed during routing. The current pass skips removed entries.
        queue.joined.remove(pipe);
    }

    static FluidNetworkSources sources(Level level) {
        return stateOf(level).sources;
    }

    // A chunk can participate in routing before its block entities start ticking.
    // Keep the previous reading until the level settles, even if this pipe misses its ticker.
    static boolean showsTraffic(Level level, long tick) {
        if (level == null || level.isClientSide) return true;
        State queue = STATES.get(level);
        return queue == null || tick >= queue.lastCompleted;
    }

    public static void unload(LevelAccessor level) {
        STATES.remove(level);
    }

    public static void end(Level level) {
        if (level.isClientSide) return;
        State queue = STATES.get(level);
        if (queue == null) return;
        try {
            if (!queue.joined.isEmpty()) {
                for (FluidPipeBlockEntity pipe : new ArrayList<>(queue.joined)) {
                    BlockPos pos = pipe.getBlockPos();
                    if (pipe.isRemoved() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != pipe) continue;
                    FluidPipeNetworks.invalidate(pipe);
                }
                queue.joined.clear();
            }
            if (queue.pending.isEmpty() && !queue.sources.pending()) return;
            select(queue, GregTechConfig.fluidIdleScheduling());
            for (FluidPipeBlockEntity pipe : queue.ready) {
                if (!pipe.isRemoved()) pipe.beginNetworkTick();
            }
            if (queue.sources.pending()) queue.sources.route();
            for (FluidPipeBlockEntity pipe : queue.ready) {
                if (!pipe.isRemoved()) pipe.finishNetworkTick();
            }
        } finally {
            queue.lastCompleted = level.getGameTime();
            queue.pending.clear();
            queue.ready.clear();
            queue.sources.clear();
        }
    }

    /** Freeze eligibility before running covers or transfers that may wake other pipes. */
    private static void select(State queue, boolean scheduling) {
        for (FluidPipeBlockEntity pipe : queue.pending) {
            if (scheduling && pipe.isIdle()) continue;
            BlockPos pos = pipe.getBlockPos();
            if (!pipe.isRemoved() && queue.level.hasChunkAt(pos) && queue.level.getBlockEntity(pos) == pipe)
                queue.ready.add(pipe);
        }
    }
}

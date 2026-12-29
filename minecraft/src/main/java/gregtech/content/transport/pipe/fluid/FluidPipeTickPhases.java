/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityPipeFluid.onTick2/onServerTickPre and WD.even. */
package gregtech.content.transport.pipe.fluid;

import gregtech.GregTechConfig;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

public final class FluidPipeTickPhases {
    /** A sleeping pipe still runs this often so a missed wake-up cannot strand fluid forever. */
    private static final int HEARTBEAT_TICKS = 600;

    private static final Map<Level, State> STATES = new IdentityHashMap<>();

    private FluidPipeTickPhases() {}

    private static final class State {
        final Level level;
        // Native ticker order includes sleepers. A wake changes a deadline, never the order.
        final List<FluidPipeBlockEntity> pending = new ArrayList<>();
        final List<FluidPipeBlockEntity> ready = new ArrayList<>();
        final Set<FluidPipeBlockEntity> joined = new LinkedHashSet<>();
        final FluidNetworkSources sources = new FluidNetworkSources();
        long generation;

        State(Level level) {
            this.level = level;
        }
    }

    private static State stateOf(Level level) {
        return level == null || level.isClientSide ? null : STATES.computeIfAbsent(level, State::new);
    }

    /** A pass can span two ticker visits when switching from LOCAL (pre) to NETWORK (post). */
    static void enqueue(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity pipe) {
        if (level.isClientSide) return;
        State queue = stateOf(level);
        if (pipe.schedulerGeneration() == queue.generation) return;
        pipe.schedulerOffered(queue.generation);
        queue.pending.add(pipe);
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

    public static void start(Level level) {
        if (GregTechConfig.fluidDistribution() == GregTechConfig.FluidDistribution.LOCAL) tick(level);
    }

    public static void end(Level level) {
        if (GregTechConfig.fluidDistribution() == GregTechConfig.FluidDistribution.NETWORK) tick(level);
    }

    public static void unload(LevelAccessor level) {
        STATES.remove(level);
    }

    private static void tick(Level level) {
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
            boolean scheduling = GregTechConfig.fluidIdleScheduling();
            long now = level.getGameTime();
            if (GregTechConfig.fluidDistribution() == GregTechConfig.FluidDistribution.NETWORK) {
                select(queue, scheduling, now, -1);
                for (FluidPipeBlockEntity pipe : queue.ready) {
                    if (!pipe.isRemoved()) pipe.beginNetworkTick(queue.sources);
                }
                if (queue.sources.pending()) queue.sources.route();
                for (FluidPipeBlockEntity pipe : queue.ready) {
                    if (pipe.isRemoved()) continue;
                    pipe.finishNetworkTick();
                    if (scheduling) updateActivity(pipe, now);
                }
                return;
            }
            // Original WD.even runs odd coordinate sums first. Select each phase separately:
            // an odd pipe can wake an even neighbour, but cannot extend its own phase.
            for (int parity = 1; parity >= 0; parity--) {
                select(queue, scheduling, now, parity);
                for (FluidPipeBlockEntity pipe : queue.ready) {
                    if (pipe.isRemoved()) continue;
                    FluidPipeBlockEntity.serverTick(level, pipe.getBlockPos(), pipe.getBlockState(), pipe);
                    if (scheduling) updateActivity(pipe, now);
                }
            }
        } finally {
            queue.generation++;
            queue.pending.clear();
            queue.ready.clear();
            queue.sources.clear();
        }
    }

    /** Freeze eligibility before running covers or transfers that may wake other pipes. */
    private static void select(State queue, boolean scheduling, long now, int parity) {
        queue.ready.clear();
        for (FluidPipeBlockEntity pipe : queue.pending) {
            if (scheduling && !pipe.due(now)) continue;
            BlockPos pos = pipe.getBlockPos();
            if (parity >= 0 && ((pos.getX() ^ pos.getY() ^ pos.getZ()) & 1) != parity) continue;
            if (!pipe.isRemoved() && queue.level.hasChunkAt(pos) && queue.level.getBlockEntity(pos) == pipe)
                queue.ready.add(pipe);
        }
    }

    private static void updateActivity(FluidPipeBlockEntity pipe, long now) {
        // Give progress sensors one more tick to observe the counter resetting to zero.
        if (!pipe.isRemoved() && pipe.getTransferredAmount() == 0 && pipe.isIdle())
            pipe.sleepUntil(now + HEARTBEAT_TICKS);
        else pipe.wake();
    }
}

package gregtech.engine.multiblock.tracking;

import gregtech.bridge.platform.LoaderHooks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** End-of-tick structure scans. Formed controllers that just changed are not subject to the cell budget. */
public final class StructureScheduler {
    public static final int CELLS_PER_TICK = 20_000;
    public static final int SAFETY_PERIOD = 600;

    private StructureScheduler() {}

    /** Evaluates one end-of-tick structure budget slice. */
    public static void tick(Level level) {
        end(level);
    }

    public static void runSafetyNow(Level level) {
        if (!(level instanceof ServerLevel server)) return;
        WorldStructureClaims.checkOrphans(server, true);
        for (StructureTracker tracker : StructureWatchIndex.all(server)) {
            if (tracker.unloading() || tracker.entity().isRemoved()) continue;
            if (WorldStructureClaims.waiting(tracker)) continue;
            tracker.requestFullEval();
            tracker.enqueue(false);
            StructureWatchIndex.enqueue(tracker);
        }
        end(level);
    }

    public static void enqueueAll() {
        var server = LoaderHooks.currentServer();
        if (server != null) StructureWatchIndex.enqueueAll(server);
    }

    /**
     * New epoch. A tracker whose verdict can change (tag cells, or an overlay machine the reload touched)
     * loses its formed bit now; every other tracker is only queued for a budgeted rescan.
     */
    public static void epochChanged(java.util.Set<String> machines) {
        var server = LoaderHooks.currentServer();
        if (server == null) return;
        for (ServerLevel level : server.getAllLevels()) {
            for (StructureTracker tracker : StructureWatchIndex.all(level)) {
                if (tracker.unloading() || tracker.entity().isRemoved()) continue;
                if (affected(tracker, machines)) {
                    boolean fell = tracker.invalidate();
                    StructureWatchIndex.enqueue(tracker);
                    if (fell) {
                        StructureTracking.formedChanged(tracker.machine(), false);
                        ClientFormedSync.send(tracker.entity());
                    }
                } else {
                    tracker.enqueue(false);
                    StructureWatchIndex.enqueue(tracker);
                }
            }
        }
    }

    private static boolean affected(StructureTracker tracker, java.util.Set<String> machines) {
        StructureDefinition definition = tracker.machine().structureDefinition();
        if (definition.usesTags()) return true;
        String name = definition.overlayMachine();
        return name != null && machines.contains(name);
    }

    public static void chunkLoaded(LevelAccessor levelAccessor, ChunkPos pos) {
        if (levelAccessor instanceof ServerLevel level) {
            StructureTrackingEvents.record("ChunkEvent.Load " + pos.toLong());
            StructureWatchIndex.chunkLoaded(level, pos);
        }
    }

    public static void chunkUnloaded(LevelAccessor levelAccessor, ChunkPos pos) {
        if (levelAccessor instanceof ServerLevel level) {
            StructureTrackingEvents.record("ChunkEvent.Unload " + pos.toLong());
            StructureWatchIndex.chunkUnloaded(level, pos);
        }
    }

    public static void unloadLevel(LevelAccessor levelAccessor) {
        if (levelAccessor instanceof ServerLevel level) StructureWatchIndex.unloadWorld(level);
    }

    private static void end(Level level) {
        if (!(level instanceof ServerLevel server) || level.isClientSide) return;
        WorldStructureClaims.checkOrphans(server, false);
        StructureWatchIndex.promotePending(server);
        enqueueSafety(server, level.getGameTime());
        List<StructureTracker> batch = StructureWatchIndex.drainDirty(server);
        if (batch.isEmpty()) return;
        List<StructureTracker> expedited = new ArrayList<>();
        List<StructureTracker> normal = new ArrayList<>();
        for (StructureTracker tracker : batch) {
            if (tracker.expedite()) expedited.add(tracker);
            else normal.add(tracker);
        }
        for (StructureTracker tracker : expedited) StructureTracking.evaluate(tracker);
        int budget = CELLS_PER_TICK;
        boolean evaluated = false;
        for (int index = 0; index < normal.size(); index++) {
            StructureTracker tracker = normal.get(index);
            int cost = tracker.cellCount();
            if (evaluated && cost > budget) {
                for (int rest = normal.size() - 1; rest >= index; rest--) StructureWatchIndex.requeue(normal.get(rest));
                return;
            }
            budget -= cost;
            StructureTracking.evaluate(tracker);
            evaluated = true;
        }
    }

    private static void enqueueSafety(ServerLevel level, long gameTime) {
        int phase = (int) Math.floorMod(gameTime, SAFETY_PERIOD);
        for (StructureTracker tracker : StructureWatchIndex.safetyBucket(level, phase)) {
            if (tracker.unloading() || tracker.dirty() || tracker.entity().isRemoved()) continue;
            if (WorldStructureClaims.waiting(tracker)) continue;
            tracker.requestFullEval();
            tracker.enqueue(false);
            StructureWatchIndex.enqueue(tracker);
        }
    }
}

package gregtech.engine.multiblock.tracking;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** Query, attach and evaluate entry points used by every controller. */
public final class StructureTracking {
    private static boolean consistency;
    private static final AtomicInteger ACTIVE_SCANS = new AtomicInteger();
    private static final ThreadLocal<int[]> SCAN_DEPTH = new ThreadLocal<>();

    private StructureTracking() {}

    private static boolean inScan() {
        if (ACTIVE_SCANS.get() == 0) return false;
        int[] depth = SCAN_DEPTH.get();
        return depth != null && depth[0] > 0;
    }

    private static void enterScan() {
        int[] depth = SCAN_DEPTH.get();
        if (depth == null) {
            depth = new int[] {1};
            SCAN_DEPTH.set(depth);
            ACTIVE_SCANS.incrementAndGet();
        } else {
            depth[0]++;
        }
    }

    private static void exitScan() {
        int[] depth = SCAN_DEPTH.get();
        if (depth == null) return;
        if (--depth[0] > 0) return;
        SCAN_DEPTH.remove();
        ACTIVE_SCANS.decrementAndGet();
    }

    /** Test builds only: after every incremental evaluation, a fresh full evaluation must agree. */
    public static void consistencyCheck(boolean on) {
        consistency = on;
    }

    public static boolean consistencyCheck() {
        return consistency;
    }

    public static boolean query(TrackedMultiblock machine) {
        if (inScan()) return false;
        BlockEntity entity = machine.trackedEntity();
        Level level = entity.getLevel();
        if (level == null || entity.isRemoved()) return false;
        if (level.isClientSide) return ClientFormedSync.get(entity);
        StructureTracker tracker = attach(machine);
        return tracker != null && tracker.formed();
    }

    /** One edge notification: the stored mirror plus the controller's formed/broken hooks. */
    static void formedChanged(TrackedMultiblock machine, boolean formed) {
        var tracker = tracker(machine.trackedEntity());
        if (!formed && !suspended(tracker)) tracker.designs().clear(machine);
        machine.structureFormedChanged(formed);
        if (formed) machine.onStructureFormed();
        else machine.onStructureBroken();
        publish(tracker);
    }

    private static boolean suspended(StructureTracker tracker) {
        return tracker == null || tracker.unloading() || tracker.state() == StructureTracker.State.SUSPENDED;
    }

    private static void publish(StructureTracker tracker) {
        // Even a block-state lookup in ChunkEvent.Unload can restart generation before the chunk is saved.
        if (suspended(tracker)) return;
        var entity = tracker.entity();
        if (!entity.isRemoved() && entity.getLevel() instanceof ServerLevel server && isCurrentEntity(server, entity))
            tracker.machine().publishStructureState(tracker.formed());
    }

    private static void finishEvaluation(StructureTracker tracker, boolean formed, int epoch) {
        var previous = tracker.state();
        boolean edge = formed ? tracker.markFormed(epoch) : tracker.markBroken(epoch);
        if (edge) {
            formedChanged(tracker.machine(), formed);
            ClientFormedSync.send(tracker.entity());
        } else if (previous == StructureTracker.State.UNKNOWN || previous == StructureTracker.State.SUSPENDED) {
            // A saved shell can still look formed even when the first loaded verdict is already false.
            publish(tracker);
        }
    }

    public static void invalidate(TrackedMultiblock machine) {
        if (inScan()) return;
        BlockEntity entity = machine.trackedEntity();
        if (entity.getLevel() == null || entity.getLevel().isClientSide || entity.isRemoved()) return;
        StructureTracker tracker = attach(machine);
        if (tracker == null) return;
        boolean fell = tracker.invalidate();
        StructureWatchIndex.enqueue(tracker);
        if (fell) {
            formedChanged(machine, false);
            ClientFormedSync.send(entity);
        }
    }

    public static void onChunkUnloaded(TrackedMultiblock machine) {
        BlockEntity entity = machine.trackedEntity();
        Level level = entity.getLevel();
        if (!(level instanceof ServerLevel server) || entity.isRemoved()) return;
        WorldStructureClaims.controllerUnloaded(server, entity.getBlockPos());
        StructureTracker tracker = StructureWatchIndex.tracker(entity);
        if (tracker == null) return;
        StructureTrackingEvents.record(
                "controller.onChunkUnloaded " + entity.getBlockPos().asLong());
        tracker.markUnloading();
        boolean fell = tracker.suspend();
        StructureWatchIndex.clearWatch(server, tracker);
        if (fell) formedChanged(machine, false);
    }

    public static boolean unloading(TrackedMultiblock machine) {
        BlockEntity entity = machine.trackedEntity();
        if (entity.getLevel() == null || entity.getLevel().isClientSide) return false;
        StructureTracker tracker = StructureWatchIndex.tracker(entity);
        return tracker != null && tracker.unloading();
    }

    public static void onRemoved(TrackedMultiblock machine) {
        BlockEntity entity = machine.trackedEntity();
        if (entity.getLevel() == null || entity.getLevel().isClientSide) return;
        StructureTracker tracker = StructureWatchIndex.tracker(entity);
        if (tracker != null && tracker.markBroken(StructureEpoch.get())) formedChanged(machine, false);
        if (entity.getLevel() instanceof ServerLevel server && (tracker == null || !tracker.unloading()))
            WorldStructureClaims.releaseController(server, entity.getBlockPos());
        if (tracker != null) {
            StructureTrackingEvents.record(
                    "controller.setRemoved " + entity.getBlockPos().asLong());
            StructureWatchIndex.remove(tracker);
        }
    }

    public static StructureTracker tracker(BlockEntity entity) {
        return entity == null ? null : StructureWatchIndex.tracker(entity);
    }

    /** Work-state changes update only the formed match's design cells, never its claims or validity. */
    public static void refreshDesigns(TrackedMultiblock machine) {
        var tracker = tracker(machine.trackedEntity());
        if (tracker != null && tracker.formed()) tracker.designs().refresh(machine);
    }

    /** Called by a scan body with the layer counts it matched, in layout repeat order. */
    public static void noteMatchedLayers(BlockEntity entity, int[] layers) {
        StructureTracker tracker = tracker(entity);
        if (tracker != null) tracker.matchedLayers(layers);
    }

    public static StructureTracker attach(TrackedMultiblock machine) {
        BlockEntity entity = machine.trackedEntity();
        if (entity instanceof MachineBlockEntity host && !host.canAttachStructure()) return null;
        Level level = entity.getLevel();
        if (level == null || level.isClientSide || entity.isRemoved()) return null;
        if (!(level instanceof ServerLevel server)) return null;
        if (!isCurrentEntity(server, entity)) return null;
        StructureTracker existing = StructureWatchIndex.tracker(entity);
        if (existing != null) return existing;
        StructureTracker tracker = StructureWatchIndex.attach(machine);
        StructureTrackingEvents.record("tracker.attach " + entity.getBlockPos().asLong());
        StructureDefinition definition = machine.structureDefinition();
        install(server, tracker, definition.watchFootprint(machine));
        tracker.enqueue(false);
        StructureWatchIndex.enqueue(tracker);
        return tracker;
    }

    static void evaluate(StructureTracker tracker) {
        TrackedMultiblock machine = tracker.machine();
        BlockEntity entity = tracker.entity();
        Level level = entity.getLevel();
        if (!(level instanceof ServerLevel server) || entity.isRemoved() || tracker.unloading()) {
            tracker.discard();
            return;
        }
        BlockPos controllerPos = entity.getBlockPos();
        LevelChunk controllerChunk =
                server.getChunkSource().getChunkNow(controllerPos.getX() >> 4, controllerPos.getZ() >> 4);
        if (controllerChunk == null) {
            // Losing FULL availability precedes native onChunkUnloaded/setRemoved. Keep the
            // tracker until those callbacks so they can still distinguish unload from removal.
            if (tracker.suspend()) formedChanged(machine, false);
            return;
        }
        if (controllerChunk.getBlockEntities().get(controllerPos) != entity) {
            // External chunk editors can remove a BE without calling setRemoved. Its stale
            // tracker must never claim parts again while the deferred orphan check is pending.
            tracker.discard();
            if (tracker.markBroken(StructureEpoch.get())) formedChanged(machine, false);
            StructureWatchIndex.remove(tracker);
            return;
        }
        WorldStructureClaims.beginEvaluation(tracker);
        StructureDefinition definition = machine.structureDefinition();
        boolean facingChanged = tracker.consumeFacing();
        boolean epochChanged = tracker.epoch() != StructureEpoch.get();
        boolean full = tracker.takeFullEval();
        if (definition instanceof StructureDefinition.Declarative declarative && declarative.incremental()) {
            evaluateDeclarative(server, tracker, declarative, facingChanged, epochChanged, full);
            return;
        }
        boolean refreshWatch = facingChanged || full || tracker.watch().size() == 0 || epochChanged;
        if (refreshWatch) install(server, tracker, definition.watchFootprint(machine));
        if (!chunksLoaded(server, tracker.watch())) {
            boolean fell = tracker.suspend();
            if (fell) {
                formedChanged(machine, false);
                ClientFormedSync.send(entity);
            }
            return;
        }
        boolean formed = scan(machine);
        if (definition.tightenWatch()) {
            install(server, tracker, definition.watchFootprint(machine));
        }
        finishEvaluation(tracker, formed, StructureEpoch.get());
    }

    /**
     * A declarative definition keeps a compiled pattern and one cached verdict per cell. Only changed
     * cells and the repeat layers above them are read; a full evaluation happens on attach, rotation,
     * epoch change, a safety scan, or when the pattern itself changed.
     */
    private static void evaluateDeclarative(
            ServerLevel server,
            StructureTracker tracker,
            StructureDefinition.Declarative definition,
            boolean facingChanged,
            boolean epochChanged,
            boolean full) {
        TrackedMultiblock machine = tracker.machine();
        BlockEntity entity = tracker.entity();
        Level level = entity.getLevel();
        int epoch = StructureEpoch.get();
        boolean wasFormed = tracker.formed();
        Direction front = LayoutStructures.facing(entity);
        CompiledPattern pattern = tracker.pattern();
        if (pattern == null || tracker.patternFront() != front || tracker.patternEpoch() != epoch) {
            pattern = definition.compile(front);
            tracker.pattern(pattern, front, epoch);
            full = true;
        }
        if (pattern == null) {
            tracker.takeChangedCells();
            tracker.takeReloadedChunks();
            machine.releaseStructureClaims();
            finishEvaluation(tracker, false, epoch);
            return;
        }
        if (full || facingChanged || epochChanged) install(server, tracker, definition.watchFootprint(machine));
        if (!chunksLoaded(server, tracker.watch())) {
            tracker.takeChangedCells();
            tracker.takeReloadedChunks();
            boolean fell = tracker.suspend();
            if (fell) {
                formedChanged(machine, false);
                ClientFormedSync.send(entity);
            }
            return;
        }
        PatternState state = tracker.patternState();
        int capacity = pattern.capacity(level.getHeight());
        if (state == null || state.pattern() != pattern || state.capacity() != capacity) {
            state = new PatternState(pattern, level.getHeight());
            tracker.patternState(state);
            full = true;
        }
        java.util.Set<Long> changedCells;
        java.util.Set<Long> reloadedChunks;
        if (full) {
            state.reset();
            changedCells = tracker.takeChangedCells();
            reloadedChunks = tracker.takeReloadedChunks();
        } else {
            changedCells = tracker.takeChangedCells();
            reloadedChunks = tracker.takeReloadedChunks();
            state.applyChanges(entity.getBlockPos(), changedCells, reloadedChunks);
        }
        boolean touched = full || facingChanged || epochChanged || !changedCells.isEmpty() || !reloadedChunks.isEmpty();
        boolean matched;
        enterScan();
        try {
            state.evaluate(level, entity.getBlockPos());
            matched = state.complete() && machine.structurePartsValid();
            // Claims and design writes only happen on an edge or for the cells that changed.
            if (matched) {
                if (!wasFormed || touched) {
                    var match = state.match(entity.getBlockPos());
                    matched = machine.applyStructure(match);
                    if (matched) {
                        tracker.ports(match);
                        tracker.designs().apply(machine, match);
                    }
                }
            } else if (wasFormed || touched) {
                machine.applyIncompleteStructure(state.match(entity.getBlockPos()));
            }
        } finally {
            exitScan();
        }
        tracker.matchedLayers(state.matchedLayers());
        install(server, tracker, definition.watchFootprint(machine));
        finishEvaluation(tracker, matched, epoch);
        if (consistency) {
            boolean scanned = fullEvaluate(machine);
            if (scanned != matched) {
                throw new IllegalStateException(
                        "incremental structure evaluation disagrees with a full scan: incremental="
                                + matched + " full=" + scanned + " at " + entity.getBlockPos()
                                + " (" + machine.getClass().getSimpleName() + ")");
            }
        }
    }

    private static boolean scan(TrackedMultiblock machine) {
        enterScan();
        try {
            return machine.scanStructure();
        } finally {
            exitScan();
        }
    }

    /**
     * Full reference for the incremental path. Migrated definitions are re-evaluated from a fresh
     * pattern state because their scan bodies are gone; families still on a full scan keep it.
     */
    static boolean fullEvaluate(TrackedMultiblock machine) {
        BlockEntity entity = machine.trackedEntity();
        Level level = entity.getLevel();
        StructureDefinition definition = machine.structureDefinition();
        if (level == null
                || !(definition instanceof StructureDefinition.Declarative declarative)
                || !declarative.incremental()) return scan(machine);
        CompiledPattern pattern = declarative.compile(LayoutStructures.facing(entity));
        if (pattern == null) return false;
        PatternState state = new PatternState(pattern, level.getHeight());
        enterScan();
        try {
            state.evaluate(level, entity.getBlockPos());
        } finally {
            exitScan();
        }
        if (!state.complete() || !machine.structurePartsValid()) return false;
        return machine.applyStructure(state.match(entity.getBlockPos()));
    }

    private static void install(ServerLevel level, StructureTracker tracker, Footprint footprint) {
        StructureWatchIndex.watch(level, tracker, footprint == null ? Footprint.EMPTY : footprint);
    }

    private static boolean chunksLoaded(ServerLevel level, Footprint footprint) {
        if (footprint == null) return true;
        for (long packed : footprint.chunks()) {
            ChunkPos chunk = new ChunkPos(packed);
            BlockPos probe = new BlockPos(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ());
            if (!level.hasChunkAt(probe)) return false;
        }
        return true;
    }

    private static boolean isCurrentEntity(ServerLevel level, BlockEntity entity) {
        BlockPos pos = entity.getBlockPos();
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(pos) == entity;
    }

    /** Section index helper shared with tests that do not want to construct a chunk. */
    public static boolean maskWatched(LevelChunk chunk, int sectionIndex) {
        return ((StructureChunkWatch) (Object) chunk).gt$structureWatched(sectionIndex);
    }
}

package gregtech.content.nuclear;

import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Two-phase world-end exchange: every emission reads last cycle, independent of BE tick order. */
public final class ReactorNetwork {

    /**
     * Cores enqueued during the current level tick, drained by {@link #end} at the end of that tick.
     *
     * <p>Keep the entry cancellable through the last reaction, then discard it. Weak keys alone do not
     * guarantee cleanup if a level stops ticking before that drain: each value strongly holds cores,
     * whose level field can refer back to the key. Unload and server-stop hooks discard unfinished
     * work without exchanging neutrons or reacting cores in a world that is shutting down.</p>
     */
    private static final Map<Level, Set<ReactorCoreBlockEntity>> PENDING = new WeakHashMap<>();

    private ReactorNetwork() {}

    public static void enqueue(ReactorCoreBlockEntity core) {
        if (core.getLevel() != null && !core.getLevel().isClientSide)
            PENDING.computeIfAbsent(core.getLevel(), levelKey -> new HashSet<>())
                    .add(core);
    }

    public static void cancel(ServerLevel level, ReactorCoreBlockEntity core) {
        var pending = PENDING.get(level);
        if (pending != null) pending.remove(core);
    }

    public static void end(Level level) {
        if (level instanceof ServerLevel server) finishTick(server);
    }

    public static void unload(LevelAccessor level) {
        if (!level.isClientSide()) PENDING.remove(level);
    }

    public static void stopped() {
        PENDING.clear();
    }

    private static void finishTick(ServerLevel level) {
        var pending = PENDING.get(level);
        if (pending == null) return;
        try {
            // A prior reaction can unload and even reload the same instance. The snapshot orders
            // the work, but only the live queue can still authorize a reaction from this tick.
            var cores = new ArrayList<>(pending);
            cores.sort(Comparator.comparingLong(core -> core.getBlockPos().asLong()));
            if (level.getGameTime() % 20 == 19) {
                cores.removeIf(core -> !core.participating(level));
                // Validating a later core can detach one that already passed its check.
                cores.retainAll(pending);
                exchange(level, cores);
            }
            // Only the reaction publishes comparator and tracking updates.
            for (var core : cores) if (pending.remove(core)) core.react(level);
        } finally {
            PENDING.remove(level);
        }
    }

    /** Only the supplied, ticking cores participate; never loads a neighboring chunk. */
    private static void exchange(ServerLevel level, List<ReactorCoreBlockEntity> cores) {
        Map<BlockPos, ReactorCoreBlockEntity> positions = new HashMap<>();
        Map<ReactorCoreBlockEntity, int[]> incoming = new IdentityHashMap<>();
        Map<ReactorCoreBlockEntity, int[]> emissions = new IdentityHashMap<>();
        Map<ReactorCoreBlockEntity, boolean[]> moderated = new IdentityHashMap<>();
        for (var coreEntry : cores) {
            positions.put(coreEntry.getBlockPos(), coreEntry);
            int[] neutronCounts = new int[coreEntry.rods.length], neutronEmissions = new int[coreEntry.rods.length];
            boolean[] rodModeration = new boolean[coreEntry.rods.length];
            for (int rodSlot = 0; rodSlot < neutronCounts.length; rodSlot++)
                if (coreEntry.slotActive(rodSlot)) {
                    neutronCounts[rodSlot] = RodPhysics.self(coreEntry.rods[rodSlot], coreEntry.coolant());
                    neutronEmissions[rodSlot] = RodPhysics.emission(
                            coreEntry.rods[rodSlot], coreEntry.neutrons[rodSlot], coreEntry.coolant());
                    rodModeration[rodSlot] = RodPhysics.moderated(coreEntry.rods[rodSlot]);
                }
            incoming.put(coreEntry, neutronCounts);
            emissions.put(coreEntry, neutronEmissions);
            moderated.put(coreEntry, rodModeration);
        }
        for (var coreEntry : cores)
            for (int rodSlot = 0; rodSlot < coreEntry.rods.length; rodSlot++)
                if (coreEntry.slotActive(rodSlot)) {
                    int count = emissions.get(coreEntry)[rodSlot];
                    boolean isModerated = moderated.get(coreEntry)[rodSlot];
                    if (count == 0 && !isModerated) continue;
                    if (coreEntry.rods.length == 1) {
                        int half = (int) RodPhysics.ceil(count, 2);
                        for (var side : Direction.Plane.HORIZONTAL) {
                            var next = positions.get(coreEntry.getBlockPos().relative(side));
                            if (next == null) continue;
                            for (int edge = 0; edge < 2; edge++)
                                send(
                                        coreEntry,
                                        rodSlot,
                                        next,
                                        edgeSlot(side.getOpposite(), edge, next.rods.length),
                                        half,
                                        isModerated,
                                        incoming);
                        }
                    } else {
                        int localX = rodSlot / 2, localZ = rodSlot % 2;
                        for (var side : Direction.Plane.HORIZONTAL) {
                            int neighborX = localX + side.getStepX(), neighborZ = localZ + side.getStepZ();
                            if (neighborX >= 0 && neighborX < 2 && neighborZ >= 0 && neighborZ < 2)
                                send(
                                        coreEntry,
                                        rodSlot,
                                        coreEntry,
                                        neighborX * 2 + neighborZ,
                                        count,
                                        isModerated,
                                        incoming);
                            else {
                                var next = positions.get(coreEntry.getBlockPos().relative(side));
                                if (next != null)
                                    send(
                                            coreEntry,
                                            rodSlot,
                                            next,
                                            edgeSlot(
                                                    side.getOpposite(),
                                                    side.getAxis() == Direction.Axis.X ? localZ : localX,
                                                    next.rods.length),
                                            count,
                                            isModerated,
                                            incoming);
                            }
                        }
                    }
                }
        for (var coreEntry : cores) {
            System.arraycopy(incoming.get(coreEntry), 0, coreEntry.neutrons, 0, coreEntry.neutrons.length);
            for (var rod : coreEntry.rods) RodPhysics.finishCycle(rod);
            // Another core may unload this chunk before its reaction can mark it dirty.
            level.blockEntityChanged(coreEntry.getBlockPos());
        }
    }

    private static int edgeSlot(Direction side, int edge, int slots) {
        if (slots == 1) return 0;
        return switch (side) {
            case NORTH -> edge * 2;
            case SOUTH -> edge * 2 + 1;
            case WEST -> edge;
            case EAST -> 2 + edge;
            default -> throw new IllegalArgumentException();
        };
    }

    private static void send(
            ReactorCoreBlockEntity source,
            int slot,
            ReactorCoreBlockEntity target,
            int targetSlot,
            int amount,
            boolean moderated,
            Map<ReactorCoreBlockEntity, int[]> incoming) {
        if (!target.slotActive(targetSlot)) return;
        var result = RodPhysics.receive(target.rods[targetSlot], amount, moderated);
        incoming.get(target)[targetSlot] =
                RodPhysics.bound((long) incoming.get(target)[targetSlot] + result.absorbed());
        incoming.get(source)[slot] = RodPhysics.bound((long) incoming.get(source)[slot] + result.reflected());
        if (result.moderates()) RodPhysics.moderate(source.rods[slot]);
    }
}
